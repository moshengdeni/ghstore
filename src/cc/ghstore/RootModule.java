package cc.ghstore;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONException;

/** Root 模块数据模型：统一 ShizuSU 与 RootAtlas(MMRL) 两种索引。 */
public class RootModule {
    public String id = "", name = "", author = "", summary = "", version = "", versionCode = "";
    public String downloadUrl = "", sourceUrl = "", readmeUrl = "", detailUrl = "";
    public String source = "ShizuSU", license = "", iconUrl = "";
    public boolean metamodule = false, zygisk = false, verified = false;
    /** 来自 GitHub 项目搜索识别的 Root 模块 */
    public boolean githubModule = false;
    public long stars = -1;
    public long timestamp = 0;

    public static List<RootModule> parseShizu(String json) throws Exception {
        JSONArray arr = new JSONArray(json);
        List<RootModule> out = new ArrayList<RootModule>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            RootModule m = new RootModule();
            m.source = "Magisk";
            m.id = o.optString("moduleId", "");
            m.name = o.optString("moduleName", m.id);
            m.summary = o.optString("summary", "");
            m.author = authors(o.optJSONArray("authors"));
            m.iconUrl = firstAuthorAvatar(o.optJSONArray("authors"));
            m.stars = o.optLong("stargazerCount", -1);
            m.metamodule = o.optBoolean("metamodule", false);
            m.zygisk = o.optBoolean("zygisk", false);
            JSONObject rel = o.optJSONObject("latestRelease");
            if (rel != null) {
                m.version = rel.optString("name", "");
                m.versionCode = String.valueOf(rel.optLong("versionCode", 0));
                m.downloadUrl = rel.optString("downloadUrl", "");
                m.timestamp = parseTime(rel.optString("time", ""));
            }
            m.detailUrl = "https://qianyumeng0228.github.io/ShizuSU-Modules/module/"
                    + Uri.encode(m.id) + ".json";
            m.verified = o.optString("origin", "github").equals("github");
            if (!m.id.isEmpty()) out.add(m);
        }
        return out;
    }

    public static List<RootModule> parseLsposed(String json) throws Exception {
        final String base = "https://raw.githubusercontent.com/cesaryuan/LSPosed-Modules-F-Droid/main/fdroid/repo/";
        JSONObject root = new JSONObject(json);
        JSONArray apps = root.optJSONArray("apps");
        JSONObject pkgs = root.optJSONObject("packages");
        List<RootModule> out = new ArrayList<RootModule>();
        if (apps == null) return out;
        for (int i = 0; i < apps.length(); i++) {
            JSONObject a = apps.optJSONObject(i);
            if (a == null) continue;
            String pkg = a.optString("packageName", "");
            if (pkg.isEmpty() || pkgs == null) continue;
            JSONArray vers = pkgs.optJSONArray(pkg);
            if (vers == null || vers.length() == 0) continue;
            JSONObject v = vers.optJSONObject(0);
            if (v == null) continue;
            RootModule m = new RootModule();
            m.source = "LSPosed";
            m.id = pkg;
            m.name = a.optString("name", pkg);
            m.summary = a.optString("summary", "");
            m.author = a.optString("authorName", "");
            m.license = a.optString("license", "");
            m.version = v.optString("versionName", a.optString("suggestedVersionName", ""));
            m.versionCode = String.valueOf(v.optLong("versionCode", 0));
            m.downloadUrl = base + v.optString("apkName", "");
            m.sourceUrl = a.optString("sourceCode", "");
            m.iconUrl = base + "icons/" + pkg + ".png";
            m.timestamp = a.optLong("lastUpdated", a.optLong("added", 0));
            m.verified = true;
            if (!m.downloadUrl.endsWith("/")) out.add(m);
        }
        return out;
    }

    public static List<RootModule> parseRootAtlas(String json) throws Exception {
        JSONObject root = new JSONObject(json);
        JSONArray arr = root.optJSONArray("modules");
        List<RootModule> out = new ArrayList<RootModule>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            RootModule m = new RootModule();
            m.source = "RootAtlas";
            m.id = o.optString("id", "");
            m.name = o.optString("name", m.id);
            m.author = o.optString("author", "");
            m.summary = o.optString("description", "");
            m.version = o.optString("version", "");
            m.versionCode = String.valueOf(o.optLong("versionCode", 0));
            m.license = o.optString("license", "");
            m.verified = o.optBoolean("verified", false);
            m.timestamp = o.optLong("timestamp", 0);
            m.iconUrl = o.optString("icon", "");
            if (m.iconUrl.isEmpty()) m.iconUrl = githubAvatar(o.optString("homepage", ""));
            JSONObject track = o.optJSONObject("track");
            if (track != null) {
                m.sourceUrl = track.optString("source", "");
                if (m.iconUrl.isEmpty()) m.iconUrl = githubAvatar(m.sourceUrl);
                if (m.timestamp == 0) m.timestamp = (long) (track.optDouble("added", 0) * 1000L);
            }
            JSONArray vers = o.optJSONArray("versions");
            JSONObject best = null;
            long bestCode = Long.MIN_VALUE, bestTime = Long.MIN_VALUE;
            if (vers != null) {
                for (int j = 0; j < vers.length(); j++) {
                    JSONObject v = vers.optJSONObject(j);
                    if (v == null) continue;
                    long vc = v.optLong("versionCode", 0);
                    long ts = (long) (v.optDouble("timestamp", 0) * 1000L);
                    if (vc > bestCode || (vc == bestCode && ts > bestTime)) {
                        best = v; bestCode = vc; bestTime = ts;
                    }
                }
            }
            if (best != null) {
                m.version = best.optString("version", m.version);
                m.versionCode = String.valueOf(best.optLong("versionCode", 0));
                m.downloadUrl = best.optString("zipUrl", "");
                m.timestamp = Math.max(m.timestamp, bestTime);
            }
            m.readmeUrl = o.optString("readme", "");
            m.detailUrl = m.readmeUrl;
            if (m.sourceUrl.isEmpty()) m.sourceUrl = o.optString("support", "");
            if (m.iconUrl.isEmpty()) m.iconUrl = githubAvatar(o.optString("support", ""));
            if (!m.id.isEmpty()) out.add(m);
        }
        return out;
    }

    /** 从 GitHub 项目识别 Root 模块：LSPosed/Xposed 或 Magisk/KernelSU/APatch 模块。 */
    public static boolean looksRoot(Gh.Repo r, int category) {
        if (r == null) return false;
        String low = ((r.full == null ? "" : r.full) + " "
                + (r.desc == null ? "" : r.desc) + " "
                + (r.topics == null ? "" : r.topics)).toLowerCase();
        boolean module = low.contains("module") || low.contains("mod");
        if (category == 0) {
            return (low.contains("lsposed") || low.contains("xposed"))
                    && (module || low.contains("hook"));
        }
        return (low.contains("magisk") || low.contains("kernelsu")
                || low.contains("apatch")) && (module || low.contains("zygisk") || low.contains("meta"));
    }

    public static RootModule fromGh(Gh.Repo r, int category) {
        RootModule m = new RootModule();
        m.githubModule = true;
        m.source = category == 0 ? "LSPosed" : "Magisk";
        m.id = r.full == null ? "" : r.full;
        int slash = m.id.indexOf('/');
        m.name = slash >= 0 ? m.id.substring(slash + 1) : m.id;
        m.author = slash >= 0 ? m.id.substring(0, slash) : "";
        m.summary = r.desc == null ? "" : r.desc;
        m.stars = r.stars;
        m.version = "";
        m.sourceUrl = "https://github.com/" + m.id;
        m.iconUrl = (r.avatar != null && !r.avatar.isEmpty()) ? r.avatar
                : githubAvatar(m.sourceUrl);
        m.timestamp = parseTime(r.pushedAt == null ? "" : r.pushedAt);
        m.license = "";
        m.verified = false;
        return m;
    }

    static String firstAuthorAvatar(JSONArray arr) {
        if (arr == null) return "";
        for (int i = 0; i < arr.length(); i++) {
            JSONObject a = arr.optJSONObject(i);
            if (a == null) continue;
            String av = githubAvatar(a.optString("link", ""));
            if (!av.isEmpty()) return av;
        }
        return "";
    }

    public static String githubFull(String url) {
        if (url == null) return "";
        String s = url.trim();
        int i = s.indexOf("github.com/");
        if (i < 0) return "";
        s = s.substring(i + "github.com/".length());
        if (s.startsWith("/")) s = s.substring(1);
        int q = s.indexOf('?'); if (q >= 0) s = s.substring(0, q);
        String[] parts = s.split("/");
        if (parts.length < 2) return "";
        String repo = parts[1];
        if (repo.endsWith(".git")) repo = repo.substring(0, repo.length() - 4);
        if (parts[0].isEmpty() || repo.isEmpty()) return "";
        return parts[0] + "/" + repo;
    }

    static String githubAvatar(String url) {
        if (url == null) return "";
        String s = url.trim();
        int i = s.indexOf("github.com/");
        if (i < 0) return "";
        s = s.substring(i + "github.com/".length());
        if (s.startsWith("/")) s = s.substring(1);
        int slash = s.indexOf('/');
        if (slash <= 0) return "";
        String owner = s.substring(0, slash);
        if (owner.isEmpty() || owner.contains("?") || owner.contains("#")) return "";
        return "https://avatars.githubusercontent.com/" + owner + "?s=96";
    }

    static String authors(JSONArray arr) {
        if (arr == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject a = arr.optJSONObject(i);
            if (a == null) continue;
            String n = a.optString("name", "");
            if (n.isEmpty()) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(n);
        }
        return sb.toString();
    }

    static long parseTime(String s) {
        try {
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'");
            f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
            return f.parse(s).getTime();
        } catch (Exception e) { return 0; }
    }

    public static void download(Activity act, String url, String fileName, String label) {
        if (url == null || url.trim().isEmpty()) {
            Toast.makeText(act, "没有可下载的 ZIP", Toast.LENGTH_SHORT).show();
            return;
        }
        String fn = safeName(fileName);
        boolean apk = fn.toLowerCase().endsWith(".apk");
        if (!apk && !fn.toLowerCase().endsWith(".zip")) fn += ".zip";
        try {
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
            req.setTitle((apk ? "LSPosed 模块：" : "Magisk 模块：") + (label == null ? fn : label));
            req.setDescription(apk ? "正在下载模块 APK" : "正在下载模块 ZIP");
            req.setMimeType(apk ? "application/vnd.android.package-archive" : "application/zip");
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.addRequestHeader("User-Agent", Net.ua);
            if (Build.VERSION.SDK_INT >= 24) req.setAllowedOverMetered(true);
            try {
                req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,
                        "代码货架/RootModules/" + fn);
            } catch (Exception e) {
                req.setDestinationInExternalFilesDir(act, "root_modules", fn);
            }
            DownloadManager dm = (DownloadManager) act.getSystemService(Context.DOWNLOAD_SERVICE);
            dm.enqueue(req);
            Toast.makeText(act, "开始下载 " + fn + "（保存到 下载/代码货架/RootModules）",
                    Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(act, "下载失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    static String safeName(String s) {
        if (s == null) return "module";
        s = s.trim().replaceAll("[^a-zA-Z0-9._-]+", "_");
        if (s.isEmpty()) s = "module";
        return s.length() > 80 ? s.substring(0, 80) : s;
    }

    public static String key(RootModule m) {
        return (m == null ? "" : m.source + ":" + m.id);
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("source", source); o.put("id", id); o.put("name", name);
            o.put("author", author); o.put("summary", summary);
            o.put("version", version); o.put("versionCode", versionCode);
            o.put("downloadUrl", downloadUrl); o.put("sourceUrl", sourceUrl);
            o.put("readmeUrl", readmeUrl); o.put("detailUrl", detailUrl);
            o.put("license", license); o.put("iconUrl", iconUrl); o.put("metamodule", metamodule);
            o.put("zygisk", zygisk); o.put("verified", verified);
            o.put("stars", stars); o.put("timestamp", timestamp);
            o.put("githubModule", githubModule);
        } catch (JSONException ignore) {}
        return o;
    }

    public static RootModule fromJson(JSONObject o) {
        RootModule m = new RootModule();
        if (o == null) return m;
        m.source = o.optString("source", "ShizuSU");
        m.id = o.optString("id", "");
        m.name = o.optString("name", m.id);
        m.author = o.optString("author", "");
        m.summary = o.optString("summary", "");
        m.version = o.optString("version", "");
        m.versionCode = o.optString("versionCode", "");
        m.downloadUrl = o.optString("downloadUrl", "");
        m.sourceUrl = o.optString("sourceUrl", "");
        m.readmeUrl = o.optString("readmeUrl", "");
        m.detailUrl = o.optString("detailUrl", "");
        m.license = o.optString("license", "");
        m.iconUrl = o.optString("iconUrl", "");
        m.metamodule = o.optBoolean("metamodule", false);
        m.zygisk = o.optBoolean("zygisk", false);
        m.verified = o.optBoolean("verified", false);
        m.stars = o.optLong("stars", -1);
        m.timestamp = o.optLong("timestamp", 0);
        m.githubModule = o.optBoolean("githubModule", false);
        return m;
    }

    public static List<RootModule> favorites(Context c) {
        List<RootModule> out = new ArrayList<RootModule>();
        try {
            JSONArray arr = new JSONArray(Prefs.rootFavJson(c));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) out.add(fromJson(o));
            }
        } catch (Exception ignore) {}
        return out;
    }

    public static boolean isFavorite(Context c, RootModule m) {
        if (m == null) return false;
        String k = key(m);
        for (RootModule f : favorites(c)) if (key(f).equals(k)) return true;
        return false;
    }

    public static boolean toggleFavorite(Context c, RootModule m) {
        if (m == null) return false;
        List<RootModule> list = favorites(c);
        String k = key(m);
        boolean removed = false;
        for (int i = list.size() - 1; i >= 0; i--) {
            if (key(list.get(i)).equals(k)) { list.remove(i); removed = true; }
        }
        if (!removed) list.add(m);
        JSONArray arr = new JSONArray();
        for (RootModule x : list) arr.put(x.toJson());
        Prefs.setRootFavJson(c, arr.toString());
        return !removed;
    }

}
