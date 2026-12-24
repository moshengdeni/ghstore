package cc.ghstore;

import android.content.Context;
import android.content.pm.PackageInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** 隐藏后台客户端：用户编码、每日在线心跳、封禁状态和管理员接口。 */
public final class Backend {
    private Backend() {}
    // 国内站免费体验环境。Publishable Key 仅用于客户端心跳，不能用于管理员接口。
    static final String ENV_ID = "automatic-otter-d7f816r01c4085b6";
    static final String PUBLISHABLE_KEY = "eyJhbGciOiJSUzI1NiIsImtpZCI6ImQ3NDU3NjhkLTA0YzAtNGI4NS1hOTRjLTllMDhjMDFhYjUzZiJ9.eyJpc3MiOiJodHRwczovL2F1dG9tYXRpYy1vdHRlci1kN2Y4MTZyMDFjNDA4NWI2LmFwLXNoYW5naGFpLnRjYi1hcGkudGVuY2VudGNsb3VkYXBpLmNvbSIsInN1YiI6ImFub24iLCJhdWQiOiJhdXRvbWF0aWMtb3R0ZXItZDdmODE2cjAxYzQwODViNiIsImV4cCI6NDEwMTgwOTg1OCwiaWF0IjoxNzk4MTI2NjU4LCJub25jZSI6Ik5oM1VGVEJCUzV1ZUpEUEpVZmwyWHciLCJhdF9oYXNoIjoiTmgzVUZUQkJTNXVlSkRQSlVmbDJYdyIsIm5hbWUiOiJBbm9ueW1vdXMiLCJzY29wZSI6ImFub255bW91cyIsInByb2plY3RfaWQiOiJhdXRvbWF0aWMtb3R0ZXItZDdmODE2cjAxYzQwODViNiIsIm1ldGEiOnsicGxhdGZvcm0iOiJQdWJsaXNoYWJsZUtleSJ9LCJyb2xlIjoiYW5vbiIsImlzX2Fub255bW91cyI6dHJ1ZSwiYXBwX21ldGFkYXRhIjp7InByb3ZpZGVyIjoiYW5vbnltb3VzIiwicHJvdmlkZXJzIjpbImFub255bW91cyJdfSwidXNlcl9tZXRhZGF0YSI6eyJuYW1lIjoiQW5vbnltb3VzIn0sInVzZXJfdHlwZSI6IiIsImNsaWVudF90eXBlIjoiY2xpZW50X3VzZXIiLCJpc19zeXN0ZW1fYWRtaW4iOmZhbHNlfQ.niQ_HQzNrBvoW3OexWJTd3uve3tkmXJSWOviMSZbBmriVlwDzFfmDmXSv0pM-DZ9IboS_w6Wynhzx3eYrwFYyO_NtUEK_mMjIdRvhhJeAS2N0sEchBl5cSWO56parjGGwds_6X1iXySzQCIzkDJa-I-Kn_NatPcWzUCG32j5nkqZWTOKECcvilABkNxNjSH8sVRL7U1nyJAp45ue-nUVNoOkWKpGs4i_HwnaEVuLUfcp6YwRZ6ANZybjiQxq73J6hDYc6sZ6NjL32Y7vJdq1Ya2I9Vxge0jlzAj2qWRNFSz7rZPmxS3W_m38XiACHqB4G4KlRAuLo_mcVByEJNTPFAkmNYCuhHjijX6YffXqfL9Ady8yk1UyRPg7pfdQ03mQ3MCABNCoZHYC5cR6Ou7ZMK2KlriyvFY5AUnyrDmEhnqZCfm9wUyDjNSnAeotch0b2_AWq61uTVdnlqG5tOMBTbTG3eTtcoxDZWLfvsgGQV9BvTGjPVqDze-G-WBkKt6Jcrb--Jt1BEmfimsz_SorMRobbrx-BmhiA-2bnfqvgvQqBQ5MkqSMTvCp6AVqzKrvkjz0MkIz9jadHd8mc1wkSnp-0oS9CkwEQ_BUJOrr-bAny1PcF5ajEFKHbvu6JwcNTvMTqwbCK0qoAeR1Iwp0zTCUga-k9oEWlxsAr2OhEJk";
    static final String DEFAULT_BASE = "https://" + ENV_ID + ".api.tcloudbasegateway.com";

    public static String base(Context c) {
        String b = Prefs.backendUrl(c);
        // 旧版本可能保存过 Worker 地址；当前只接受 CloudBase 网关地址，其他一律使用默认环境。
        if (b != null && b.contains("tcloudbasegateway.com")) return trimSlash(b.trim());
        return DEFAULT_BASE;
    }

    static String trimSlash(String s) {
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }

    static String appVersion(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionName == null ? "" : pi.versionName;
        } catch (Exception ignore) { return ""; }
    }

    static JSONObject rpc(Context c, String fn, JSONObject body, String token, int timeoutMs) throws Exception {
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(base(c) + "/v1/rdb/rest/rpc/" + fn).openConnection();
            h.setConnectTimeout(timeoutMs);
            h.setReadTimeout(timeoutMs);
            h.setRequestMethod("POST");
            h.setRequestProperty("User-Agent", Net.ua);
            h.setRequestProperty("Accept", "application/json");
            h.setRequestProperty("Content-Type", "application/json");
            h.setRequestProperty("Authorization", "Bearer " + token);
            h.setDoOutput(true);
            byte[] out = (body == null ? new JSONObject() : body).toString().getBytes("UTF-8");
            OutputStream os = h.getOutputStream();
            os.write(out); os.close();
            int code = h.getResponseCode();
            InputStream in = code >= 400 ? h.getErrorStream() : h.getInputStream();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            if (in != null) {
                byte[] buf = new byte[2048]; int n;
                while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
                in.close();
            }
            String raw = bos.toString("UTF-8");
            if (code >= 400) throw new Exception("CloudBase HTTP " + code + " " + raw);
            if (raw == null || raw.trim().isEmpty()) return new JSONObject();
            return new JSONObject(raw);
        } finally {
            if (h != null) h.disconnect();
        }
    }

    /** 执行一次 CloudBase 心跳并返回原始结果。 */
    public static JSONObject heartbeat(Context c, int timeoutMs) throws Exception {
        JSONObject b = new JSONObject();
        b.put("p_install", Prefs.installId(c));
        b.put("p_version", appVersion(c));
        JSONObject o = rpc(c, "gh_heartbeat", b, PUBLISHABLE_KEY, timeoutMs);
        if (o.has("error")) throw new Exception(o.optString("error"));
        Prefs.setUserCode(c, o.optString("code", ""));
        Prefs.setUserBanned(c, o.optBoolean("banned", false));
        Prefs.setUserPrivilege(c, o.optString("privilege", "normal"));
        Prefs.setUserDaysOnline(c, o.optInt("days_online", 0));
        return o;
    }

    /** 同步心跳，返回是否处于封禁状态；网络失败时沿用本地缓存。 */
    public static boolean heartbeatSync(Context c, int timeoutMs) {
        try {
            return heartbeat(c, timeoutMs).optBoolean("banned", false);
        } catch (Exception ignore) {
            return Prefs.userBanned(c);
        }
    }

    public static void heartbeatAsync(final Context c, final Runnable done) {
        new Thread(new Runnable() {
            public void run() {
                final boolean banned = heartbeatSync(c, 2500);
                if (done != null) {
                    new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
                        public void run() { done.run(); }
                    });
                }
            }
        }).start();
    }

    public static boolean isBanned(Context c) { return Prefs.userBanned(c); }
    public static boolean isVip(Context c) { return "vip".equals(Prefs.userPrivilege(c)); }
    public static boolean isAdmin(Context c) { return "admin".equals(Prefs.userPrivilege(c)); }

    static String admin(Context c) {
        String k = Prefs.adminToken(c);
        if (k == null) return "";
        // 容错：从文件/控制台复制时可能带入标题行、换行或空格，API Key 为 JWT。
        int jwt = k.indexOf("eyJ");
        if (jwt > 0) k = k.substring(jwt);
        return k.replaceAll("\\s+", "").trim();
    }

    public static JSONObject adminStats(Context c, int timeoutMs) throws Exception {
        JSONObject o = rpc(c, "gh_admin_stats", new JSONObject(), admin(c), timeoutMs);
        if (o.has("error")) throw new Exception(o.optString("error"));
        return o;
    }

    public static JSONArray adminUsers(Context c, String query, int timeoutMs) throws Exception {
        JSONObject b = new JSONObject();
        b.put("p_q", query == null ? "" : query.trim());
        JSONObject o = rpc(c, "gh_admin_users", b, admin(c), timeoutMs);
        if (o.has("error")) throw new Exception(o.optString("error"));
        return o.optJSONArray("users") == null ? new JSONArray() : o.optJSONArray("users");
    }

    public static void adminUpdate(Context c, String code, boolean hasBanned, boolean banned,
                                   boolean hasPrivilege, String privilege, String newCode,
                                   int timeoutMs) throws Exception {
        JSONObject b = new JSONObject();
        b.put("p_code", code);
        if (hasBanned) b.put("p_banned", banned);
        if (hasPrivilege) b.put("p_privilege", privilege);
        if (newCode != null && !newCode.trim().isEmpty()) b.put("p_new_code", newCode.trim());
        JSONObject o = rpc(c, "gh_admin_update", b, admin(c), timeoutMs);
        if (o.has("error")) throw new Exception(o.optString("error"));
    }
}
