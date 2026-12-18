package cc.ghstore;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/** APK 校验：解析已安装应用 / Release APK 的包名、签名证书 SHA-256、versionCode，并做缓存。 */
public class ApkVerifier {

    public static class Info {
        public String pkg = "", versionName = "", sig = "";
        public long versionCode = 0;
    }

    static final String PREFS = "ghstore";

    public static Info installed(Context c, String pkg) throws Exception {
        PackageManager pm = c.getPackageManager();
        PackageInfo pi = pm.getPackageInfo(pkg, 0);
        return fromPackageInfo(pi);
    }

    static Info fromPackageInfo(PackageInfo pi) {
        Info in = new Info();
        if (pi == null) return in;
        in.pkg = pi.packageName == null ? "" : pi.packageName;
        in.versionName = pi.versionName == null ? "" : pi.versionName;
        if (Build.VERSION.SDK_INT >= 28) in.versionCode = pi.getLongVersionCode();
        else in.versionCode = pi.versionCode;
        in.sig = sigOf(pi);
        return in;
    }

    static String sigOf(PackageInfo pi) {
        try {
            Signature[] sigs = null;
            if (Build.VERSION.SDK_INT >= 28) {
                SigningInfo si = pi.signingInfo;
                if (si != null) {
                    sigs = si.hasMultipleSigners() ? si.getApkContentsSigners() : si.getSigningCertificateHistory();
                }
            }
            if ((sigs == null || sigs.length == 0) && pi.signatures != null) sigs = pi.signatures;
            if (sigs == null || sigs.length == 0) return "";
            return sha256(sigs[0].toByteArray());
        } catch (Exception e) {
            return "";
        }
    }

    public static String sha256File(File f) {
        if (f == null || !f.exists()) return "";
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            InputStream in = new java.io.FileInputStream(f);
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            in.close();
            byte[] d = md.digest();
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    static String sha256(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(data);
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    /** 解析 APK 文件的包名 / 版本 / 签名。 */
    public static Info archive(Context c, File f) {
        try {
            PackageManager pm = c.getPackageManager();
            int flags = 0;
            if (Build.VERSION.SDK_INT >= 28) flags = PackageManager.GET_SIGNING_CERTIFICATES;
            else flags = PackageManager.GET_SIGNATURES;
            PackageInfo pi = pm.getPackageArchiveInfo(f.getAbsolutePath(), flags);
            if (pi == null) return null;
            return fromPackageInfo(pi);
        } catch (Exception e) {
            return null;
        }
    }

    /** 下载 Release APK 到缓存目录，失败时尝试镜像线路。 */
    public static File download(Context c, String url) {
        if (url == null || url.isEmpty()) return null;
        // 下载线路顺序：gh-proxy 优先，其次 ghfast、直连，再其他回退
        int[] order = {2, 1, 0, 3, 4};
        String[] cand = new String[order.length];
        for (int i = 0; i < order.length; i++) {
            int idx = order[i];
            if (idx >= Net.DL_PREFIX.length) { cand[i] = ""; continue; }
            cand[i] = idx == 0 ? url : Net.accel(url, idx);
        }
        for (int i = 0; i < cand.length; i++) {
            if (cand[i] == null || cand[i].isEmpty()) continue;
            File out = null;
            HttpURLConnection conn = null;
            try {
                File dir = c.getCacheDir();
                out = new File(dir, "verify-" + System.currentTimeMillis() + "-" + i + ".apk");
                conn = (HttpURLConnection) new URL(cand[i]).openConnection();
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(20000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", Net.ua);
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    if (out.exists()) out.delete();
                    continue;
                }
                InputStream in = conn.getInputStream();
                FileOutputStream fos = new FileOutputStream(out);
                byte[] buf = new byte[16384];
                int n;
                long total = 0;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > 120L * 1024 * 1024) break; // 上限 120MB
                    fos.write(buf, 0, n);
                }
                fos.close();
                in.close();
                if (total > 0 && out.length() > 0) return out;
            } catch (Exception ignore) {
            } finally {
                if (conn != null) conn.disconnect();
            }
            if (out != null && out.exists()) out.delete();
        }
        return null;
    }

    public static Info cached(Context c, String repo, String tag) {
        return cached(c, repo, tag, "");
    }

    public static Info cached(Context c, String repo, String tag, String digest) {
        try {
            SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String raw = sp.getString("apkmeta_" + repo, null);
            if (raw == null) return null;
            JSONObject o = new JSONObject(raw);
            if (!tag.equals(o.optString("tag", ""))) return null;
            if (digest != null && !digest.isEmpty()
                    && !digest.equals(o.optString("digest", ""))) return null;
            Info in = new Info();
            in.pkg = o.optString("pkg", "");
            in.versionName = o.optString("ver", "");
            in.versionCode = o.optLong("vc", 0);
            in.sig = o.optString("sig", "");
            return in;
        } catch (Exception e) {
            return null;
        }
    }

    public static void cache(Context c, String repo, String tag, Info in) {
        cache(c, repo, tag, "", in);
    }

    public static void cache(Context c, String repo, String tag, String digest, Info in) {
        if (in == null) return;
        try {
            JSONObject o = new JSONObject();
            o.put("tag", tag);
            o.put("digest", digest == null ? "" : digest);
            o.put("pkg", in.pkg);
            o.put("ver", in.versionName);
            o.put("vc", in.versionCode);
            o.put("sig", in.sig);
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString("apkmeta_" + repo, o.toString()).apply();
        } catch (Exception ignore) {
        }
    }
}
