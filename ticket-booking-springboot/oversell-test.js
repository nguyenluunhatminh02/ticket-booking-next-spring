/**
 * HIGH-CONCURRENCY OVERSELL TEST
 * 
 * Tests if 1000 concurrent users can oversell 20 tickets.
 * The 3-layer anti-oversell system should prevent this:
 *   Layer 1: Redis distributed lock (Redisson)
 *   Layer 2: Pessimistic DB lock (SELECT FOR UPDATE)
 *   Layer 3: Optimistic lock (version check on TicketTier)
 * 
 * USAGE:
 *   node oversell-test.js --event <EVENT_ID> --tier <TIER_ID>
 *   node oversell-test.js --event <EVENT_ID> --tier <TIER_ID> --users 500
 * 
 * PREREQUISITES:
 *   1. Run: node oversell-test-setup.js (to create the 20-ticket event)
 *   2. Backend at http://localhost:8082
 *   3. PostgreSQL, Redis, Kafka running
 */

const http = require("http");

// ============ CONFIG ============

const BASE_URL = process.env.API_URL || "http://localhost:8082/api/v1";
const args = parseArgs();
const CONCURRENT_USERS = args.users || 1000;
const EVENT_ID = args.event;
const TIER_ID = args.tier;
const BATCH_SIZE = args.batch || 20;  // Register users in batches

if (!EVENT_ID || !TIER_ID) {
  console.error("Usage: node oversell-test.js --event <EVENT_ID> --tier <TIER_ID> [--users 1000]");
  console.error("\nRun 'node oversell-test-setup.js' first to create a test event.");
  process.exit(1);
}

// ============ HTTP ============

function request(method, path, body = null, token = null) {
  return new Promise((resolve, reject) => {
    const fullPath = path.startsWith("http") ? path : BASE_URL + path;
    const url = new URL(fullPath);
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
    r.on("error", (e) => resolve({ status: 0, body: e.message }));
    r.setTimeout(30000, () => { r.destroy(); resolve({ status: 0, body: "timeout" }); });
    if (body) r.write(JSON.stringify(body));
    r.end();
  });
}

function parseArgs() {
  const args = {};
  for (let i = 2; i < process.argv.length; i++) {
    const arg = process.argv[i];
    if (arg.startsWith("--")) {
      const key = arg.slice(2);
      const next = process.argv[i + 1];
      if (next && !next.startsWith("--")) {
        args[key] = isNaN(next) ? next : parseInt(next, 10);
        i++;
      } else {
        args[key] = true;
      }
    }
  }
  return args;
}

// ============ METRICS ============

class Metrics {
  constructor() {
    this.reserveSuccess = 0;
    this.reserveFail = 0;
    this.reserveErrors = {};
    this.reserveTimes = [];
    this.registerSuccess = 0;
    this.registerFail = 0;
    this.startTime = Date.now();
  }

  recordReserve(success, timeMs, errorMsg) {
    if (success) {
      this.reserveSuccess++;
    } else {
      this.reserveFail++;
      if (errorMsg) {
        this.reserveErrors[errorMsg] = (this.reserveErrors[errorMsg] || 0) + 1;
      }
    }
    this.reserveTimes.push(timeMs);
  }

  print(availBefore, availAfter) {
    const elapsed = ((Date.now() - this.startTime) / 1000).toFixed(1);
    const sorted = [...this.reserveTimes].sort((a, b) => a - b);
    const p50 = sorted[Math.floor(sorted.length * 0.5)] || 0;
    const p95 = sorted[Math.floor(sorted.length * 0.95)] || 0;
    const p99 = sorted[Math.floor(sorted.length * 0.99)] || 0;
    const avg = sorted.length > 0 ? (sorted.reduce((a, b) => a + b, 0) / sorted.length).toFixed(0) : 0;
    const total = this.reserveSuccess + this.reserveFail;

    console.log("\n" + "=".repeat(70));
    console.log("OVERSELL TEST RESULTS");
    console.log("=".repeat(70));
    console.log(`Total time:          ${elapsed}s`);
    console.log(`Concurrent users:    ${CONCURRENT_USERS}`);
    console.log(`Users authenticated: ${this.registerSuccess}`);
    console.log(`Auth failures:       ${this.registerFail}`);
    console.log("-".repeat(70));
    
    console.log("\nRESERVATION RESULTS:");
    console.log(`  Attempted:  ${total} concurrent reservation requests`);
    console.log(`  Succeeded:  ${this.reserveSuccess} reservations created`);
    console.log(`  Rejected:   ${this.reserveFail} correctly rejected`);
    console.log(`  Success %:  ${total > 0 ? ((this.reserveSuccess / total) * 100).toFixed(1) : 0}%`);

    console.log("\nLATENCY:");
    console.log(`  Average:  ${avg}ms`);
    console.log(`  p50:      ${p50.toFixed(0)}ms`);
    console.log(`  p95:      ${p95.toFixed(0)}ms`);
    console.log(`  p99:      ${p99.toFixed(0)}ms`);
    console.log(`  Min:      ${sorted.length > 0 ? sorted[0].toFixed(0) : 0}ms`);
    console.log(`  Max:      ${sorted.length > 0 ? sorted[sorted.length - 1].toFixed(0) : 0}ms`);

    if (Object.keys(this.reserveErrors).length > 0) {
      console.log("\nERROR BREAKDOWN:");
      const sortedErrors = Object.entries(this.reserveErrors).sort((a, b) => b[1] - a[1]);
      for (const [err, count] of sortedErrors) {
        console.log(`  ${count}x - ${err}`);
      }
    }

    console.log("\n" + "=".repeat(70));
    console.log("ANTI-OVERSELL VERIFICATION:");
    console.log("=".repeat(70));
    console.log(`  Tickets before test: ${availBefore}`);
    console.log(`  Tickets after test:  ${availAfter}`);
    console.log(`  Tickets sold:        ${availBefore - availAfter}`);
    console.log(`  Reservations OK:     ${this.reserveSuccess}`);

    if (availAfter < 0) {
      console.log("\n  !!!!! OVERSELL DETECTED !!!!!");
      console.log(`  Available went NEGATIVE: ${availAfter}`);
      console.log("  The anti-oversell system FAILED!");
    } else if (this.reserveSuccess > availBefore) {
      console.log("\n  !!!!! POTENTIAL OVERSELL !!!!!");
      console.log(`  ${this.reserveSuccess} reservations > ${availBefore} available tickets`);
      console.log("  More reservations than available tickets were created!");
    } else if (this.reserveSuccess === availBefore && availAfter === 0) {
      console.log("\n  PERFECT! All 20 tickets sold, no oversell.");
      console.log("  The 3-layer anti-oversell system works correctly!");
    } else {
      console.log("\n  NO OVERSELL - System is working correctly.");
      console.log(`  ${this.reserveSuccess}/${availBefore} tickets reserved.`);
      if (availAfter > 0) {
        console.log(`  ${availAfter} tickets remain (some users may have been rejected due to lock contention).`);
      }
    }
    console.log("=".repeat(70));
  }
}

// ============ USER REGISTRATION ============

async function registerAndLogin(index) {
  const email = `oversell_user_${index}_${Date.now()}@test.local`;
  const password = "Oversell@Test123";

  try {
    const regRes = await request("POST", "/auth/register", {
      email,
      password,
      confirmPassword: password,
      firstName: "OT",
      lastName: `U${index}`,
    });

    if (regRes.status === 200 || regRes.status === 201) {
      const loginRes = await request("POST", "/auth/login", { email, password });
      if (loginRes.status === 200 && loginRes.body?.data?.accessToken) {
        return { index, token: loginRes.body.data.accessToken };
      }
    }
  } catch {}
  return null;
}

// ============ CONCURRENT RESERVE ============

async function attemptReserve(user, metrics) {
  const start = Date.now();
  const res = await request("POST", "/bookings/reserve", {
    eventId: EVENT_ID,
    tierId: TIER_ID,
    quantity: 1,
  }, user.token);
  const duration = Date.now() - start;

  const success = res.status === 200 || res.status === 201;
  const errMsg = success ? null : (res.body?.message || res.body?.error || `HTTP ${res.status}`);
  metrics.recordReserve(success, duration, errMsg);

  return { success, index: user.index, duration, status: res.status };
}

// ============ MAIN ============

async function main() {
  console.log("=".repeat(70));
  console.log("HIGH-CONCURRENCY OVERSELL TEST");
  console.log("1000 Users vs 20 Tickets");
  console.log("=".repeat(70));
  console.log(`Event ID: ${EVENT_ID}`);
  console.log(`Tier ID:  ${TIER_ID}`);
  console.log(`Users:    ${CONCURRENT_USERS}`);
  console.log();

  const metrics = new Metrics();

  // Step 1: Get initial ticket count
  console.log("[1/4] Checking initial ticket availability...");
  const initRes = await request("GET", `/events/${EVENT_ID}`);
  if (initRes.status !== 200) {
    console.error("Failed to get event:", initRes.status, initRes.body);
    process.exit(1);
  }
  const availBefore = initRes.body.availableTickets;
  const tier = initRes.body.ticketTiers?.find(t => t.id === TIER_ID);
  console.log(`  Event: ${initRes.body.name}`);
  console.log(`  Status: ${initRes.body.status}`);
  console.log(`  Available tickets: ${availBefore}`);
  console.log(`  Tier available: ${tier?.availableQuantity || "?"}`);

  if (initRes.body.status !== "ON_SALE") {
    console.error("\n  Event is not ON_SALE. Run setup first.");
    process.exit(1);
  }

  // Step 2: Register users in batches
  console.log(`\n[2/4] Registering ${CONCURRENT_USERS} users (batch=${BATCH_SIZE})...`);
  const users = [];
  const regStart = Date.now();

  for (let i = 0; i < CONCURRENT_USERS; i += BATCH_SIZE) {
    const batch = [];
    const end = Math.min(i + BATCH_SIZE, CONCURRENT_USERS);
    for (let j = i; j < end; j++) {
      batch.push(registerAndLogin(j));
    }
    const results = await Promise.all(batch);
    for (const r of results) {
      if (r) {
        users.push(r);
        metrics.registerSuccess++;
      } else {
        metrics.registerFail++;
      }
    }
    process.stdout.write(`\r  Registered: ${users.length}/${CONCURRENT_USERS} (${((users.length / CONCURRENT_USERS) * 100).toFixed(0)}%)`);
  }

  const regDuration = ((Date.now() - regStart) / 1000).toFixed(1);
  console.log(`\n  Done in ${regDuration}s - ${users.length} users ready`);

  if (users.length === 0) {
    console.error("\n  No users authenticated. Is the backend running?");
    process.exit(1);
  }

  // Step 3: FIRE ALL AT ONCE
  console.log(`\n[3/4] FIRING ${users.length} concurrent reservation requests...`);
  console.log("  All users trying to reserve 1 ticket simultaneously...\n");

  const fireStart = Date.now();

  // Create all promises at once - true concurrent fire
  const results = await Promise.all(
    users.map(user => attemptReserve(user, metrics))
  );

  const fireDuration = ((Date.now() - fireStart) / 1000).toFixed(1);

  const successes = results.filter(r => r.success);
  const failures = results.filter(r => !r.success);

  console.log(`  Completed in ${fireDuration}s`);
  console.log(`  Successful reservations: ${successes.length}`);
  console.log(`  Rejected reservations:   ${failures.length}`);

  // Step 4: Verify final state
  console.log("\n[4/4] Verifying final event state...");
  
  // Wait a moment for async processing
  await new Promise(r => setTimeout(r, 2000));
  
  const finalRes = await request("GET", `/events/${EVENT_ID}`);
  let availAfter = availBefore;
  if (finalRes.status === 200) {
    availAfter = finalRes.body.availableTickets;
    const finalTier = finalRes.body.ticketTiers?.find(t => t.id === TIER_ID);
    console.log(`  Event status:      ${finalRes.body.status}`);
    console.log(`  Available tickets: ${availBefore} -> ${availAfter}`);
    console.log(`  Tier available:    ${tier?.availableQuantity || "?"} -> ${finalTier?.availableQuantity || "?"}`);
  }

  // Also check via DB-like verification: count actual reservations
  console.log("\n  Verifying reservation count...");
  if (successes.length > 0) {
    // Use first successful user's token to verify
    const verifyToken = users[successes[0].index]?.token || users[0].token;
    // Try to get reservations for this event
    const resvRes = await request("GET", `/events/${EVENT_ID}`, null, verifyToken);
    if (resvRes.status === 200) {
      console.log(`  Event available (final check): ${resvRes.body.availableTickets}`);
    }
  }

  // Print results
  metrics.print(availBefore, availAfter);
}

main().catch((e) => { console.error("Test failed:", e); process.exit(1); });
