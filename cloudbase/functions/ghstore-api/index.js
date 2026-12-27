// 代码货架后台代理：管理员每次写操作校验 GitHub Token + 设备指纹；数据库 API Key 只存在函数环境变量。
const ENV_ID = process.env.TCB_ENV || "automatic-otter-d7f816r01c4085b6";
const DB_BASE = "https://" + ENV_ID + ".api.tcloudbasegateway.com/v1/rdb/rest/rpc/";
const DB_KEY = process.env.DB_API_KEY || "";
const JSON_HEADERS = { "Content-Type": "application/json; charset=utf-8" };

function response(statusCode, obj) {
  return { statusCode, headers: JSON_HEADERS, body: JSON.stringify(obj) };
}
function bodyOf(event) {
  if (!event) return {};
  let b = event.body;
  if (typeof b === "string") {
    if (event.isBase64Encoded) b = Buffer.from(b, "base64").toString("utf8");
    try { return JSON.parse(b || "{}"); } catch (e) { return {}; }
  }
  if (b && typeof b === "object") return b;
  if (event.queryStringParameters) return event.queryStringParameters;
  return event;
}
async function rpc(name, args) {
  if (!DB_KEY) throw new Error("db_key_missing");
  const r = await fetch(DB_BASE + name, {
    method: "POST",
    headers: { "Content-Type": "application/json", Authorization: "Bearer " + DB_KEY },
    body: JSON.stringify(args || {})
  });
  const text = await r.text();
  let data;
  try { data = JSON.parse(text); } catch (e) { data = { error: text.slice(0, 300) }; }
  if (!r.ok) {
    const err = new Error(data && data.error ? data.error : "db_http_" + r.status);
    err.status = r.status;
    err.data = data;
    throw err;
  }
  return data;
}
async function githubUser(token) {
  if (!token) return { error: "token_missing" };
  try {
    const r = await fetch("https://api.github.com/user", {
      headers: { Authorization: "Bearer " + token, "User-Agent": "ghstore-admin", Accept: "application/vnd.github+json" }
    });
    if (r.status === 401 || r.status === 403) return { error: "github_invalid" };
    if (!r.ok) return { error: "github_unavailable" };
    const u = await r.json();
    if (!u || !u.login || !u.id) return { error: "github_invalid" };
    return { login: String(u.login), id: String(u.id) };
  } catch (e) {
    return { error: "github_unavailable" };
  }
}
async function adminAuth(body, allowFallback) {
  const cfg = await rpc("gh_admin_config", {});
  if (!cfg || !cfg.github_login) return { error: "admin_not_configured" };
  let gh = null;
  if (body.token) {
    gh = await githubUser(body.token);
    if (gh.error === "github_invalid") return { error: "github_invalid" };
    if (gh.error === "github_unavailable") {
      if (!allowFallback) return { error: "github_unavailable" };
    } else if (String(gh.id) !== String(cfg.github_id) || gh.login.toLowerCase() !== String(cfg.github_login).toLowerCase()) {
      return { error: "not_primary_admin" };
    }
  } else if (!allowFallback) {
    return { error: "github_token_missing" };
  }
  if (allowFallback && (!gh || gh.error)) {
    if (!body.api_key || body.api_key !== DB_KEY) return { error: "github_unavailable" };
    if (!body.admin_login || String(body.admin_login).toLowerCase() !== String(cfg.github_login).toLowerCase()) {
      return { error: "not_primary_admin" };
    }
    gh = { login: String(cfg.github_login), id: String(cfg.github_id) };
  }
  const uid = String(body.install_id || "");
  const fp = String(body.fingerprint || "").toLowerCase();
  if (cfg.uid && uid !== cfg.uid) return { error: "device_mismatch", can_rebind: true, admin: gh };
  if (cfg.fingerprint && fp !== cfg.fingerprint) return { error: "device_mismatch", can_rebind: true, admin: gh };
  if (!cfg.fingerprint) {
    if (!fp) return { error: "fingerprint_missing", can_rebind: true };
    const bind = await rpc("gh_admin_set_device", { p_login: cfg.github_login, p_github_id: cfg.github_id, p_uid: uid, p_fingerprint: fp });
    if (bind.error) return { error: bind.error };
  }
  return { admin: gh };
}
exports.main = async (event, context) => {
  try {
    const b = bodyOf(event);
    const op = b.op || "verify";
    if (op === "verify") {
      const a = await adminAuth(b, false);
      if (a.error) return response(a.error === "github_unavailable" ? 503 : 403, a);
      return response(200, { ok: true, admin_login: a.admin.login, admin_id: a.admin.id });
    }
    if (op === "rebind") {
      const gh = await githubUser(b.token);
      if (gh.error) return response(gh.error === "github_unavailable" ? 503 : 401, { error: gh.error });
      const cfg = await rpc("gh_admin_config", {});
      if (String(gh.id) !== String(cfg.github_id) || gh.login.toLowerCase() !== String(cfg.github_login).toLowerCase()) {
        return response(403, { error: "not_primary_admin" });
      }
      const r = await rpc("gh_admin_set_device", {
        p_login: cfg.github_login, p_github_id: cfg.github_id,
        p_uid: String(b.install_id || ""), p_fingerprint: String(b.fingerprint || "")
      });
      return response(r.error ? 400 : 200, r);
    }
    if (op === "bind_github") {
      const gh = await githubUser(b.token);
      if (gh.error) return response(gh.error === "github_unavailable" ? 503 : 401, { error: gh.error });
      const r = await rpc("gh_bind_github", {
        p_install: String(b.install_id || ""), p_github_id: gh.id, p_github_login: gh.login
      });
      return response(r.error ? 400 : 200, r);
    }
    if (op === "admin") {
      const a = await adminAuth(b, true);
      if (a.error) return response(a.error === "github_unavailable" ? 503 : 403, a);
      const action = String(b.action || "");
      let data;
      if (action === "stats") data = await rpc("gh_admin_stats", {});
      else if (action === "users") data = await rpc("gh_admin_users", {
        p_q: String(b.query || ""), p_limit: Number(b.limit || 50), p_offset: Number(b.offset || 0)
      });
      else if (action === "impact") data = await rpc("gh_admin_impact", { p_code: String(b.code || "") });
      else if (action === "ban") {
        data = await rpc("gh_admin_ban", { p_code: String(b.code || ""), p_banned: !!b.banned });
        if (data.ok) await rpc("gh_audit_log", { p_admin: a.admin.login, p_action: b.banned ? "ban" : "unban", p_code: String(b.code || ""), p_detail: { count: data.count || 0 } });
      } else if (action === "privilege") {
        data = await rpc("gh_admin_update", { p_code: String(b.code || ""), p_privilege: String(b.privilege || "normal") });
        if (data.ok) await rpc("gh_audit_log", { p_admin: a.admin.login, p_action: "privilege", p_code: String(b.code || ""), p_detail: { privilege: String(b.privilege || "normal") } });
      } else if (action === "replies") {
        data = await rpc("gh_admin_replies", {});
      } else if (action === "messages") {
        data = await rpc("gh_admin_messages", { p_code: String(b.code || "") });
      } else if (action === "send_message") {
        data = await rpc("gh_admin_send_message", { p_code: String(b.code || ""), p_body: String(b.message || "") });
        if (data.ok) await rpc("gh_audit_log", { p_admin: a.admin.login, p_action: "send_message", p_code: String(b.code || ""), p_detail: { id: data.id || 0 } });
      } else if (action === "code") {
        data = await rpc("gh_admin_update", { p_code: String(b.code || ""), p_new_code: String(b.new_code || "") });
        if (data.ok) await rpc("gh_audit_log", { p_admin: a.admin.login, p_action: "code", p_code: String(b.code || ""), p_detail: { new_code: String(b.new_code || "") } });
      } else return response(400, { error: "bad_action" });
      return response(data && data.error ? 400 : 200, data || {});
    }
    return response(404, { error: "not_found" });
  } catch (e) {
    return response(500, { error: e && e.message ? e.message : "server_error" });
  }
};

// CloudBase Web function entry (HTTP server on port 9000).
const http = require("http");
if (require.main === module) {
  const server = http.createServer((req, res) => {
    let chunk = "";
    req.on("data", d => { chunk += d; if (chunk.length > 200000) req.destroy(); });
    req.on("end", async () => {
      try {
        const event = { httpMethod: req.method, path: req.url, headers: req.headers, body: chunk, isBase64Encoded: false };
        const out = await exports.main(event, {});
        res.statusCode = out.statusCode || 200;
        const hs = out.headers || {};
        for (const k of Object.keys(hs)) res.setHeader(k, hs[k]);
        res.end(out.body || "");
      } catch (e) {
        res.statusCode = 500;
        res.setHeader("Content-Type", "application/json");
        res.end(JSON.stringify({ error: "server_error" }));
      }
    });
  });
  server.listen(Number(process.env.PORT || 9000), "0.0.0.0");
}
