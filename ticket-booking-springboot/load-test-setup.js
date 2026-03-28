/**
 * Setup script for load testing
 * Creates an admin user and test event with tickets
 * 
 * Usage: node load-test-setup.js
 */

const http = require("http");

const BASE_URL = "http://localhost:8082/api/v1";

function req(method, path, body, token) {
  return new Promise((resolve, reject) => {
    const url = new URL(path, BASE_URL.endsWith("/") ? BASE_URL : BASE_URL + "/");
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
  console.log("=== Load Test Setup ===\n");

  // 1. Register a user
  const email = "setup_admin_1770982132396@test.local";
  const password = "T3st!ng@Pwd9";

  console.log("1. Registering test user...");
  const regRes = await req("POST", `${BASE_URL}/auth/register`, {
    email,
    password,
    confirmPassword: password,
    firstName: "LoadTest",
    lastName: "Admin",
  });
  console.log(`   Register: ${regRes.status} ${regRes.status === 201 ? "OK" : regRes.status === 400 ? "(already exists)" : ""}`);

  // 2. Login
  console.log("2. Logging in...");
  const loginRes = await req("POST", `${BASE_URL}/auth/login`, { email, password });
  if (loginRes.status !== 200) {
    console.error(`   Login failed: ${loginRes.status}`, loginRes.body?.message || "");
    console.log("\n   TIP: If email not verified, ensure app.skip-email-verification=true in application-dev.yml");
    console.log("   You may need to manually verify the user in DB:");
    console.log("   UPDATE users SET email_verified = true WHERE email = 'loadtest_admin@test.local';");
    process.exit(1);
  }
  const token = loginRes.body.data.accessToken;
  console.log("   Login: OK");

  // 3. Get user info
  const me = await req("GET", `${BASE_URL}/auth/me`, null, token);
  const roles = me.body?.roles || [];
  console.log(`   Roles: ${roles.join(", ") || "USER (no admin)"}`);

  const isAdmin = roles.some((r) => r === "ROLE_ADMIN" || r === "ADMIN");
  if (!isAdmin) {
    console.log("\n   ⚠️  User is NOT admin. Grant admin role:");
    console.log("   INSERT INTO user_roles (user_id, role_id) SELECT u.id, r.id FROM users u, roles r WHERE u.email = 'loadtest_admin@test.local' AND r.name = 'ROLE_ADMIN';");
    console.log("\n   After running SQL, re-run this script.");
    process.exit(1);
  }

  // 4. Create venue
  console.log("\n3. Creating venue...");
  const venueRes = await req("POST", `${BASE_URL}/venues`, {
    name: "Load Test Arena",
    address: "123 Nguyen Hue, District 1",
    city: "Ho Chi Minh City",
    country: "Vietnam",
    capacity: 5000,
    latitude: 10.7769,
    longitude: 106.7009,
  }, token);
  
  let venueId;
  if (venueRes.status === 201) {
    venueId = venueRes.body.id;
    console.log(`   Venue created: ${venueId}`);
  } else {
    console.log(`   Venue creation: ${venueRes.status}`, venueRes.body?.message || "");
    // Try to find existing venue
    const venuesRes = await req("GET", `${BASE_URL}/venues`, null, token);
    if (venuesRes.status === 200 && venuesRes.body?.length > 0) {
      venueId = venuesRes.body[0].id;
      console.log(`   Using existing venue: ${venueId}`);
    } else if (venuesRes.status === 200 && venuesRes.body?.content?.length > 0) {
      venueId = venuesRes.body.content[0].id;
      console.log(`   Using existing venue: ${venueId}`);
    }
  }

  if (!venueId) {
    console.error("   Could not create or find venue");
    process.exit(1);
  }

  // 5. Create event
  console.log("\n4. Creating event...");
  const now = new Date();
  const eventDate = new Date(now.getTime() + 7 * 24 * 60 * 60 * 1000); // 7 days from now
  
  const eventRes = await req("POST", `${BASE_URL}/events`, {
    name: "Load Test Concert " + now.toISOString().split("T")[0],
    description: "Stress test event for concurrent ticket purchasing",
    category: "CONCERT",
    venueId,
    eventDate: eventDate.toISOString(),
    totalTickets: 100,
    maxTicketsPerUser: 4,
    queueEnabled: false,
    ticketTiers: [
      {
        name: "GENERAL",
        description: "General Admission",
        price: 25.00,
        currency: "USD",
        totalQuantity: 80,
        maxPerUser: 4,
        sortOrder: 1,
      },
      {
        name: "VIP",
        description: "VIP Access",
        price: 75.00,
        currency: "USD",
        totalQuantity: 20,
        maxPerUser: 2,
        sortOrder: 2,
      },
    ],
  }, token);

  if (eventRes.status === 201 || eventRes.status === 200) {
    const event = eventRes.body;
    console.log(`   Event created: ${event.id}`);
    console.log(`   Name: ${event.name}`);
    console.log(`   Status: ${event.status}`);
    console.log(`   Total tickets: ${event.totalTickets}`);

    // 6. Put event on sale
    if (event.status !== "ON_SALE") {
      console.log("\n5. Putting event ON_SALE...");
      const saleRes = await req("POST", `${BASE_URL}/events/${event.id}/status`, { status: "ON_SALE" }, token);
      console.log(`   Status update: ${saleRes.status} ${saleRes.body?.status || ""}`);
    }

    // 7. Create coupon
    console.log("\n6. Creating test coupon...");
    const couponRes = await req("POST", `${BASE_URL}/coupons`, {
      code: "LOADTEST20",
      description: "20% off for load testing",
      discountType: "PERCENTAGE",
      discountValue: 20,
      maxUses: 50,
      maxUsesPerUser: 1,
      validFrom: now.toISOString(),
      validUntil: new Date(now.getTime() + 30 * 24 * 60 * 60 * 1000).toISOString(),
    }, token);
    console.log(`   Coupon: ${couponRes.status} ${couponRes.status === 201 || couponRes.status === 200 ? "LOADTEST20 created" : couponRes.body?.message || ""}`);

    // Summary
    console.log("\n" + "=".repeat(60));
    console.log("SETUP COMPLETE! Run load test with:");
    console.log("=".repeat(60));
    console.log(`\n  node load-test.js --users 50 --event ${event.id}`);
    console.log(`  node load-test.js --users 50 --event ${event.id} --coupon LOADTEST20`);
    if (event.ticketTiers?.length > 0) {
      console.log(`  node load-test.js --users 50 --event ${event.id} --tier ${event.ticketTiers[0].id}`);
    }
    console.log(`\n  # K6 (if installed):`);
    console.log(`  k6 run load-test-k6.js -e EVENT_ID=${event.id} -e COUPON=LOADTEST20`);
    console.log();
  } else {
    console.log(`   Event creation failed: ${eventRes.status}`, JSON.stringify(eventRes.body).substring(0, 500));
  }
}

main().catch((e) => { console.error("Setup failed:", e); process.exit(1); });
