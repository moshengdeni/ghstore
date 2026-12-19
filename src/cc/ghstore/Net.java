package cc.ghstore;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** 极简 HTTP + GitHub API 通道回退。 */
public class Net {

    public static final String[] API_BASES = {
            "https://api.github.com",
            "https://gh-proxy.com/https://api.github.com",
            "https://ghproxy.net/https://api.github.com"
    };

    /** 下载加速通道。 */
    public static final String[] DL_NAMES = {"直连", "ghfast", "gh-proxy", "ghproxy.net", "v6-gh-proxy"};
    public static final String[] DL_PREFIX = {
            "",
            "https://ghfast.top/",
            "https://gh-proxy.com/",
            "https://ghproxy.net/",
            "https://v6.gh-proxy.com/"
    };

    public static String ua = "GHStore/2.0 (Android)";
    public static String token = "";

    private static volatile int apiIdx = 0;

    public static void setApiIdx(int i) {
        if (i >= 0 && i < API_BASES.length) apiIdx = i;
    }

    public static int getApiIdx() {
        return apiIdx;
    }

    public static String accel(String url, int channel) {
        if (url == null) return null;
        if (channel <= 0 || channel >= DL_PREFIX.length) return url;
        return DL_PREFIX[channel] + url;
    }

    public static String api(String path) throws IOException {
        IOException first = null;
        int start = apiIdx;
        for (int n = 0; n < API_BASES.length; n++) {
            int idx = (start + n) % API_BASES.length;
            try {
                String body = raw(API_BASES[idx] + path);
                apiIdx = idx;
                return body;
            } catch (IOException e) {
                if (isMeaningful(e) || first == null) first = e;
            }
        }
        throw first != null ? first : new IOException("网络不可用");
    }

    static boolean isMeaningful(IOException e) {
        String m = e.getMessage();
        if (m == null) return false;
        return m.contains("配额") || m.contains("没有") || m.contains("不存在");
    }

    public static String raw(String url) throws IOException {
        return request(url, "GET", null, token);
    }

    public static String post(String url, String body, String tok) throws IOException {
        return request(url, "POST", body, tok);
    }

    public static String get(String url, String tok) throws IOException {
        return request(url, "GET", null, tok);
    }

    public static String send(String url, String method, String body, String tok) throws IOException {
        return request(url, method, body, tok);
    }

    static String request(String url, String method, String body, String auth) throws IOException {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(7000);
            c.setReadTimeout(14000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", ua);
            c.setRequestProperty("Accept", "application/vnd.github+json");
            if (!method.equals("GET")) {
                c.setRequestMethod(method);
                if (body != null) {
                    c.setDoOutput(true);
                    if (!method.equals("DELETE")) {
                        c.setRequestProperty("Content-Type", "application/json");
                    }
                }
            }
            if (auth != null && auth.trim().length() > 10) {
                c.setRequestProperty("Authorization", "Bearer " + auth.trim());
            }
            if (body != null) {
                OutputStream os = c.getOutputStream();
                os.write(body.getBytes("UTF-8"));
                os.flush();
                os.close();
            }
            int code = c.getResponseCode();
            if (code == 404) throw new IOException("仓库或版本不存在");
            if (code == 451) throw new IOException("该项目已被 GitHub 屏蔽或已删除");
            if (code == 401) throw new IOException("Token 无效，请重新填写");
            if (code == 403 || code == 429) {
                String msg = readAll(c.getErrorStream());
                if (msg.contains("rate limit") || msg.contains("Rate Limit")) {
                    throw new IOException("配额用尽（匿名 60 次/小时），「我的」页填 Token 可解决");
                }
                String m = "";
                try {
                    m = new org.json.JSONObject(msg).optString("message", "");
                } catch (Exception ignore) {
                }
                throw new IOException(m.isEmpty()
                        ? ("拒绝访问（" + code + "）" + (msg.length() > 0 ? " " + cut(msg, 120) : "")) : m);
            }
            if (code >= 400) {
                String msg = readAll(c.getErrorStream());
                String m = "";
                try {
                    m = new org.json.JSONObject(msg).optString("message", "");
                } catch (Exception ignore) {
                }
                throw new IOException(m.isEmpty() ? ("HTTP " + code) : m);
            }
            if (code == 204) return "";
            return readAll(c.getInputStream());
        } finally {
            if (c != null) c.disconnect();
        }
    }

    static String cut(String s, int n) {
        s = s.replace('\n', ' ').trim();
        return s.length() > n ? s.substring(0, n) : s;
    }

    public static long probeMs(String url) throws Exception {
        long t0 = System.currentTimeMillis();
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(1200);
            c.setReadTimeout(1600);
            c.setRequestMethod("GET");
            c.setRequestProperty("Range", "bytes=0-1023");
            c.setRequestProperty("User-Agent", ua);
            int code = c.getResponseCode();
            if (code >= 400) return -1;
            c.getInputStream().read(new byte[64]);
            return System.currentTimeMillis() - t0;
        } catch (Exception e) {
            return -1;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** 并发探测所有通道，返回最快且可用的通道下标（均失败给 0）。 */
    public static int fastestChannel(final String originalUrl) {
        final int n = DL_NAMES.length;
        final long[] ms = new long[n];
        Thread[] ts = new Thread[n];
        for (int i = 0; i < n; i++) {
            final int idx = i;
            ms[i] = -1;
            ts[i] = new Thread(new Runnable() {
                public void run() {
                    try {
                        ms[idx] = probeMs(accel(originalUrl, idx));
                    } catch (Exception e) {
                        ms[idx] = -1;
                    }
                }
            });
            ts[i].start();
        }
        for (Thread t : ts) {
            try {
                t.join(2000);
            } catch (InterruptedException ignore) {
            }
        }
        int best = -1;
        for (int i = 0; i < n; i++) {
            if (ms[i] >= 0 && (best < 0 || ms[i] < ms[best])) best = i;
        }
        return best < 0 ? 0 : best;
    }

    static String readAll(InputStream in) throws IOException {
        if (in == null) return "";
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int r;
        while ((r = in.read(buf)) > 0) bos.write(buf, 0, r);
        in.close();
        return bos.toString("UTF-8");
    }
}
