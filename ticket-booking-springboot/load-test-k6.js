/**
 * K6 Load Test for Ticket Booking (Advanced)
 * 
 * INSTALL: https://grafana.com/docs/k6/latest/set-up/install-k6/
 *   Windows: winget install grafana.k6
 *   Mac:     brew install k6
 * 
 * USAGE:
 *   k6 run load-test-k6.js
 *   k6 run load-test-k6.js --vus 200 --duration 30s
 *   k6 run load-test-k6.js -e EVENT_ID=xxx -e TIER_ID=yyy
 *   k6 run load-test-k6.js -e COUPON=SUMMER20
 */

import http from "k6/http";
import { check, sleep, group } from "k6";
import { Counter, Rate, Trend } from "k6/metrics";
import { SharedArray } from "k6/data";

// ============ OPTIONS ============

export const options = {
  scenarios: {
    ticket_rush: {
      executor: "ramping-vus",
      startVUs: 0,
      stages: [
        { duration: "5s", target: 50 },     // Ramp up to 50 users
        { duration: "20s", target: 100 },    // Stay at 100 users
        { duration: "10s", target: 200 },    // Peak: 200 concurrent
        { duration: "10s", target: 200 },    // Hold peak
        { duration: "5s", target: 0 },       // Ramp down
      ],
      gracefulRampDown: "5s",
    },
  },
  thresholds: {
    http_req_duration: ["p(95)<3000"], // 95% of requests under 3s
    http_req_failed: ["rate<0.5"],     // Less than 50% failure (expected oversell rejections)
    reservation_success_rate: ["rate>0.1"], // At least 10% should succeed
  },
};

// ============ CUSTOM METRICS ============

const reserveSuccess = new Counter("reservations_created");
const reserveFail = new Counter("reservations_rejected");
const reserveRate = new Rate("reservation_success_rate");
const reserveDuration = new Trend("reserve_duration");

const couponApplySuccess = new Counter("coupons_applied");
const couponApplyFail = new Counter("coupons_rejected");

const paymentSuccess = new Counter("payments_initiated");

// ============ CONFIG ============

const BASE_URL = __ENV.API_URL || "http://localhost:8082/api/v1";
const EVENT_ID = __ENV.EVENT_ID || null;
const TIER_ID = __ENV.TIER_ID || null;
const COUPON = __ENV.COUPON || null;

// ============ SETUP ============

export function setup() {
  // Register a test user and discover event/tier
  const uniqueSuffix = Date.now();
  const email = `k6_setup_${uniqueSuffix}@test.local`;
  const password = "K6LoadTest@123";

  // Register
  const regRes = http.post(`${BASE_URL}/auth/register`, JSON.stringify({
    email,
    password,
    confirmPassword: password,
    firstName: "K6",
    lastName: "Setup",
  }), { headers: { "Content-Type": "application/json" } });

  // Login
  const loginRes = http.post(`${BASE_URL}/auth/login`, JSON.stringify({
    email,
    password,
  }), { headers: { "Content-Type": "application/json" } });

  let token = null;
  if (loginRes.status === 200) {
    const body = JSON.parse(loginRes.body);
    token = body?.data?.accessToken;
  }

  if (!token) {
    console.error("Setup failed: Could not authenticate. Is the backend running?");
    return { error: true };
  }

  // Find event
  let eventId = EVENT_ID;
  let tierId = TIER_ID;

  if (!eventId) {
    const eventsRes = http.get(`${BASE_URL}/events?size=5`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    if (eventsRes.status === 200) {
      const events = JSON.parse(eventsRes.body);
      if (events?.content?.length > 0) {
        eventId = events.content[0].id;
      }
    }
  }

  if (!tierId && eventId) {
    const eventRes = http.get(`${BASE_URL}/events/${eventId}`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    if (eventRes.status === 200) {
      const event = JSON.parse(eventRes.body);
      if (event?.ticketTiers?.length > 0) {
        tierId = event.ticketTiers[0].id;
      }
      console.log(`Target: ${event.name} | Available: ${event.availableTickets} | Tier: ${event.ticketTiers[0]?.name}`);
    }
  }

  return { eventId, tierId, baseEmail: `k6_user_`, password };
}

// ============ VU LOGIC ============

export default function (data) {
  if (data.error) return;

  const vuEmail = `${data.baseEmail}${__VU}_${__ITER}_${Date.now()}@test.local`;
  const password = data.password;

  // 1. Register this VU
  let token = null;
  group("register_login", function () {
    const regRes = http.post(`${BASE_URL}/auth/register`, JSON.stringify({
      email: vuEmail,
      password,
      confirmPassword: password,
      firstName: "K6VU",
      lastName: `${__VU}`,
    }), { headers: { "Content-Type": "application/json" } });

    const loginRes = http.post(`${BASE_URL}/auth/login`, JSON.stringify({
      email: vuEmail,
      password,
    }), { headers: { "Content-Type": "application/json" } });

    if (loginRes.status === 200) {
      const body = JSON.parse(loginRes.body);
      token = body?.data?.accessToken;
    }
  });

  if (!token) return;

  const authHeaders = {
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${token}`,
    },
  };

  // 2. Reserve tickets
  let reservationId = null;
  group("reserve_tickets", function () {
    const start = Date.now();
    const res = http.post(`${BASE_URL}/bookings/reserve`, JSON.stringify({
      eventId: data.eventId,
      tierId: data.tierId,
      quantity: 1,
    }), authHeaders);

    const duration = Date.now() - start;
    reserveDuration.add(duration);

    const success = res.status === 200 || res.status === 201;
    reserveRate.add(success);

    if (success) {
      reserveSuccess.add(1);
      const body = JSON.parse(res.body);
      reservationId = body?.id;
    } else {
      reserveFail.add(1);
    }

    check(res, {
      "reservation created or gracefully rejected": (r) =>
        r.status === 200 || r.status === 201 || r.status === 400 || r.status === 409 || r.status === 423,
    });
  });

  if (!reservationId) return;

  // 3. Apply coupon (if configured)
  if (COUPON) {
    group("apply_coupon", function () {
      const res = http.post(`${BASE_URL}/coupons/apply`, JSON.stringify({
        reservationId,
        couponCode: COUPON,
      }), authHeaders);

      if (res.status === 200) {
        couponApplySuccess.add(1);
      } else {
        couponApplyFail.add(1);
      }

      check(res, {
        "coupon applied or rejected": (r) => r.status === 200 || r.status === 400,
      });
    });
  }

  // 4. Initiate payment
  group("initiate_payment", function () {
    const res = http.post(`${BASE_URL}/payments/initiate`, JSON.stringify({
      reservationId,
      provider: "STRIPE",
    }), authHeaders);

    if (res.status === 200 || res.status === 201) {
      paymentSuccess.add(1);
    }

    check(res, {
      "payment initiated or failed gracefully": (r) =>
        r.status === 200 || r.status === 201 || r.status === 400 || r.status === 409,
    });
  });

  sleep(Math.random() * 2); // Simulate user think time
}

// ============ TEARDOWN ============

export function teardown(data) {
  if (data.error) return;

  // Check final event state
  const regRes = http.post(`${BASE_URL}/auth/login`, JSON.stringify({
    email: `k6_setup_${data.baseEmail}@test.local`,
    password: data.password,
  }), { headers: { "Content-Type": "application/json" } });

  console.log("\n========== LOAD TEST SUMMARY ==========");
  console.log(`Event: ${data.eventId}`);
  console.log("Check the custom metrics above for detailed results.");
  console.log("Key metrics:");
  console.log("  - reservations_created: total successful reservations");
  console.log("  - reservations_rejected: correctly rejected (oversell protection)");
  console.log("  - reservation_success_rate: % of attempts that succeeded");
  console.log("  - coupons_applied/rejected: coupon race condition results");
  console.log("========================================\n");
}
