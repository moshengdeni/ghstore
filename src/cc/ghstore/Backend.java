package cc.ghstore;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/** 隐藏后台客户端：CloudBase 心跳、GitHub 服务端校验、设备指纹和管理员后台代理。 */
public final class Backend {
    private Backend() {}
    public static final String ENV_ID = "automatic-otter-d7f816r01c4085b6";
    static final String PUBLISHABLE_KEY = "eyJhbGciOiJSUzI1NiIsImtpZCI6ImQ3NDU3NjhkLTA0YzAtNGI4NS1hOTRjLTllMDhjMDFhYjUzZiJ9.eyJpc3MiOiJodHRwczovL2F1dG9tYXRpYy1vdHRlci1kN2Y4MTZyMDFjNDA4NWI2LmFwLXNoYW5naGFpLnRjYi1hcGkudGVuY2VudGNsb3VkYXBpLmNvbSIsInN1YiI6ImFub24iLCJhdWQiOiJhdXRvbWF0aWMtb3R0ZXItZDdmODE2cjAxYzQwODViNiIsImV4cCI6NDEwMTgwOTg1OCwiaWF0IjoxNzk4MTI2NjU4LCJub25jZSI6Ik5oM1VGVEJCUzV1ZUpEUEpVZmwyWHciLCJhdF9oYXNoIjoiTmgzVUZUQkJTNXVlSkRQSlVmbDJYdyIsIm5hbWUiOiJBbm9ueW1vdXMiLCJzY29wZSI6ImFub255bW91cyIsInByb2plY3RfaWQiOiJhdXRvbWF0aWMtb3R0ZXItZDdmODE2cjAxYzQwODViNiIsIm1ldGEiOnsicGxhdGZvcm0iOiJQdWJsaXNoYWJsZUtleSJ9LCJyb2xlIjoiYW5vbiIsImlzX2Fub255bW91cyI6dHJ1ZSwiYXBwX21ldGFkYXRhIjp7InByb3ZpZGVyIjoiYW5vbnltb3VzIiwicHJvdmlkZXJzIjpbImFub255bW91cyJdfSwidXNlcl9tZXRhZGF0YSI6eyJuYW1lIjoiQW5vbnltb3VzIn0sInVzZXJfdHlwZSI6IiIsImNsaWVudF90eXBlIjoiY2xpZW50X3VzZXIiLCJpc19zeXN0ZW1fYWRtaW4iOmZhbHNlfQ.niQ_HQzNrBvoW3OexWJTd3uve3tkmXJSWOviMSZbBmriVlwDzFfmDmXSv0pM-DZ9IboS_w6Wynhzx3eYrwFYyO_NtUEK_mMjIdRvhhJeAS2N0sEchBl5cSWO56parjGGwds_6X1iXySzQCIzkDJa-I-Kn_NatPcWzUCG32j5nkqZWTOKECcvilABkNxNjSH8sVRL7U1nyJAp45ue-nUVNoOkWKpGs4i_HwnaEVuLUfcp6YwRZ6ANZybjiQxq73J6hDYc6sZ6NjL32Y7vJdq1Ya2I9Vxge0jlzAj2qWRNFSz7rZPmxS3W_m38XiACHqB4G4KlRAuLo_mcVByEJNTPFAkmNYCuhHjijX6YffXqfL9Ady8yk1UyRPg7pfdQ03mQ3MCABNCoZHYC5cR6Ou7ZMK2KlriyvFY5AUnyrDmEhnqZCfm9wUyDjNSnAeotch0b2_AWq61uTVdnlqG5tOMBTbTG3eTtcoxDZWLfvsgGQV9BvTGjPVqDze-G-WBkKt6Jcrb--Jt1BEmfimsz_SorMRobbrx-BmhiA-2bnfqvgvQqBQ5MkqSMTvCp6AVqzKrvkjz0MkIz9jadHd8mc1wkSnp-0oS9CkwEQ_BUJOrr-bAny1PcF5ajEFKHbvu6JwcNTvMTqwbCK0qoAeR1Iwp0zTCUga-k9oEWlxsAr2OhEJk";
    static final String DEFAULT_BASE = "https://" + ENV_ID + ".api.tcloudbasegateway.com";
    public static final String ADMIN_API = "https://automatic-otter-d7f816r01c4085b6.service.tcloudbase.com/api";

    public static class Error extends Exception {
        public final String code;
        public final int status;
        Error(String code, int status) { super(code); this.code = code; this.status = status; }
    }

    public static String base(Context c) {
        String b = Prefs.backendUrl(c);
        if (b != null && b.contains("tcloudbasegateway.com")) return trimSlash(b.trim());
        return DEFAULT_BASE;
    }

    static String trimSlash(String s) { while (s.endsWith("/")) s = s.substring(0, s.length() - 1); return s; }

    static String appVersion(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionName == null ? "" : pi.versionName;
        } catch (Exception ignore) { return ""; }
    }

    /** 仅上报不可逆哈希：ANDROID_ID + 品牌/型号/设备名。 */
    public static String fingerprint(Context c) {
        try {
            String raw = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ANDROID_ID)
                    + "|" + Build.BRAND + "|" + Build.MODEL + "|" + Build.DEVICE + "|" + c.getPackageName();
            byte[] d = MessageDigest.getInstance("SHA-256").digest(raw.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (Exception e) { return ""; }
    }

    static JSONObject postJson(Context c, String url, JSONObject body, String bearer, int timeoutMs) throws Exception {
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(url).openConnection();
            h.setConnectTimeout(timeoutMs);
            h.setReadTimeout(timeoutMs);
            h.setRequestMethod("POST");
            h.setRequestProperty("User-Agent", Net.ua);
            h.setRequestProperty("Accept", "application/json");
            h.setRequestProperty("Content-Type", "application/json");
            if (bearer != null) h.setRequestProperty("Authorization", "Bearer " + bearer);
            h.setDoOutput(true);
            byte[] out = (body == null ? new JSONObject() : body).toString().getBytes("UTF-8");
            OutputStream os = h.getOutputStream(); os.write(out); os.close();
            int code = h.getResponseCode();
            InputStream in = code >= 400 ? h.getErrorStream() : h.getInputStream();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            if (in != null) {
                byte[] buf = new byte[2048]; int n;
                while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
                in.close();
            }
            String raw = bos.toString("UTF-8");
            if (raw == null || raw.trim().isEmpty()) return new JSONObject();
            return new JSONObject(raw);
        } finally { if (h != null) h.disconnect(); }
    }

    static JSONObject rpc(Context c, String fn, JSONObject body, String token, int timeoutMs) throws Exception {
        return postJson(c, base(c) + "/v1/rdb/rest/rpc/" + fn, body, token, timeoutMs);
    }

    static JSONObject function(JSONObject body, int timeoutMs) throws Exception {
        JSONObject o = postJson(null, ADMIN_API, body, null, timeoutMs);
        if (o.has("error")) throw new Error(o.optString("error"), 0);
        return o;
    }

    static JSONObject functionRaw(JSONObject body, int timeoutMs) throws Error {
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(ADMIN_API).openConnection();
            h.setConnectTimeout(timeoutMs); h.setReadTimeout(timeoutMs);
            h.setRequestMethod("POST"); h.setRequestProperty("Content-Type", "application/json");
            h.setRequestProperty("User-Agent", Net.ua); h.setDoOutput(true);
            OutputStream os = h.getOutputStream(); os.write(body.toString().getBytes("UTF-8")); os.close();
            int code = h.getResponseCode();
            InputStream in = code >= 400 ? h.getErrorStream() : h.getInputStream();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            if (in != null) { byte[] buf = new byte[2048]; int n; while ((n = in.read(buf)) > 0) bos.write(buf, 0, n); in.close(); }
            JSONObject o = new JSONObject(bos.toString("UTF-8"));
            if (code >= 400) throw new Error(o.optString("error", "http_" + code), code);
            return o;
        } catch (Error e) { throw e; }
        catch (Exception e) { throw new Error("network_error", 0); }
        finally { if (h != null) h.disconnect(); }
    }

    /** 心跳：保留公开心跳，附带硬件指纹；封禁判定由服务端完成。 */
    public static JSONObject heartbeat(Context c, int timeoutMs) throws Exception {
        JSONObject b = new JSONObject();
        b.put("p_install", Prefs.installId(c));
        b.put("p_version", appVersion(c));
        b.put("p_fingerprint", fingerprint(c));
        JSONObject o = rpc(c, "gh_heartbeat", b, PUBLISHABLE_KEY, timeoutMs);
        if (o.has("error")) throw new Exception(o.optString("error"));
        Prefs.setUserCode(c, o.optString("code", ""));
        Prefs.setUserBanned(c, o.optBoolean("banned", false));
        Prefs.setUserPrivilege(c, o.optString("privilege", "normal"));
        Prefs.setBackendGithub(c, o.optString("github_login", ""));
        Prefs.setUserDaysOnline(c, o.optInt("days_online", 0));
        return o;
    }

    public static boolean heartbeatSync(Context c, int timeoutMs) {
        try { return heartbeat(c, timeoutMs).optBoolean("banned", false); }
        catch (Exception ignore) { return Prefs.userBanned(c); }
    }

    public static void heartbeatAsync(final Context c, final Runnable done) {
        new Thread(new Runnable() {
            public void run() {
                heartbeatSync(c, 2500);
                if (done != null) new android.os.Handler(android.os.Looper.getMainLooper()).post(done);
            }
        }).start();
    }

    public static boolean isBanned(Context c) { return Prefs.userBanned(c); }
    public static boolean isVip(Context c) { return "vip".equals(Prefs.userPrivilege(c)); }
    public static boolean isAdmin(Context c) { return "admin".equals(Prefs.userPrivilege(c)); }

    public static boolean canEnterAdmin(Context c) {
        // 入口只要求已登录 GitHub；管理员账号、设备和指纹由服务端每个请求重新校验。
        // 不依赖升级前缓存下来的 privilege / backend_github，避免更新后旧缓存导致误拦截。
        String gh = Prefs.ghUser(c);
        return gh != null && !gh.isEmpty() && Prefs.token(c).length() > 10;
    }

    static String admin(Context c) {
        String k = Prefs.adminToken(c);
        if (k == null) return "";
        int jwt = k.indexOf("eyJ");
        if (jwt > 0) k = k.substring(jwt);
        return k.replaceAll("\\s+", "").trim();
    }

    static JSONObject adminBody(Context c) throws Exception {
        JSONObject b = new JSONObject();
        b.put("token", Prefs.token(c));
        b.put("install_id", Prefs.installId(c));
        b.put("fingerprint", fingerprint(c));
        b.put("api_key", admin(c));
        b.put("admin_login", Prefs.ghUser(c));
        return b;
    }

    public static JSONObject adminVerify(Context c, int timeoutMs) throws Exception {
        JSONObject b = adminBody(c); b.put("op", "verify");
        return functionRaw(b, timeoutMs);
    }

    public static JSONObject adminRebind(Context c, int timeoutMs) throws Exception {
        JSONObject b = new JSONObject();
        b.put("op", "rebind"); b.put("token", Prefs.token(c));
        b.put("install_id", Prefs.installId(c)); b.put("fingerprint", fingerprint(c));
        return functionRaw(b, timeoutMs);
    }

    /** 登录 GitHub 后由服务端验证并绑定普通用户的 GitHub 账号。 */
    public static JSONObject bindGithub(Context c, String token, int timeoutMs) throws Exception {
        heartbeatSync(c, timeoutMs);
        JSONObject b = new JSONObject();
        b.put("op", "bind_github"); b.put("token", token);
        b.put("install_id", Prefs.installId(c));
        JSONObject o = functionRaw(b, timeoutMs);
        String gl = o.optString("github_login", "");
        if (!gl.isEmpty()) Prefs.setBackendGithub(c, gl);
        return o;
    }

    public static void bindGithubAsync(final Context c, final String token) {
        new Thread(new Runnable() {
            public void run() {
                try { bindGithub(c, token, 3000); } catch (Exception ignore) {}
            }
        }).start();
    }

    public static JSONObject adminStats(Context c, int timeoutMs) throws Exception {
        JSONObject b = adminBody(c); b.put("op", "admin"); b.put("action", "stats");
        try { return functionRaw(b, timeoutMs); }
        catch (Error e) {
            if ("github_unavailable".equals(e.code) || "network_error".equals(e.code)) {
                if (admin(c).isEmpty()) throw e;
                return rpc(c, "gh_admin_stats", new JSONObject(), admin(c), timeoutMs);
            }
            throw e;
        }
    }

    public static JSONObject adminUsersPage(Context c, String query, int offset, int limit, int timeoutMs) throws Exception {
        JSONObject b = adminBody(c); b.put("op", "admin"); b.put("action", "users");
        b.put("query", query == null ? "" : query); b.put("offset", offset); b.put("limit", limit);
        try { return functionRaw(b, timeoutMs); }
        catch (Error e) {
            if (("github_unavailable".equals(e.code) || "network_error".equals(e.code)) && !admin(c).isEmpty()) {
                JSONObject a = new JSONObject();
                a.put("p_q", query == null ? "" : query); a.put("p_limit", limit); a.put("p_offset", offset);
                return rpc(c, "gh_admin_users", a, admin(c), timeoutMs);
            }
            throw e;
        }
    }

    public static JSONArray adminUsers(Context c, String query, int timeoutMs) throws Exception {
        JSONObject o = adminUsersPage(c, query, 0, 50, timeoutMs);
        return o.optJSONArray("users") == null ? new JSONArray() : o.optJSONArray("users");
    }

    public static JSONObject adminImpact(Context c, String code, int timeoutMs) throws Exception {
        JSONObject b = adminBody(c); b.put("op", "admin"); b.put("action", "impact"); b.put("code", code);
        try { return functionRaw(b, timeoutMs); }
        catch (Error e) { throw e; }
    }

    public static JSONObject adminBan(Context c, String code, boolean banned, int timeoutMs) throws Exception {
        JSONObject b = adminBody(c); b.put("op", "admin"); b.put("action", "ban");
        b.put("code", code); b.put("banned", banned);
        try { return functionRaw(b, timeoutMs); }
        catch (Error e) { throw e; }
    }

    public static JSONObject adminUpdate(Context c, String code, boolean hasBanned, boolean banned,
                                         boolean hasPrivilege, String privilege, String newCode,
                                         int timeoutMs) throws Exception {
        if (hasBanned) return adminBan(c, code, banned, timeoutMs);
        JSONObject b = adminBody(c); b.put("op", "admin");
        if (hasPrivilege) { b.put("action", "privilege"); b.put("code", code); b.put("privilege", privilege); }
        else if (newCode != null && !newCode.trim().isEmpty()) { b.put("action", "code"); b.put("code", code); b.put("new_code", newCode.trim()); }
        else return new JSONObject();
        try { return functionRaw(b, timeoutMs); }
        catch (Error e) { throw e; }
    }

    public static JSONArray fetchMessages(Context c, int timeoutMs) throws Exception {
        JSONObject b = new JSONObject(); b.put("p_install", Prefs.installId(c));
        JSONObject o = rpc(c, "gh_messages_fetch", b, PUBLISHABLE_KEY, timeoutMs);
        if (o.has("error")) throw new Exception(o.optString("error"));
        JSONArray a = o.optJSONArray("messages");
        return a == null ? new JSONArray() : a;
    }

    public static JSONObject replyMessage(Context c, long id, String text, int timeoutMs) throws Exception {
        JSONObject b = new JSONObject();
        b.put("p_install", Prefs.installId(c)); b.put("p_id", id); b.put("p_body", text == null ? "" : text.trim());
        JSONObject o = rpc(c, "gh_message_reply", b, PUBLISHABLE_KEY, timeoutMs);
        if (o.has("error")) throw new Exception(o.optString("error"));
        return o;
    }

    public static JSONObject adminSendMessage(Context c, String code, String message, int timeoutMs) throws Exception {
        JSONObject b = adminBody(c); b.put("op", "admin"); b.put("action", "send_message");
        b.put("code", code == null ? "" : code.trim()); b.put("message", message == null ? "" : message.trim());
        return functionRaw(b, timeoutMs);
    }

    public static JSONArray adminMessages(Context c, String code, int timeoutMs) throws Exception {
        JSONObject b = adminBody(c); b.put("op", "admin"); b.put("action", "messages");
        b.put("code", code == null ? "" : code.trim());
        JSONObject o = functionRaw(b, timeoutMs);
        JSONArray a = o.optJSONArray("messages");
        return a == null ? new JSONArray() : a;
    }

    public static JSONArray adminReplies(Context c, int timeoutMs) throws Exception {
        JSONObject b = adminBody(c); b.put("op", "admin"); b.put("action", "replies");
        JSONObject o = functionRaw(b, timeoutMs);
        JSONArray a = o.optJSONArray("replies");
        return a == null ? new JSONArray() : a;
    }
}
