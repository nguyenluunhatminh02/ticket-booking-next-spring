/**
 * Oversell Test Setup
 * Creates an event with EXACTLY 20 tickets for high-concurrency oversell testing
 * 
 * Usage: node oversell-test-setup.js
 */

const http = require("http");

const BASE_URL = "http://localhost:8082/api/v1";

function req(method, path, body, token) {
  return new Promise((resolve, reject) => {
    const url = new URL(path.startsWith("http") ? path : BASE_URL + path);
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

async function main() {
  console.log("=".repeat(60));
  console.log("OVERSELL TEST SETUP - 20 Tickets for 1000 Users");
  console.log("=".repeat(60));

  const email = `oversell_admin_${Date.now()}@test.local`;
  const password = "OversellT3st!@9";

  // 1. Register
  console.log("\n[1] Registering admin user...");
  await req("POST", "/auth/register", {
    email,
    password,
    confirmPassword: password,
    firstName: "Oversell",
    lastName: "Admin",
  });

  // 2. Login
  console.log("[2] Logging in...");
  const loginRes = await req("POST", "/auth/login", { email, password });
  if (loginRes.status !== 200) {
    console.error("Login failed:", loginRes.body?.message || loginRes.status);
    process.exit(1);
  }
  const token = loginRes.body.data.accessToken;
  console.log("    OK - authenticated");

  // 3. Check roles
  const me = await req("GET", "/auth/me", null, token);
  const roles = me.body?.roles || [];
  const isAdmin = roles.some((r) => r === "ROLE_ADMIN" || r === "ADMIN");

  if (!isAdmin) {
    console.log("\n    User is NOT admin. Granting admin role via DB...");
    console.log("    Run this SQL:");
    console.log(`    INSERT INTO user_roles (user_id, role_id)`);
    console.log(`    SELECT u.id, r.id FROM users u, roles r`);
    console.log(`    WHERE u.email = '${email}' AND r.name = 'ROLE_ADMIN';`);
    console.log("\n    Then re-run this script.");

    // Try to use an existing admin
    console.log("\n    Trying existing admin accounts...");
    const existingAdmins = [
      { email: "oversell_admin_1773801279484@test.local", password: "OversellT3st!@9" },
      { email: "setup_admin_1770982132396@test.local", password: "T3st!ng@Pwd9" },
      { email: "loadtest_admin@test.local", password: "T3st!ng@Pwd9" },
    ];

    let adminToken = null;
    for (const admin of existingAdmins) {
      const res = await req("POST", "/auth/login", admin);
      if (res.status === 200 && res.body?.data?.accessToken) {
        const meRes = await req("GET", "/auth/me", null, res.body.data.accessToken);
        const adminRoles = meRes.body?.roles || [];
        if (adminRoles.some((r) => r === "ROLE_ADMIN" || r === "ADMIN")) {
          adminToken = res.body.data.accessToken;
          console.log(`    Found admin: ${admin.email}`);
          break;
        }
      }
    }

    if (!adminToken) {
      console.error("\n    No admin user available. Grant admin role first.");
      process.exit(1);
    }

    // Use admin token for the rest
    return await setupEvent(adminToken, email);
  }

  return await setupEvent(token, email);
}

async function setupEvent(token, email) {
  // 4. Create or find venue
  console.log("\n[3] Setting up venue...");
  let venueId;
  const venueRes = await req("POST", "/venues", {
    name: "Oversell Test Arena",
    address: "456 Le Loi, District 1",
    city: "Ho Chi Minh City",
    country: "Vietnam",
    capacity: 100,
    latitude: 10.7769,
    longitude: 106.7009,
  }, token);

  if (venueRes.status === 201 || venueRes.status === 200) {
    venueId = venueRes.body.id;
  } else {
    // Try to find existing
    const venuesRes = await req("GET", "/venues", null, token);
    const venues = venuesRes.body?.content || venuesRes.body || [];
    if (Array.isArray(venues) && venues.length > 0) {
      venueId = venues[0].id;
    }
  }

  if (!venueId) {
    console.error("    Failed to create/find venue");
    process.exit(1);
  }
  console.log(`    Venue ID: ${venueId}`);

  // 5. Create event with EXACTLY 20 tickets
  console.log("\n[4] Creating event with 20 tickets...");
  const now = new Date();
  const eventDate = new Date(now.getTime() + 7 * 24 * 60 * 60 * 1000);

  const eventRes = await req("POST", "/events", {
    name: `OVERSELL TEST - ${now.toISOString().split("T")[0]} - 20 Tickets`,
    description: "High-concurrency oversell test: 1000 users compete for 20 tickets",
    category: "CONCERT",
    venueId,
    eventDate: eventDate.toISOString(),
    totalTickets: 20,
    maxTicketsPerUser: 1,
    queueEnabled: false,
    ticketTiers: [
      {
        name: "GENERAL",
        description: "General Admission - Only 20 available",
        price: 10.00,
        currency: "USD",
        totalQuantity: 20,
        maxPerUser: 1,
        sortOrder: 1,
      },
    ],
  }, token);

  if (eventRes.status !== 201 && eventRes.status !== 200) {
    console.error("    Event creation failed:", eventRes.status, JSON.stringify(eventRes.body).substring(0, 500));
    process.exit(1);
  }

  const event = eventRes.body;
  console.log(`    Event created: ${event.id}`);
  console.log(`    Name: ${event.name}`);
  console.log(`    Total tickets: ${event.totalTickets}`);
  console.log(`    Available tickets: ${event.availableTickets}`);

  // 6. Put event ON_SALE
  if (event.status !== "ON_SALE") {
    console.log("\n[5] Setting event status to ON_SALE...");
    const saleRes = await req("POST", `/events/${event.id}/status`, { status: "ON_SALE" }, token);
    if (saleRes.status === 200) {
      console.log(`    Status: ${saleRes.body?.status || "ON_SALE"}`);
    } else {
      // Try PATCH or PUT
      const saleRes2 = await req("PUT", `/events/${event.id}/status`, { status: "ON_SALE" }, token);
      if (saleRes2.status === 200) {
        console.log(`    Status: ON_SALE`);
      } else {
        const saleRes3 = await req("PATCH", `/events/${event.id}/status`, { status: "ON_SALE" }, token);
        console.log(`    Status update: ${saleRes3.status} ${JSON.stringify(saleRes3.body).substring(0, 200)}`);
      }
    }
  }

  // 7. Verify final state
  console.log("\n[6] Verifying event state...");
  const finalRes = await req("GET", `/events/${event.id}`, null, token);
  if (finalRes.status === 200) {
    const e = finalRes.body;
    console.log(`    Event ID:    ${e.id}`);
    console.log(`    Status:      ${e.status}`);
    console.log(`    Total:       ${e.totalTickets}`);
    console.log(`    Available:   ${e.availableTickets}`);
    if (e.ticketTiers && e.ticketTiers.length > 0) {
      const tier = e.ticketTiers[0];
      console.log(`    Tier ID:     ${tier.id}`);
      console.log(`    Tier:        ${tier.name} - $${tier.price}`);
      console.log(`    Tier Total:  ${tier.totalQuantity}`);
      console.log(`    Tier Avail:  ${tier.availableQuantity}`);
    }
  }

  // Summary
  const tier = finalRes.body?.ticketTiers?.[0];
  console.log("\n" + "=".repeat(60));
  console.log("SETUP COMPLETE!");
  console.log("=".repeat(60));
  console.log(`\nRun the oversell test with:`);
  console.log(`  node oversell-test.js --event ${event.id} --tier ${tier?.id || "TIER_ID"}`);
  console.log(`\nOr with K6:`);
  console.log(`  k6 run oversell-test-k6.js -e EVENT_ID=${event.id} -e TIER_ID=${tier?.id || "TIER_ID"}`);
  console.log();
}

main().catch((e) => { console.error("Setup failed:", e); process.exit(1); });
