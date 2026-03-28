/**
 * Concurrent Ticket Purchase Load Test
 * 
 * Simulates high-concurrency ticket purchasing to stress test:
 * - 3-layer anti-oversell (distributed lock → pessimistic lock → optimistic lock)
 * - Queue system under load
 * - Coupon redemption race conditions
 * - Payment initiation under concurrent access
 * 
 * USAGE:
 *   node load-test.js                          # 50 concurrent users, default
 *   node load-test.js --users 200              # 200 concurrent users
 *   node load-test.js --users 100 --event <id> # specific event
 *   node load-test.js --coupon SUMMER20        # test coupon race condition
 * 
 * PREREQUISITES:
 *   1. Backend running at http://localhost:8080
 *   2. An event with ON_SALE status and available tickets
 *   3. Test user accounts (auto-registered if --register flag)
 */

const http = require("http");
const https = require("https");

// ============ CONFIG ============

const BASE_URL = process.env.API_URL || "http://localhost:8082/api/v1";
const args = parseArgs();
const CONCURRENT_USERS = args.users || 50;
const EVENT_ID = args.event || null;
const TIER_ID = args.tier || null;
const COUPON_CODE = args.coupon || null;
const REGISTER_USERS = args.register || false;
const TICKETS_PER_USER = args.tickets || 1;

// ============ HTTP CLIENT ============

function request(method, path, body = null, token = null) {
  return new Promise((resolve, reject) => {
    const url = new URL(path, BASE_URL.endsWith("/") ? BASE_URL : BASE_URL + "/");
    const isHttps = url.protocol === "https:";
    const options = {
      hostname: url.hostname,
      port: url.port || (isHttps ? 443 : 8082),
      path: url.pathname + url.search,
      method,
      headers: {
        "Content-Type": "application/json",
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
      },
    };

    const client = isHttps ? https : http;
    const req = client.request(options, (res) => {
      let data = "";
      res.on("data", (chunk) => (data += chunk));
      res.on("end", () => {
        try {
          resolve({ status: res.statusCode, body: data ? JSON.parse(data) : null });
        } catch {
          resolve({ status: res.statusCode, body: data });
        }
      });
    });

    req.on("error", reject);
    req.setTimeout(30000, () => {
      req.destroy();
      reject(new Error("Request timeout"));
    });

    if (body) req.write(JSON.stringify(body));
    req.end();
  });
}

// ============ HELPERS ============

function parseArgs() {
  const args = {};
  for (let i = 2; i < process.argv.length; i++) {
    const arg = process.argv[i];
    if (arg.startsWith("--")) {
      const key = arg.slice(2);
      const next = process.argv[i + 1];
      if (next && !next.startsWith("--")) {
        args[key] = isNaN(next) ? next : parseInt(next);
        i++;
      } else {
        args[key] = true;
      }
    }
  }
  return args;
}

function generateEmail(i) {
  return `loadtest_user_${i}_${Date.now()}@test.local`;
}

function sleep(ms) {
  return new Promise((r) => setTimeout(r, ms));
}

// ============ METRICS ============

class Metrics {
  constructor() {
    this.results = {
      register: { success: 0, fail: 0, times: [] },
      reserve: { success: 0, fail: 0, times: [], errors: {} },
      coupon: { success: 0, fail: 0, times: [], errors: {} },
      payment: { success: 0, fail: 0, times: [] },
    };
    this.startTime = Date.now();
  }

  record(phase, success, timeMs, errorMsg = null) {
    const r = this.results[phase];
    if (success) {
      r.success++;
    } else {
      r.fail++;
      if (errorMsg) {
        r.errors[errorMsg] = (r.errors[errorMsg] || 0) + 1;
      }
    }
    r.times.push(timeMs);
  }

  print() {
    const elapsed = ((Date.now() - this.startTime) / 1000).toFixed(1);
    console.log("\n" + "=".repeat(70));
    console.log("LOAD TEST RESULTS");
    console.log("=".repeat(70));
    console.log(`Total time: ${elapsed}s | Concurrent users: ${CONCURRENT_USERS}`);
    console.log("-".repeat(70));

    for (const [phase, data] of Object.entries(this.results)) {
      if (data.success + data.fail === 0) continue;
      const total = data.success + data.fail;
      const sorted = data.times.sort((a, b) => a - b);
      const p50 = sorted[Math.floor(sorted.length * 0.5)] || 0;
      const p95 = sorted[Math.floor(sorted.length * 0.95)] || 0;
      const p99 = sorted[Math.floor(sorted.length * 0.99)] || 0;
      const avg = (sorted.reduce((a, b) => a + b, 0) / sorted.length || 0).toFixed(0);

      console.log(`\n${phase.toUpperCase()}`);
      console.log(`  Success: ${data.success}/${total} (${((data.success / total) * 100).toFixed(1)}%)`);
      console.log(`  Failed:  ${data.fail}/${total}`);
      console.log(`  Latency: avg=${avg}ms  p50=${p50.toFixed(0)}ms  p95=${p95.toFixed(0)}ms  p99=${p99.toFixed(0)}ms`);

      if (data.errors && Object.keys(data.errors).length > 0) {
        console.log("  Error breakdown:");
        for (const [err, count] of Object.entries(data.errors)) {
          console.log(`    - ${err}: ${count}x`);
        }
      }
    }

    // Anti-oversell validation
    const reserveData = this.results.reserve;
    console.log("\n" + "-".repeat(70));
    console.log("ANTI-OVERSELL CHECK:");
    console.log(`  Attempted: ${reserveData.success + reserveData.fail} concurrent reservation requests`);
    console.log(`  Succeeded: ${reserveData.success} reservations created`);
    console.log(`  Rejected:  ${reserveData.fail} correctly rejected (expected under high contention)`);

    if (COUPON_CODE) {
      const couponData = this.results.coupon;
      console.log(`\nCOUPON RACE CONDITION CHECK:`);
      console.log(`  Coupon: ${COUPON_CODE}`);
      console.log(`  Applied: ${couponData.success} | Rejected: ${couponData.fail}`);
    }

    console.log("=".repeat(70));
  }
}

// ============ USER SIMULATION ============

async function registerUser(index) {
  const email = generateEmail(index);
  const password = "LoadTest@123";

  try {
    const res = await request("POST", `${BASE_URL}/auth/register`, {
      email,
      password,
      confirmPassword: password,
      firstName: "Load",
      lastName: `User${index}`,
    });

    if (res.status === 200 || res.status === 201) {
      // Login to get token
      const loginRes = await request("POST", `${BASE_URL}/auth/login`, {
        email,
        password,
      });
      if (loginRes.status === 200 && loginRes.body?.data?.accessToken) {
        return { email, token: loginRes.body.data.accessToken, index };
      }
    }
  } catch (e) {
    // Registration might fail if user exists
  }

  // Try login if already registered
  try {
    const loginRes = await request("POST", `${BASE_URL}/auth/login`, {
      email: `loadtest_user_${index}@test.local`,
      password: "LoadTest@123",
    });
    if (loginRes.status === 200 && loginRes.body?.data?.accessToken) {
      return { email, token: loginRes.body.data.accessToken, index };
    }
  } catch {
    // ignore
  }
  return null;
}

async function simulateUser(userCtx, eventId, tierId, metrics) {
  const { token, index } = userCtx;

  // Step 1: Reserve tickets
  const reserveStart = Date.now();
  try {
    const reserveRes = await request(
      "POST",
      `${BASE_URL}/bookings/reserve`,
      {
        eventId,
        tierId,
        quantity: TICKETS_PER_USER,
      },
      token
    );

    const reserveTime = Date.now() - reserveStart;

    if (reserveRes.status === 200 || reserveRes.status === 201) {
      metrics.record("reserve", true, reserveTime);
      const reservationId = reserveRes.body?.id;

      if (!reservationId) {
        console.log(`  [User ${index}] Reserve OK but no reservation ID in response`);
        return;
      }

      // Step 2: Apply coupon (if specified)
      if (COUPON_CODE) {
        const couponStart = Date.now();
        try {
          const couponRes = await request(
            "POST",
            `${BASE_URL}/coupons/apply`,
            { reservationId, couponCode: COUPON_CODE },
            token
          );
          const couponTime = Date.now() - couponStart;
          if (couponRes.status === 200) {
            metrics.record("coupon", true, couponTime);
            console.log(`  [User ${index}] Coupon applied! Discount: $${couponRes.body?.discountAmount}`);
          } else {
            const errMsg = couponRes.body?.message || couponRes.body?.error || `HTTP ${couponRes.status}`;
            metrics.record("coupon", false, couponTime, errMsg);
          }
        } catch (e) {
          metrics.record("coupon", false, Date.now() - couponStart, e.message);
        }
      }

      // Step 3: Initiate payment (Stripe)
      const payStart = Date.now();
      try {
        const payRes = await request(
          "POST",
          `${BASE_URL}/payments/initiate`,
          { reservationId, provider: "STRIPE" },
          token
        );
        const payTime = Date.now() - payStart;
        if (payRes.status === 200 || payRes.status === 201) {
          metrics.record("payment", true, payTime);
        } else {
          metrics.record("payment", false, payTime);
        }
      } catch (e) {
        metrics.record("payment", false, Date.now() - payStart);
      }
    } else {
      const errMsg = reserveRes.body?.message || reserveRes.body?.error || `HTTP ${reserveRes.status}`;
      metrics.record("reserve", false, reserveTime, errMsg);
    }
  } catch (e) {
    metrics.record("reserve", false, Date.now() - reserveStart, e.message);
  }
}

// ============ FIND EVENT ============

async function findEventAndTier(token) {
  if (EVENT_ID && TIER_ID) return { eventId: EVENT_ID, tierId: TIER_ID };

  // Find first available event
  const res = await request("GET", `${BASE_URL}/events?size=5`, null, token);
  if (res.status !== 200 || !res.body?.content?.length) {
    throw new Error("No ON_SALE events found. Create an event first.");
  }

  const event = EVENT_ID
    ? res.body.content.find((e) => e.id === EVENT_ID)
    : res.body.content.find((e) => !e.queueEnabled && e.availableTickets > 0) || res.body.content[0];

  if (!event) throw new Error(`Event ${EVENT_ID} not found`);

  // Get first tier
  const eventDetail = await request("GET", `${BASE_URL}/events/${event.id}`, null, token);
  if (eventDetail.status !== 200 || !eventDetail.body?.ticketTiers?.length) {
    throw new Error(`Event ${event.id} has no ticket tiers`);
  }

  const tier = TIER_ID
    ? eventDetail.body.ticketTiers.find((t) => t.id === TIER_ID)
    : eventDetail.body.ticketTiers[0];

  if (!tier) throw new Error(`Tier not found`);

  return {
    eventId: event.id,
    tierId: tier.id,
    eventName: event.name,
    tierName: tier.name,
    available: event.availableTickets,
    price: tier.price,
  };
}

// ============ MAIN ============

async function main() {
  console.log("=".repeat(70));
  console.log("TICKET BOOKING — CONCURRENT LOAD TEST");
  console.log("=".repeat(70));
  console.log(`Config: ${CONCURRENT_USERS} concurrent users, ${TICKETS_PER_USER} ticket(s) each`);
  if (COUPON_CODE) console.log(`Coupon: ${COUPON_CODE}`);
  console.log();

  const metrics = new Metrics();

  // Step 1: Register/login users
  console.log(`[1/3] Preparing ${CONCURRENT_USERS} test users...`);
  const users = [];

  // Batch register in chunks of 10
  for (let i = 0; i < CONCURRENT_USERS; i += 10) {
    const batch = [];
    for (let j = i; j < Math.min(i + 10, CONCURRENT_USERS); j++) {
      const regStart = Date.now();
      batch.push(
        registerUser(j).then((u) => {
          metrics.record("register", !!u, Date.now() - regStart);
          return u;
        })
      );
    }
    const results = await Promise.all(batch);
    users.push(...results.filter(Boolean));
    process.stdout.write(`\r  Registered: ${users.length}/${CONCURRENT_USERS}`);
  }
  console.log(`\n  Ready: ${users.length} users authenticated`);

  if (users.length === 0) {
    console.error("\nERROR: No users could be authenticated. Is the backend running?");
    process.exit(1);
  }

  // Step 2: Find event
  console.log("\n[2/3] Finding target event...");
  let eventInfo;
  try {
    eventInfo = await findEventAndTier(users[0].token);
  } catch (e) {
    console.error(`\nERROR: ${e.message}`);
    process.exit(1);
  }
  console.log(`  Event: ${eventInfo.eventName || eventInfo.eventId}`);
  console.log(`  Tier:  ${eventInfo.tierName || eventInfo.tierId}`);
  console.log(`  Available tickets: ${eventInfo.available || "?"}`);
  console.log(`  Price per ticket: $${eventInfo.price || "?"}`);

  // Step 3: FIRE — all users try to buy at once
  console.log(`\n[3/3] FIRING ${users.length} concurrent purchase requests...`);
  const fireStart = Date.now();

  await Promise.all(
    users.map((user) =>
      simulateUser(user, eventInfo.eventId, eventInfo.tierId, metrics)
    )
  );

  const fireDuration = ((Date.now() - fireStart) / 1000).toFixed(1);
  console.log(`\n  All requests completed in ${fireDuration}s`);

  // Step 4: Verify final state
  console.log("\n[4] Verifying final event state...");
  try {
    const finalEvent = await request("GET", `${BASE_URL}/events/${eventInfo.eventId}`, null, users[0].token);
    if (finalEvent.status === 200) {
      const availAfter = finalEvent.body?.availableTickets;
      const statusAfter = finalEvent.body?.status;
      console.log(`  Status: ${statusAfter}`);
      console.log(`  Available tickets: ${eventInfo.available || "?"} → ${availAfter}`);
      console.log(`  Tickets sold: ${(eventInfo.available || 0) - (availAfter || 0)}`);

      if (availAfter < 0) {
        console.error("\n  ⚠️  OVERSELL DETECTED! Available tickets went negative!");
      } else {
        console.log("\n  ✅ No oversell detected — anti-oversell protection worked correctly");
      }
    }
  } catch {
    console.log("  Could not verify final state");
  }

  // Print results
  metrics.print();
}

main().catch((e) => {
  console.error("Load test failed:", e);
  process.exit(1);
});
