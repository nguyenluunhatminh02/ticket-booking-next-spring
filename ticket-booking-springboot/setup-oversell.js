const http = require("http");

function req(m, p, b, t) {
  return new Promise((res, rej) => {
    const u = new URL("http://localhost:8082/api/v1" + p);
    const o = { hostname: u.hostname, port: 8082, path: u.pathname + u.search, method: m, headers: { "Content-Type": "application/json", ...(t ? { Authorization: "Bearer " + t } : {}) } };
    const r = http.request(o, (rs) => { let d = ""; rs.on("data", c => d += c); rs.on("end", () => { try { res({ status: rs.statusCode, body: JSON.parse(d) }); } catch { res({ status: rs.statusCode, body: d }); } }); });
    r.on("error", rej);
    if (b) r.write(JSON.stringify(b));
    r.end();
  });
}

async function main() {
  console.log("=== OVERSELL TEST SETUP (20 tickets for 1000 users) ===\n");

  const email = "oversell_admin_1773801279484@test.local";
  const password = "OversellT3st!@9";

  // 1. Login
  console.log("[1] Logging in...");
  const lr = await req("POST", "/auth/login", { email, password });
  if (lr.status !== 200) {
    console.error("   Login failed:", lr.status, JSON.stringify(lr.body).substring(0, 200));
    process.exit(1);
  }
  const token = lr.body.data.accessToken;
  console.log("   OK");

  // 2. Find venue
  console.log("[2] Finding venue...");
  let venueId;
  const vr = await req("GET", "/venues?size=1", null, token);
  if (vr.status === 200) {
    const venues = vr.body?.content || vr.body || [];
    if (Array.isArray(venues) && venues.length > 0) venueId = venues[0].id;
  }
  if (!venueId) {
    const cvr = await req("POST", "/venues", {
      name: "Oversell Test Arena", address: "456 Le Loi", city: "HCMC", country: "Vietnam", capacity: 100
    }, token);
    venueId = cvr.body?.id;
  }
  console.log("   Venue:", venueId);

  // 3. Create event (DRAFT) - no ticketTiers in body, add separately
  console.log("[3] Creating event...");
  const now = new Date();
  const eventDate = new Date(now.getTime() + 7 * 24 * 60 * 60 * 1000);
  const er = await req("POST", "/events", {
    name: "OVERSELL TEST " + now.toISOString().replace(/[:.]/g, "-"),
    description: "1000 users vs 20 tickets concurrency test",
    category: "CONCERT",
    venueId,
    eventDate: eventDate.toISOString(),
    maxTicketsPerUser: 1,
    queueEnabled: false,
  }, token);

  if (er.status !== 201 && er.status !== 200) {
    console.error("   Event creation failed:", er.status, JSON.stringify(er.body).substring(0, 500));
    process.exit(1);
  }
  const eventId = er.body.id;
  console.log("   Event:", eventId, "Status:", er.body.status);

  // 4. Add ticket tier (20 tickets) - seats auto-generated
  console.log("[4] Adding GENERAL tier (20 tickets)...");
  const tr = await req("POST", `/events/${eventId}/tiers`, {
    name: "GENERAL",
    description: "General Admission - Only 20 available",
    price: 10.00,
    currency: "USD",
    totalQuantity: 20,
    maxPerUser: 1,
    sortOrder: 1,
  }, token);

  if (tr.status !== 201 && tr.status !== 200) {
    console.error("   Tier creation failed:", tr.status, JSON.stringify(tr.body).substring(0, 500));
    process.exit(1);
  }
  console.log("   Tier created:", tr.body?.id || "OK");

  // 5. Publish event (DRAFT -> ON_SALE)
  console.log("[5] Publishing event (ON_SALE)...");
  const pr = await req("POST", `/events/${eventId}/publish`, null, token);
  if (pr.status !== 200) {
    console.error("   Publish failed:", pr.status, JSON.stringify(pr.body).substring(0, 200));
    const pr2 = await req("PATCH", `/events/${eventId}/publish`, null, token);
    if (pr2.status !== 200) {
      const pr3 = await req("PUT", `/events/${eventId}/publish`, null, token);
      console.log("   PUT publish:", pr3.status);
    }
  } else {
    console.log("   Published! Status:", pr.body?.status);
  }

  // 6. Verify
  console.log("[6] Verifying...");
  const fr = await req("GET", `/events/${eventId}`, null, token);
  if (fr.status === 200) {
    const e = fr.body;
    const t = e.ticketTiers?.[0];
    console.log("   Event:     ", e.name);
    console.log("   Status:    ", e.status);
    console.log("   Total:     ", e.totalTickets);
    console.log("   Available: ", e.availableTickets);
    console.log("   Tier ID:   ", t?.id);
    console.log("   Tier Avail:", t?.availableQuantity);
    console.log("   Tier Total:", t?.totalQuantity);

    // Check seats
    const sr = await req("GET", `/events/${eventId}/seats`, null, token);
    if (sr.status === 200) {
      const seats = sr.body?.content || sr.body || [];
      const avail = Array.isArray(seats) ? seats.filter(s => s.status === "AVAILABLE").length : "?";
      console.log("   Seats:     ", Array.isArray(seats) ? seats.length : "?", `(${avail} available)`);
    }

    console.log("\n" + "=".repeat(60));
    console.log("RUN THE OVERSELL TEST:");
    console.log("=".repeat(60));
    console.log(`\n  node oversell-test.js --event ${e.id} --tier ${t?.id}\n`);
    console.log(`  node oversell-test.js --event ${e.id} --tier ${t?.id} --users 500\n`);
  }
}

main().catch(e => { console.error(e); process.exit(1); });
