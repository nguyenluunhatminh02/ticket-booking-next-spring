const http = require("http");

function req(m, p, b, t) {
  return new Promise((res, rej) => {
    const u = new URL("http://localhost:8082/api/v1" + p);
    const o = { hostname: u.hostname, port: 8082, path: u.pathname, method: m, headers: { "Content-Type": "application/json", ...(t ? { Authorization: "Bearer " + t } : {}) } };
    const r = http.request(o, (rs) => { let d = ""; rs.on("data", c => d += c); rs.on("end", () => { try { res({ s: rs.statusCode, b: JSON.parse(d) }); } catch { res({ s: rs.statusCode, b: d }); } }); });
    r.on("error", rej);
    if (b) r.write(JSON.stringify(b));
    r.end();
  });
}

async function main() {
  // Login
  const lr = await req("POST", "/auth/login", { email: "oversell_admin_1773801279484@test.local", password: "OversellT3st!@9" });
  console.log("Login:", lr.s);
  if (lr.s !== 200) {
    console.log("Body:", JSON.stringify(lr.b).substring(0, 300));
    return;
  }
  const token = lr.b.data.accessToken;
  
  // Check roles
  const me = await req("GET", "/auth/me", null, token);
  console.log("Me:", me.s, JSON.stringify(me.b?.roles || me.b?.message || "no data"));
}

main().catch(e => console.error(e));
