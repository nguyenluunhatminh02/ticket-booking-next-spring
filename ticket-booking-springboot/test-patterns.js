/**
 * ============================================================
 * DESIGN PATTERNS TEST SUITE
 * ============================================================
 * Tests Saga Pattern (with compensation), Strategy Pattern,
 * Template Method, and other patterns in the ticket booking system.
 *
 * Usage:
 *   node test-patterns.js
 *
 * Prerequisites:
 *   - Backend running on localhost:8082
 *   - PostgreSQL + Redis running (Docker Compose)
 *   - Admin user seeded (V21__seed_admin_user.sql)
 * ============================================================
 */

const http = require("http");

const BASE_URL = "http://localhost:8082/api/v1";
let TOKEN = null;
let TEST_EVENT_ID = null;
let TEST_TIER_ID = null;
let TEST_VIP_TIER_ID = null;
let SAGA_ID = null;

const PASS = "\x1b[32m✓ PASS\x1b[0m";
const FAIL = "\x1b[31m✗ FAIL\x1b[0m";
const INFO = "\x1b[36mℹ\x1b[0m";
const WARN = "\x1b[33m⚠\x1b[0m";

let passed = 0;
let failed = 0;

// ─── HTTP helper ─────────────────────────────────────────
function req(method, path, body, token) {
  return new Promise((resolve, reject) => {
    const fullUrl = path.startsWith("http") ? path : `${BASE_URL}${path}`;
    const url = new URL(fullUrl);
    const opts = {
      hostname: url.hostname,
      port: url.port || 8082,
      path: url.pathname + url.search,
      method,
      headers: {
        "Content-Type": "application/json",
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
      },
    };
    const r = http.request(opts, (res) => {
      let d = "";
      res.on("data", (c) => (d += c));
      res.on("end", () => {
        try { resolve({ status: res.statusCode, body: JSON.parse(d) }); }
        catch { resolve({ status: res.statusCode, body: d }); }
      });
    });
    r.on("error", reject);
    if (body) r.write(JSON.stringify(body));
    r.end();
  });
}

function assert(condition, testName, details) {
  if (condition) {
    console.log(`  ${PASS} ${testName}`);
    passed++;
  } else {
    console.log(`  ${FAIL} ${testName}${details ? " — " + details : ""}`);
    failed++;
  }
}

function header(text) {
  console.log(`\n${"═".repeat(60)}`);
  console.log(`  ${text}`);
  console.log(`${"═".repeat(60)}`);
}

function section(text) {
  console.log(`\n  ── ${text} ──`);
}

// ─── SETUP ───────────────────────────────────────────────
async function setup() {
  header("SETUP: Register + Login + Create Event");

  const email = `saga_test_${Date.now()}@test.local`;
  const password = "S@gaP4ttErn!2024";

  // Register
  const regRes = await req("POST", "/auth/register", {
    email,
    password,
    confirmPassword: password,
    firstName: "Saga",
    lastName: "Tester",
  });
  console.log(`  ${INFO} Register: ${regRes.status}`);

  // Login
  const loginRes = await req("POST", "/auth/login", { email, password });
  if (loginRes.status !== 200) {
    console.log(`  ${FAIL} Login failed: ${loginRes.status}`, loginRes.body?.message || "");
    console.log(`  ${WARN} Make sure app.skip-email-verification=true in application-dev.yml`);
    
    // Try admin login
    console.log(`  ${INFO} Trying admin login...`);
    const adminLogin = await req("POST", "/auth/login", {
      email: "admin@ticketbooking.com",
      password: "Admin@123456",
    });
    if (adminLogin.status === 200) {
      TOKEN = adminLogin.body.data?.accessToken || adminLogin.body.accessToken;
      console.log(`  ${PASS} Admin login successful`);
    } else {
      console.error(`  ${FAIL} Cannot authenticate. Aborting.`);
      process.exit(1);
    }
  } else {
    TOKEN = loginRes.body.data?.accessToken || loginRes.body.accessToken;
    console.log(`  ${PASS} Login successful`);
  }

  // Check if admin
  const me = await req("GET", "/auth/me", null, TOKEN);
  const roles = me.body?.roles || [];
  const isAdmin = roles.some((r) => r === "ROLE_ADMIN" || r === "ADMIN");
  console.log(`  ${INFO} Roles: ${roles.join(", ") || "USER"} ${isAdmin ? "(admin)" : ""}`);

  // Get or create event
  console.log(`  ${INFO} Finding suitable event...`);
  const eventsRes = await req("GET", "/events?status=ON_SALE&size=5", null, TOKEN);
  
  if (eventsRes.status === 200) {
    const events = eventsRes.body?.content || eventsRes.body || [];
    const suitable = events.find(
      (e) => e.availableTickets > 2 && e.ticketTiers?.length > 0
    );

    if (suitable) {
      TEST_EVENT_ID = suitable.id;
      TEST_TIER_ID = suitable.ticketTiers[0]?.id;
      TEST_VIP_TIER_ID = suitable.ticketTiers.find(t => 
        t.name?.toUpperCase().includes("VIP") || t.name?.toUpperCase().includes("PREMIUM")
      )?.id || TEST_TIER_ID;
      console.log(`  ${PASS} Found event: ${suitable.name} (${TEST_EVENT_ID})`);
      console.log(`  ${INFO} Tier: ${TEST_TIER_ID}, VIP Tier: ${TEST_VIP_TIER_ID}`);
      console.log(`  ${INFO} Available tickets: ${suitable.availableTickets}`);
      return;
    }
  }

  // Create event if admin
  if (isAdmin) {
    console.log(`  ${INFO} Creating test event...`);

    // Create venue first
    const venueRes = await req("POST", "/venues", {
      name: "Saga Test Venue",
      address: "123 Test Street",
      city: "Ho Chi Minh City",
      country: "Vietnam",
      capacity: 500,
    }, TOKEN);
    const venueId = venueRes.body?.id;

    const now = new Date();
    const eventRes = await req("POST", "/events", {
      name: "Saga Pattern Test " + now.toISOString().split("T")[0],
      description: "Testing Saga Pattern with compensation",
      category: "CONCERT",
      venueId,
      eventDate: new Date(now.getTime() + 14 * 24 * 60 * 60 * 1000).toISOString(),
      totalTickets: 50,
      maxTicketsPerUser: 4,
      queueEnabled: false,
      ticketTiers: [
        {
          name: "GENERAL",
          description: "General Admission",
          price: 30.00,
          currency: "USD",
          totalQuantity: 40,
          maxPerUser: 4,
          sortOrder: 1,
        },
        {
          name: "VIP Premium",
          description: "VIP Premium Access",
          price: 100.00,
          currency: "USD",
          totalQuantity: 10,
          maxPerUser: 2,
          sortOrder: 2,
        },
      ],
    }, TOKEN);

    if (eventRes.status === 201 || eventRes.status === 200) {
      TEST_EVENT_ID = eventRes.body.id;
      TEST_TIER_ID = eventRes.body.ticketTiers?.[0]?.id;
      TEST_VIP_TIER_ID = eventRes.body.ticketTiers?.[1]?.id || TEST_TIER_ID;

      // Put ON_SALE
      await req("POST", `/events/${TEST_EVENT_ID}/status`, { status: "ON_SALE" }, TOKEN);
      console.log(`  ${PASS} Event created & ON_SALE: ${TEST_EVENT_ID}`);
    } else {
      console.log(`  ${FAIL} Event creation failed: ${eventRes.status}`, eventRes.body?.message || "");
    }
  }

  if (!TEST_EVENT_ID || !TEST_TIER_ID) {
    console.error(`  ${FAIL} No event/tier available. Cannot run tests.`);
    process.exit(1);
  }
}

// ─── TEST 1: DESIGN PATTERNS SUMMARY ────────────────────
async function testPatternsSummary() {
  header("TEST 1: Design Patterns Summary (GET /api/v1/patterns/summary)");

  const res = await req("GET", "/patterns/summary");
  assert(res.status === 200, "Patterns summary endpoint returns 200");
  assert(Array.isArray(res.body), "Response is an array of patterns");
  assert(res.body.length >= 8, `At least 8 patterns listed (got ${res.body.length})`);

  const patternNames = res.body.map(p => p.pattern);
  assert(patternNames.some(p => p.includes("Saga")), "Saga pattern listed");
  assert(patternNames.some(p => p.includes("Strategy") && p.includes("Payment")), "Payment Strategy listed");
  assert(patternNames.some(p => p.includes("Strategy") && p.includes("Notification")), "Notification Strategy listed");
  assert(patternNames.some(p => p.includes("Template Method")), "Template Method listed");
  assert(patternNames.some(p => p.includes("Chain of Responsibility")), "Chain of Responsibility listed");
  assert(patternNames.some(p => p.includes("Facade")), "Facade pattern listed");
  assert(patternNames.some(p => p.includes("Observer")), "Observer pattern listed");

  if (res.body.length > 0) {
    console.log(`\n  ${INFO} Patterns found:`);
    res.body.forEach((p) => console.log(`     • ${p.pattern}: ${p.description?.substring(0, 60)}...`));
  }
}

// ─── TEST 2: PRICING STRATEGY + TEMPLATE METHOD ─────────
async function testPricingStrategy() {
  header("TEST 2: Pricing Strategy + Template Method");

  section("Standard tier pricing");
  const stdRes = await req("GET", `/patterns/pricing/${TEST_TIER_ID}?quantity=1`, null, TOKEN);
  assert(stdRes.status === 200, "Standard pricing returns 200");
  assert(stdRes.body?.pattern === "Strategy + Template Method", "Pattern name correct");
  assert(stdRes.body?.calculatedPricePerTicket > 0, `Price calculated: ${stdRes.body?.calculatedPricePerTicket}`);
  assert(
    Array.isArray(stdRes.body?.availableStrategies),
    `Available strategies: ${stdRes.body?.availableStrategies?.join(", ")}`
  );

  section("Group pricing (quantity = 5)");
  const groupRes = await req("GET", `/patterns/pricing/${TEST_TIER_ID}?quantity=5`, null, TOKEN);
  assert(groupRes.status === 200, "Group pricing returns 200");
  console.log(`  ${INFO} Group total: ${groupRes.body?.totalPrice}`);

  if (TEST_VIP_TIER_ID && TEST_VIP_TIER_ID !== TEST_TIER_ID) {
    section("VIP/Premium tier pricing (different strategy)");
    const vipRes = await req("GET", `/patterns/pricing/${TEST_VIP_TIER_ID}?quantity=1`, null, TOKEN);
    assert(vipRes.status === 200, "VIP pricing returns 200");
    assert(vipRes.body?.calculatedPricePerTicket > 0, `VIP price: ${vipRes.body?.calculatedPricePerTicket}`);
    console.log(`  ${INFO} VIP base: ${vipRes.body?.basePrice}, calculated: ${vipRes.body?.calculatedPricePerTicket}`);
  }
}

// ─── TEST 3: NOTIFICATION STRATEGY ──────────────────────
async function testNotificationStrategy() {
  header("TEST 3: Notification Strategy Pattern");

  const res = await req("GET", "/patterns/notifications/channels", null, TOKEN);
  assert(res.status === 200, "Notification channels returns 200");
  assert(res.body?.pattern === "Strategy Pattern (Notification)", "Pattern name correct");
  assert(Array.isArray(res.body?.availableChannels), "Available channels is array");
  assert(
    res.body?.availableChannels?.length >= 2,
    `At least 2 channels: ${res.body?.availableChannels?.join(", ")}`
  );
  assert(
    res.body?.availableChannels?.includes("EMAIL"),
    "EMAIL channel available"
  );
  assert(
    res.body?.availableChannels?.includes("IN_APP"),
    "IN_APP channel available"
  );
}

// ─── TEST 4: SAGA PATTERN — HAPPY PATH ──────────────────
async function testSagaHappyPath() {
  header("TEST 4: Saga Pattern — Happy Path (Reserve → Pay → Tickets)");

  const res = await req("POST", "/saga/book", {
    eventId: TEST_EVENT_ID,
    tierId: TEST_TIER_ID,
    quantity: 1,
    paymentProvider: "STRIPE",
  }, TOKEN);

  console.log(`  ${INFO} Saga response status: ${res.status}`);
  console.log(`  ${INFO} Saga status: ${res.body?.status}`);

  assert(
    res.status === 201 || res.status === 200,
    `Saga creation returns success (${res.status})`
  );
  assert(res.body?.sagaId != null, `Saga ID: ${res.body?.sagaId}`);
  assert(res.body?.status === "COMPLETED", `Saga completed: ${res.body?.status}`);
  assert(res.body?.reservationId != null, `Reservation created: ${res.body?.reservationId}`);
  assert(res.body?.paymentId != null, `Payment processed: ${res.body?.paymentId}`);

  SAGA_ID = res.body?.sagaId;

  // Verify steps
  const steps = res.body?.steps || [];
  assert(steps.length === 3, `3 steps in saga (got ${steps.length})`);

  section("Step details");
  for (const step of steps) {
    assert(
      step.status === "COMPLETED",
      `Step ${step.stepOrder} [${step.stepName}]: ${step.status}`
    );
    console.log(`    ${INFO} Response: ${step.response?.substring(0, 80)}...`);
  }

  // Verify step order
  if (steps.length >= 3) {
    assert(steps[0].stepName === "RESERVE_SEATS", "Step 1: RESERVE_SEATS");
    assert(steps[1].stepName === "PROCESS_PAYMENT", "Step 2: PROCESS_PAYMENT");
    assert(steps[2].stepName === "ISSUE_TICKETS", "Step 3: ISSUE_TICKETS");
  }
}

// ─── TEST 5: SAGA — GET STATUS ──────────────────────────
async function testSagaGetStatus() {
  header("TEST 5: Saga — Get Status");

  if (!SAGA_ID) {
    console.log(`  ${WARN} No saga ID from previous test. Skipping.`);
    return;
  }

  const res = await req("GET", `/saga/${SAGA_ID}`, null, TOKEN);
  assert(res.status === 200, "Get saga returns 200");
  assert(res.body?.sagaId === SAGA_ID, "Correct saga ID returned");
  assert(res.body?.status === "COMPLETED", `Status: ${res.body?.status}`);
  assert(res.body?.steps?.length === 3, "3 steps returned");
  assert(!res.body?.failureReason, "No failure reason");

  section("My sagas list");
  const listRes = await req("GET", "/saga/my-sagas", null, TOKEN);
  assert(listRes.status === 200, "My sagas returns 200");
  assert(Array.isArray(listRes.body), "Response is array");
  assert(listRes.body.length >= 1, `At least 1 saga (got ${listRes.body.length})`);
}

// ─── TEST 6: SAGA — COMPENSATION TEST ───────────────────
async function testSagaCompensation() {
  header("TEST 6: Saga Pattern — Compensation (Rollback)");

  section("Force compensate the completed saga");
  if (!SAGA_ID) {
    console.log(`  ${WARN} No saga ID. Skipping compensation test.`);
    return;
  }

  const compRes = await req("POST", `/saga/${SAGA_ID}/compensate`, null, TOKEN);
  assert(
    compRes.status === 200,
    `Compensation endpoint returns 200 (got ${compRes.status})`
  );
  assert(
    compRes.body?.status === "COMPENSATED",
    `Saga status is COMPENSATED: ${compRes.body?.status}`
  );
  assert(
    compRes.body?.compensationDetails != null,
    "Compensation details present"
  );

  section("Verify compensation steps");
  const steps = compRes.body?.steps || [];
  const compensatedSteps = steps.filter((s) => s.compensated);
  assert(
    compensatedSteps.length >= 1,
    `${compensatedSteps.length} steps compensated`
  );

  for (const step of steps) {
    if (step.compensated) {
      console.log(`    ${PASS} [${step.stepName}] compensated: ${step.compensationDetails?.substring(0, 60)}`);
    } else {
      console.log(`    ${INFO} [${step.stepName}] status: ${step.status}`);
    }
  }

  console.log(`\n  ${INFO} Compensation details: ${compRes.body?.compensationDetails}`);
}

// ─── TEST 7: SAGA — FAILURE SCENARIO ────────────────────
async function testSagaFailure() {
  header("TEST 7: Saga — Failure Scenario (Invalid event → auto-compensate)");

  const fakeEventId = "00000000-0000-0000-0000-000000000000";
  const res = await req("POST", "/saga/book", {
    eventId: fakeEventId,
    tierId: TEST_TIER_ID,
    quantity: 1,
    paymentProvider: "STRIPE",
  }, TOKEN);

  console.log(`  ${INFO} Status: ${res.status}, Saga status: ${res.body?.status}`);

  // Should fail at step 1 (RESERVE_SEATS) because event doesn't exist
  assert(
    res.status === 409 || res.status === 400 || res.status === 404 || res.status === 500,
    `Failed saga returns error status (${res.status})`
  );

  if (res.body?.sagaId) {
    assert(
      res.body.status === "COMPENSATED" || res.body.status === "FAILED",
      `Saga auto-compensated or failed: ${res.body.status}`
    );
    assert(res.body.failureReason != null, `Failure reason: ${res.body.failureReason?.substring(0, 80)}`);

    const steps = res.body.steps || [];
    const failedStep = steps.find((s) => s.status === "FAILED");
    if (failedStep) {
      assert(
        failedStep.stepName === "RESERVE_SEATS",
        `Failed at step: ${failedStep.stepName}`
      );
    }
  } else {
    console.log(`  ${INFO} Server returned error before saga creation (expected for invalid input)`);
  }
}

// ─── TEST 8: EXISTING PATTERNS STILL WORK ───────────────
async function testExistingPatterns() {
  header("TEST 8: Verify Existing Patterns Still Work");

  section("Strategy Pattern: Payment Providers");
  const providersRes = await req("GET", "/payments/providers");
  assert(providersRes.status === 200, "Payment providers endpoint works");
  if (Array.isArray(providersRes.body)) {
    console.log(`  ${INFO} Providers: ${providersRes.body.map(p => p.provider || p.displayName).join(", ")}`);
  }

  section("Facade Pattern: Standard Booking Flow");
  const reserveRes = await req("POST", "/bookings/reserve", {
    eventId: TEST_EVENT_ID,
    tierId: TEST_TIER_ID,
    quantity: 1,
  }, TOKEN);
  assert(
    reserveRes.status === 201 || reserveRes.status === 200,
    `Standard reservation still works (${reserveRes.status})`
  );
  if (reserveRes.body?.id) {
    console.log(`  ${INFO} Reservation: ${reserveRes.body.id} status: ${reserveRes.body.status}`);

    // Cancel it to release seats
    const cancelRes = await req("POST", `/bookings/${reserveRes.body.id}/cancel`, null, TOKEN);
    assert(
      cancelRes.status === 200,
      `Reservation cancelled: ${cancelRes.body?.status}`
    );
  }

  section("Specification Pattern: Event Search");
  const searchRes = await req("GET", "/events?size=3");
  assert(searchRes.status === 200, "Event search works");
}

// ─── MAIN ────────────────────────────────────────────────
async function main() {
  console.log("\n" + "╔" + "═".repeat(58) + "╗");
  console.log("║   DESIGN PATTERNS TEST SUITE — Ticket Booking System    ║");
  console.log("║                                                          ║");
  console.log("║   Patterns: Saga, Strategy, Template Method,             ║");
  console.log("║   Chain of Responsibility, Facade, Observer              ║");
  console.log("╚" + "═".repeat(58) + "╝");

  try {
    await setup();
    await testPatternsSummary();
    await testPricingStrategy();
    await testNotificationStrategy();
    await testSagaHappyPath();
    await testSagaGetStatus();
    await testSagaCompensation();
    await testSagaFailure();
    await testExistingPatterns();
  } catch (e) {
    console.error(`\n  ${FAIL} Unexpected error: ${e.message}`);
    console.error(e.stack);
    failed++;
  }

  // ─── RESULTS ─────────────────────────────────────────────
  header("TEST RESULTS");
  const total = passed + failed;
  console.log(`\n  Total:  ${total}`);
  console.log(`  ${PASS.replace("PASS", `Passed: ${passed}`)}`);
  if (failed > 0) {
    console.log(`  ${FAIL.replace("FAIL", `Failed: ${failed}`)}`);
  } else {
    console.log(`  \x1b[32m✓ All tests passed!\x1b[0m`);
  }
  console.log();

  process.exit(failed > 0 ? 1 : 0);
}

main().catch((e) => {
  console.error("Fatal error:", e);
  process.exit(1);
});
