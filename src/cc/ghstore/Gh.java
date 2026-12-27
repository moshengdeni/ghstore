package cc.ghstore;

import android.content.Context;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Map;
import java.util.HashMap;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** GitHub 仓库 / Release / 详情解析。 */
public class Gh {

    public static class Asset {
        public String name;
        public long size;
        public String url;
        public long downloads;
        /** 1 = APK，2 = ZIP，3 = 其它格式 */
        public int kind = 3;

        public boolean isApk() {
            return kind == 1;
        }

        public boolean isZip() {
            return kind == 2;
        }

        public String ext() {
            int d = name == null ? -1 : name.lastIndexOf('.');
            String e = d > 0 ? name.substring(d + 1).toLowerCase() : "";
            if (e.length() > 4) e = e.substring(0, 4);
            return e;
        }

        public String badge() {
            if (isApk()) return "APK";
            String e = ext();
            return e.isEmpty() ? "BIN" : e.toUpperCase();
        }

        public String sizeText() {
            if (size <= 0) return "大小未知";
            double kb = size / 1024.0;
            if (kb < 1024) return String.format("%.0f KB", kb);
            return String.format("%.1f MB", kb / 1024.0);
        }
    }

    public static class Release {
        public String tag;
        public String date;
        public List<Asset> apks = new ArrayList<Asset>();
    }

    public static class Repo {
        public String full;
        public String desc = "";
        public String avatar = "";
        public long stars = -1;
        public String language = "";
        public String pushedAt = "";
        public String topics = "";
        public String version;
        public String raw;
        public List<Asset> apks = new ArrayList<Asset>();
        public String error;
        /** GitHub 官方标记为不可用/屏蔽 */
        public boolean blocked;
    }

    public static class Comment {
        public int number;
        public String user = "";
        public String title = "";
        public String body = "";
        public String date = "";
        public int replies;
    }

    public static class Reply {
        public long id = 0;
        public String user = "";
        public String body = "";
        public String date = "";
    }

    public static class Detail {
        public String full;
        public String author = "";
        public String avatar = "";
        public String desc = "";
        public String homepage = "";
        public String language = "";
        public String license = "";
        public String updated = "";
        public long stars, forks, issues;
        public List<String> topics = new ArrayList<String>();
        public List<Comment> comments = new ArrayList<Comment>();
        public String readme = "";
        public List<String> images = new ArrayList<String>();
        public String error;
    }

    // ------------------------------------------------------------ release

    public static Repo latest(String full) {
        String body;
        try {
            body = Net.api("/repos/" + full + "/releases/latest");
        } catch (Exception e) {
            try {
                String arr = Net.api("/repos/" + full + "/releases?per_page=1");
                JSONArray a = new JSONArray(arr);
                if (a.length() == 0) return err(full, "没有 Release");
                body = a.getJSONObject(0).toString();
            } catch (Exception e2) {
                return err(full, netMsg(e2));
            }
        }
        return parse(full, body);
    }

    static Repo err(String full, String msg) {
        Repo r = new Repo();
        r.full = full;
        r.error = msg;
        return r;
    }

    static String netMsg(Exception e) {
        String m = e.getMessage();
        return (m == null || m.isEmpty()) ? "网络错误" : m;
    }

    public static Repo parse(String full, String body) {
        Repo repo = new Repo();
        repo.full = full;
        repo.raw = body;
        try {
            JSONObject o = new JSONObject(body);
            repo.version = o.optString("tag_name", o.optString("name", "latest"));
            repo.apks = parseAssets(o.optJSONArray("assets"));
            if (repo.apks.isEmpty()) repo.error = "这个版本没有可下载文件";
        } catch (Exception e) {
            repo.error = "解析失败";
        }
        return repo;
    }

    static List<Asset> parseAssets(JSONArray assets) throws Exception {
        List<Asset> out = new ArrayList<Asset>();
        if (assets == null) return out;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject a = assets.getJSONObject(i);
            String n = a.optString("name", "");
            String low = n.toLowerCase();
            if (n.isEmpty()) continue;
            Asset as = new Asset();
            as.name = n;
            as.size = a.optLong("size", 0);
            as.url = a.optString("browser_download_url", "");
            as.downloads = a.optLong("download_count", 0);
            if (low.endsWith(".apk")) {
                as.kind = 1;
            } else if (low.endsWith(".zip") || low.endsWith(".xapk") || low.endsWith(".apks")) {
                as.kind = 2;
            } else {
                as.kind = 3;
            }
            out.add(as);
        }
        Collections.sort(out, new Comparator<Asset>() {
            public int compare(Asset a, Asset b) {
                return score(b.name) - score(a.name);
            }
        });
        return out;
    }

    static int score(String name) {
        String n = name.toLowerCase();
        int s = 0;
        if (n.endsWith(".apk")) s += 100;
        else if (n.endsWith(".zip") || n.endsWith(".xapk") || n.endsWith(".apks")) s += 80;
        else if (n.endsWith(".exe") || n.endsWith(".msi") || n.endsWith(".dmg")
                || n.endsWith(".jar") || n.endsWith(".deb") || n.endsWith(".rpm")
                || n.endsWith(".ipa") || n.endsWith(".7z") || n.endsWith(".rar")
                || n.endsWith(".tar.gz") || n.endsWith(".tgz") || n.endsWith(".xz")
                || n.endsWith(".bin") || n.endsWith(".appimage")) s += 60;
        if (n.contains("sum") || n.endsWith(".sig") || n.endsWith(".asc") || n.contains("checksum")) s -= 60;
        if (n.contains("universal")) s += 40;
        if (n.contains("arm64") || n.contains("aarch64")) s += 30;
        if (n.contains("v8a") && !n.contains("v7a")) s += 10;
        if (n.contains("arm")) s += 5;
        if (n.contains("release")) s += 3;
        if (n.contains("beta") || n.contains("alpha")) s -= 20;
        return s;
    }

    /** 为 size 缺失的资产（尤其是源码 ZIP）通过 HEAD 获取真实 Content-Length。 */
    public static void fillMissingSizes(List<Release> rels) {
        if (rels == null) return;
        int checked = 0;
        for (Release r : rels) {
            if (r == null || r.apks == null) continue;
            for (Asset a : r.apks) {
                if (a == null || a.size > 0 || a.url == null || !a.url.startsWith("http")) continue;
                if (checked++ >= 20) return;
                java.net.HttpURLConnection h = null;
                try {
                    h = (java.net.HttpURLConnection) new java.net.URL(a.url).openConnection();
                    h.setInstanceFollowRedirects(true);
                    h.setRequestMethod("HEAD");
                    h.setConnectTimeout(3500);
                    h.setReadTimeout(3500);
                    h.setRequestProperty("User-Agent", Net.ua);
                    h.setRequestProperty("Accept-Encoding", "identity");
                    h.getResponseCode();
                    String cl = h.getHeaderField("Content-Length");
                    if (cl != null) {
                        long n = Long.parseLong(cl.trim());
                        if (n > 0) a.size = n;
                    }
                } catch (Exception ignore) {
                } finally { if (h != null) h.disconnect(); }
            }
        }
    }

    /** 版本列表，带一天缓存；完全没有 release 的仓库给一个源码包，保证一定有下载项。 */
    /** 强制从 GitHub 获取最新 Release，并更新本地缓存。 */
    public static List<Release> releasesFresh(Context c, String full, int n) throws Exception {
        String body = Net.api("/repos/" + full + "/releases?per_page=" + n);
        Prefs.relsPut(c, full, body);
        return ensureDownloadable(parseReleases(body), full);
    }

    public static List<Release> releases(Context c, String full, int n) throws Exception {
        String body = Prefs.relsGet(c, full);
        if (body == null) {
            body = Net.api("/repos/" + full + "/releases?per_page=" + n);
            Prefs.relsPut(c, full, body);
        }
        List<Release> out = parseReleases(body);
        return ensureDownloadable(out, full);
    }

    public static List<Release> parseReleases(String body) throws Exception {
        JSONArray arr = new JSONArray(body);
        List<Release> out = new ArrayList<Release>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Release r = new Release();
            r.tag = o.optString("tag_name", o.optString("name", "版本"));
            String d = o.optString("published_at", "");
            r.date = d.length() >= 10 ? d.substring(0, 10) : "";
            r.apks = parseAssets(o.optJSONArray("assets"));
            out.add(r);
        }
        return out;
    }

    /** 无 release / 无资产时补上源码 ZIP，任何项目都能下到东西。 */
    public static List<Release> ensureDownloadable(List<Release> rels, String full) {
        boolean any = false;
        if (rels != null) {
            for (Release r : rels) if (!r.apks.isEmpty()) { any = true; break; }
        }
        if (any) return rels;
        List<Release> out = rels == null ? new ArrayList<Release>() : new ArrayList<Release>(rels);
        Release src = new Release();
        src.tag = "源码";
        src.date = "";
        String name = full.substring(full.indexOf('/') + 1);
        Asset a = new Asset();
        a.name = name + "-source.zip";
        a.size = 0;
        a.url = "https://github.com/" + full + "/archive/HEAD.zip";
        a.kind = 2;
        src.apks.add(a);
        out.add(0, src);
        return out;
    }

    /** 资产下载总数（所有版本所有文件的 download_count 之和）。 */
    public static long sumDownloads(String releasesJson) {
        long sum = 0;
        try {
            JSONArray arr = new JSONArray(releasesJson);
            for (int i = 0; i < arr.length(); i++) {
                JSONArray as = arr.getJSONObject(i).optJSONArray("assets");
                if (as == null) continue;
                for (int j = 0; j < as.length(); j++) {
                    sum += as.getJSONObject(j).optLong("download_count", 0);
                }
            }
        } catch (Exception ignore) {
        }
        return sum;
    }

    public static long downloadsOf(Context c, String full) throws Exception {
        long cached = Prefs.dcGet(c, full);
        if (cached >= 0) return cached;
        String rel = Prefs.relsGet(c, full);
        if (rel == null) {
            rel = Net.api("/repos/" + full + "/releases?per_page=20");
            Prefs.relsPut(c, full, rel);
        }
        long sum = sumDownloads(rel);
        Prefs.dcPut(c, full, sum);
        return sum;
    }

    /** 与项目详情相同的 GitHub README 加载逻辑：API 读取、Base64 解码、图片绝对化、Markdown 截断。 */
    public static String readme(String full) throws Exception {
        if (full == null || full.isEmpty()) return "";
        String body = Net.api("/repos/" + full + "/readme");
        return processReadmeJson(body, full, "HEAD");
    }

    // ------------------------------------------------------------- 详情

    /** 与项目详情一致的 README 解析：GitHub readme API、Base64、相对图片绝对化、长度限制。 */
    static String processReadmeJson(String body, String full, String branch) {
        if (body == null || body.isEmpty()) return "";
        try {
            JSONObject r = new JSONObject(body);
            String content = r.optString("content", "")
                    .replace("\n", "").replace("\r", "");
            String rawText = new String(Base64.decode(content, Base64.DEFAULT), "UTF-8");
            String readmePath = r.optString("path", "");
            return keepMarkdown(absolutizeImages(rawText, full, branch, readmePath), 12000);
        } catch (Exception ignore) {
            return "";
        }
    }

    public static Detail detail(String full) {
        Detail d = new Detail();
        d.full = full;
        final String[] repoBody = {null};
        final String[] repoErr = {null};
        final String[] readmeBody = {null};
        final String[] issuesBody = {null};
        final String[] branch = {"main"};
        Thread t1 = new Thread(new Runnable() {
            public void run() {
                try { repoBody[0] = Net.api("/repos/" + full); }
                catch (Exception e) { repoBody[0] = null; repoErr[0] = e.getMessage(); }
            }
        });
        Thread t2 = new Thread(new Runnable() {
            public void run() {
                try { readmeBody[0] = Net.api("/repos/" + full + "/readme"); } catch (Exception e) { readmeBody[0] = null; }
            }
        });
        Thread t3 = new Thread(new Runnable() {
            public void run() {
                try {
                    issuesBody[0] = Net.api("/repos/" + full
                            + "/issues?state=all&per_page=5&sort=comments");
                } catch (Exception e) { issuesBody[0] = null; }
            }
        });
        t1.start(); t2.start(); t3.start();
        try { t1.join(12000); } catch (Exception ignore) {}
        try { t2.join(12000); } catch (Exception ignore) {}
        try { t3.join(12000); } catch (Exception ignore) {}
        if (repoBody[0] == null) {
            String em = repoErr[0] == null ? "" : repoErr[0];
            d.error = (em.contains("不存在") || em.contains("屏蔽") || em.contains("451")
                    || em.toLowerCase(java.util.Locale.ROOT).contains("blocked"))
                    ? "该项目已被 GitHub 屏蔽或已删除" : "网络错误";
            return d;
        }
        try {
            JSONObject o = new JSONObject(repoBody[0]);
            if (o.optBoolean("disabled", false) || o.optBoolean("blocked", false)) {
                d.error = "该项目已被 GitHub 屏蔽";
                return d;
            }
            d.desc = o.optString("description", "");
            if ("null".equals(d.desc)) d.desc = "";
            d.stars = o.optLong("stargazers_count", 0);
            d.forks = o.optLong("forks_count", 0);
            d.issues = o.optLong("open_issues_count", 0);
            d.language = o.optString("language", "");
            if ("null".equals(d.language)) d.language = "";
            JSONObject owner = o.optJSONObject("owner");
            d.author = owner != null ? owner.optString("login", "") : "";
            d.avatar = smallAvatar(owner != null ? owner.optString("avatar_url", "") : "");
            if (d.author.isEmpty() && full.contains("/")) {
                d.author = full.substring(0, full.indexOf('/'));
            }
            JSONObject lic = o.optJSONObject("license");
            if (lic != null) {
                d.license = lic.optString("spdx_id", lic.optString("name", ""));
                if ("NOASSERTION".equals(d.license)) d.license = "其它";
            }
            d.homepage = o.optString("homepage", "");
            if ("null".equals(d.homepage)) d.homepage = "";
            String br = o.optString("default_branch", "");
            if (br != null && br.length() > 0) branch[0] = br;
            String up = o.optString("pushed_at", "");
            d.updated = up.length() >= 10 ? up.substring(0, 10) : "";
            JSONArray tp = o.optJSONArray("topics");
            if (tp != null) {
                for (int i = 0; i < tp.length() && i < 6; i++) d.topics.add(tp.optString(i));
            }
        } catch (Exception e) {
            d.error = netMsg(e);
            return d;
        }
        if (readmeBody[0] != null) {
            try {
                JSONObject r = new JSONObject(readmeBody[0]);
                String content = r.optString("content", "");
                byte[] raw = Base64.decode(content.replace("\n", "").replace("\r", ""), Base64.DEFAULT);
                String rawText = new String(raw, "UTF-8");
                String readmePath = r.optString("path", "");
                // 与模块详情共用同一套 README 清洗逻辑
                d.readme = processReadmeJson(readmeBody[0], full, branch[0]);
                d.images = extractImages(rawText, full, branch[0], readmePath);
            } catch (Exception ignore) {
            }
        }
        if (issuesBody[0] != null) {
            try {
                JSONArray arr = new JSONArray(issuesBody[0]);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    if (o.has("pull_request")) continue;
                    Comment cm = new Comment();
                    cm.number = o.optInt("number", 0);
                    JSONObject u = o.optJSONObject("user");
                    cm.user = u != null ? u.optString("login", "") : "";
                    cm.title = o.optString("title", "");
                    String body = o.optString("body", "");
                    cm.body = clean(body == null ? "" : body, 220);
                    String dt = o.optString("created_at", "");
                    cm.date = dt.length() >= 10 ? dt.substring(0, 10) : "";
                    cm.replies = o.optInt("comments", 0);
                    d.comments.add(cm);
                }
            } catch (Exception ignore) {
            }
        }
        return d;
    }

    /** Issues 评论列表（分页）。 */
    public static List<Comment> issues(Context c, String full, int page, int perPage) throws Exception {
        String body = Net.api("/repos/" + full + "/issues?state=all&sort=created&per_page="
                + perPage + "&page=" + page);
        DiskCache.put(c, "issues:" + full + ":" + page + ":" + perPage, body);
        return parseIssues(body);
    }

    public static List<Comment> cachedIssues(Context c, String full, int page, int perPage) {
        try {
            String body = DiskCache.get(c, "issues:" + full + ":" + page + ":" + perPage);
            return body == null ? null : parseIssues(body);
        } catch (Exception e) {
            return null;
        }
    }

    static List<Comment> parseIssues(String body) throws Exception {
        JSONArray arr = new JSONArray(body);
        List<Comment> out = new ArrayList<Comment>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            if (o.has("pull_request")) continue;
            Comment cm = new Comment();
            cm.number = o.optInt("number", 0);
            JSONObject u = o.optJSONObject("user");
            cm.user = u != null ? u.optString("login", "") : "";
            cm.title = o.optString("title", "");
            cm.body = clean(o.optString("body", ""), 300);
            String dt = o.optString("created_at", "");
            cm.date = dt.length() >= 10 ? dt.substring(0, 10) : "";
            cm.replies = o.optInt("comments", 0);
            out.add(cm);
        }
        return out;
    }

    /** 某个 issue 的回复（GitHub issue comments，分页）。 */
    public static List<Reply> issueComments(Context c, String full, int number, int page, int perPage) throws Exception {
        String body = Net.api("/repos/" + full + "/issues/" + number + "/comments?per_page="
                + perPage + "&page=" + page);
        DiskCache.put(c, "replies:" + full + ":" + number + ":" + page + ":" + perPage, body);
        return parseReplies(body);
    }

    public static List<Reply> cachedReplies(Context c, String full, int number, int page, int perPage) {
        try {
            String body = DiskCache.get(c, "replies:" + full + ":" + number + ":" + page + ":" + perPage);
            return body == null ? null : parseReplies(body);
        } catch (Exception e) {
            return null;
        }
    }

    static List<Reply> parseReplies(String body) throws Exception {
        JSONArray arr = new JSONArray(body);
        List<Reply> out = new ArrayList<Reply>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Reply r = new Reply();
            r.id = o.optLong("id", 0);
            JSONObject u = o.optJSONObject("user");
            r.user = u != null ? u.optString("login", "") : "";
            r.body = clean(o.optString("body", ""), 4000);
            String dt = o.optString("created_at", "");
            r.date = dt.length() >= 10 ? dt.substring(0, 10) : "";
            out.add(r);
        }
        return out;
    }


    // ------------------------------------------------------------- GitHub 登录 / 星标 / 评论

    /** 校验 Token 并返回 {login, name}（直连 api.github.com，不经过镜像）。 */
    public static String[] whoami(String tok) throws Exception {
        String body = Net.get("https://api.github.com/user", tok);
        org.json.JSONObject o = new org.json.JSONObject(body);
        String login = o.optString("login", "");
        if (login.isEmpty()) throw new Exception("登录失败：未返回用户信息");
        return new String[]{login, o.optString("name", "")};
    }

    /** 拉取登录用户的一页 GitHub Star（官网收藏）。 */
    public static List<Repo> starred(String tok, int page, int perPage) throws Exception {
        String body = Net.get("https://api.github.com/user/starred?per_page=" + perPage + "&page=" + page, tok);
        return parseRepoArray(new JSONArray(body));
    }

    public static List<String> syncStarred(Context c, String tok) throws Exception {
        return syncStarred(c, tok, false);
    }

    /**
     * 把 GitHub Star 同步成本地收藏列表（最多 1000 个）。
     * pushLocal=true 时（登录那一刻）把本机原来的收藏也加到 GitHub 星标，实现本地收藏并入官网收藏。
     */
    public static List<String> syncStarred(Context c, String tok, boolean pushLocal) throws Exception {
        List<String> local = pushLocal ? Prefs.favList(c) : new ArrayList<String>();
        List<String> all = new ArrayList<String>();
        for (int p = 1; p <= 10; p++) {
            List<Repo> list = starred(tok, p, 100);
            for (Repo r : list) {
                all.add(r.full);
                if (r.stars >= 0) Prefs.starPut(c, r.full, r.stars);
                if (r.desc != null && !r.desc.isEmpty()) Prefs.descPut(c, r.full, r.desc);
            }
            if (list.size() < 100) break;
        }
        if (pushLocal) {
            for (int i = local.size() - 1; i >= 0; i--) {
                String f = local.get(i);
                if (!all.contains(f)) {
                    try {
                        setStar(tok, f, true);
                        all.add(0, f);
                    } catch (Exception ignore) {
                    }
                }
            }
        }
        Prefs.favSetList(c, all);
        return all;
    }

    /** 给 GitHub 官网加星 / 取消星标。 */
    public static void setStar(String tok, String full, boolean star) throws Exception {
        Net.send("https://api.github.com/user/starred/" + full, star ? "PUT" : "DELETE", null, tok);
    }

    /** 在某个 Issue 下发表评论，返回新评论。 */
    public static Reply postIssueComment(String tok, String full, int number, String text) throws Exception {
        org.json.JSONObject body = new org.json.JSONObject();
        body.put("body", text);
        String resp = Net.post("https://api.github.com/repos/" + full + "/issues/" + number + "/comments",
                body.toString(), tok);
        org.json.JSONObject o = new org.json.JSONObject(resp);
        Reply r = new Reply();
        org.json.JSONObject u = o.optJSONObject("user");
        r.user = u != null ? u.optString("login", "") : "";
        r.body = o.optString("body", text);
        String dt = o.optString("created_at", "");
        r.date = dt.length() >= 10 ? dt.substring(0, 10) : "";
        return r;
    }

    /** 从 README 原文里提取可展示的图片地址，过滤徽章类小图，解析相对路径。 */
    static List<String> extractImages(String md, String full, String branch, String readmePath) {
        List<String> out = new ArrayList<String>();
        if (md == null || md.isEmpty()) return out;
        String s = md.replaceAll("(?s)```.*?```", "\n").replaceAll("(?s)<!--.*?-->", "");
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("!\\[[^\\]]*\\]\\(\\s*([^)\\s]+)(?:\\s+\"[^\"]*\")?\\s*\\)")
                    .matcher(s);
            while (m.find() && out.size() < 8) addImage(out, m.group(1), full, branch, readmePath);
            java.util.regex.Matcher m2 = java.util.regex.Pattern
                    .compile("<img[^>]+src=[\"']([^\"']+)[\"']", java.util.regex.Pattern.CASE_INSENSITIVE)
                    .matcher(s);
            while (m2.find() && out.size() < 8) addImage(out, m2.group(1), full, branch, readmePath);
        } catch (Exception ignore) {
        }
        return out;
    }

    static void addImage(List<String> out, String u, String full, String branch, String readmePath) {
        if (u == null) return;
        u = u.trim();
        if (u.isEmpty() || u.startsWith("data:")) return;
        String low = u.toLowerCase(java.util.Locale.US);
        if (low.endsWith(".svg") || low.contains("shields.io") || low.contains("badgen")
                || low.contains("badge") || low.contains("visitor") || low.contains("codecov")
                || low.contains("coveralls") || low.contains("travis-ci") || low.contains("opencollective")
                || low.contains("star-history") || low.contains("trendshift")) return;
        if (u.startsWith("https://github.com/")) {
            u = u.replace("https://github.com/", "https://raw.githubusercontent.com/").replace("/blob/", "/");
        } else if (u.startsWith("http://") || u.startsWith("https://")) {
            // 保留外链图片
        } else if (u.startsWith("//")) {
            u = "https:" + u;
        } else {
            String dir = "";
            if (readmePath != null && readmePath.contains("/")) {
                dir = readmePath.substring(0, readmePath.lastIndexOf('/') + 1);
            }
            if (u.startsWith("/")) u = u.substring(1);
            else u = dir + u;
            String[] parts = u.split("/");
            java.util.ArrayDeque<String> st = new java.util.ArrayDeque<String>();
            for (String part : parts) {
                if (part.isEmpty() || part.equals(".")) continue;
                if (part.equals("..")) {
                    if (!st.isEmpty()) st.removeLast();
                } else {
                    st.addLast(part);
                }
            }
            StringBuilder sb = new StringBuilder("https://raw.githubusercontent.com/")
                    .append(full).append('/').append(branch).append('/');
            for (String part : st) sb.append(part).append('/');
            u = sb.toString();
            if (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        }
        if (u.length() > 0 && !out.contains(u)) out.add(u);
    }

    /** 把 README 中各种写法的图片地址解析成可直接加载的绝对 URL。 */
    static String resolveImageUrl(String u, String full, String branch, String readmePath) {
        if (u == null) return "";
        u = u.trim();
        if (u.isEmpty() || u.startsWith("data:")) return u;
        if (u.startsWith("https://github.com/")) {
            u = u.replace("https://github.com/", "https://raw.githubusercontent.com/").replace("/blob/", "/");
        } else if (u.startsWith("http://") || u.startsWith("https://")) {
            // external image
        } else if (u.startsWith("//")) {
            u = "https:" + u;
        } else {
            String dir = "";
            if (readmePath != null && readmePath.contains("/")) {
                dir = readmePath.substring(0, readmePath.lastIndexOf('/') + 1);
            }
            if (u.startsWith("/")) u = u.substring(1);
            else u = dir + u;
            String[] parts = u.split("/");
            java.util.ArrayDeque<String> st = new java.util.ArrayDeque<String>();
            for (String part : parts) {
                if (part.isEmpty() || part.equals(".")) continue;
                if (part.equals("..")) { if (!st.isEmpty()) st.removeLast(); }
                else st.addLast(part);
            }
            StringBuilder sb = new StringBuilder("https://raw.githubusercontent.com/")
                    .append(full).append('/').append(branch).append('/');
            for (String part : st) sb.append(part).append('/');
            u = sb.toString();
            if (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        }
        return u;
    }

    static String absolutizeImages(String md, String full, String branch, String readmePath) {
        if (md == null || md.isEmpty()) return "";
        String s = md;
        // 引用式图片定义：[id]: url
        Map<String, String> refs = new HashMap<String, String>();
        try {
            java.util.regex.Matcher rd = java.util.regex.Pattern
                    .compile("(?m)^\\s*\\[([^\\]]+)\\]:\\s*(\\S+)(?:\\s+.*)?$").matcher(s);
            while (rd.find()) refs.put(rd.group(1).trim().toLowerCase(), rd.group(2).trim());
            // ![alt][id]
            java.util.regex.Matcher rm = java.util.regex.Pattern
                    .compile("!\\[([^\\]]*)\\]\\[([^\\]]+)\\]").matcher(s);
            StringBuffer sb = new StringBuffer();
            while (rm.find()) {
                String url = refs.get(rm.group(2).trim().toLowerCase());
                if (url != null) {
                    String abs = resolveImageUrl(url, full, branch, readmePath);
                    rm.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(
                            "![" + rm.group(1) + "](" + abs + ")"));
                }
            }
            rm.appendTail(sb);
            s = sb.toString();
        } catch (Exception ignore) {
        }
        // 行内 Markdown 图片 ![alt](url)
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("!\\[([^\\]]*)\\]\\(\\s*([^)\\s]+)([^)]*)\\)").matcher(s);
            StringBuffer sb = new StringBuffer();
            while (m.find()) {
                String abs = resolveImageUrl(m.group(2), full, branch, readmePath);
                m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(
                        "![" + m.group(1) + "](" + abs + m.group(3) + ")"));
            }
            m.appendTail(sb);
            s = sb.toString();
        } catch (Exception ignore) {
        }
        // HTML <img src="...">
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("(<img[^>]+src=[\"'])([^\"']+)([\"'])",
                            java.util.regex.Pattern.CASE_INSENSITIVE).matcher(s);
            StringBuffer sb = new StringBuffer();
            while (m.find()) {
                String abs = resolveImageUrl(m.group(2), full, branch, readmePath);
                m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(
                        m.group(1) + abs + m.group(3)));
            }
            m.appendTail(sb);
            s = sb.toString();
        } catch (Exception ignore) {
        }
        return s;
    }

    /** 保留原始 Markdown（标题、代码块、图片、链接），只做换行统一与长度限制。 */
    static String keepMarkdown(String md, int max) {
        if (md == null) return "";
        String s = md.replace("\r\n", "\n").replace('\r', '\n');
        if (s.length() > max) s = s.substring(0, max) + "\n…";
        return s;
    }

    static String clean(String md, int max) {
        String s = md;
        s = s.replaceAll("(?s)```.*?```", "\n");
        s = s.replaceAll("(?s)<!--.*?-->", "");
        s = s.replaceAll("!\\[[^\\]]*\\]\\([^)]*\\)", "");
        s = s.replaceAll("\\[([^\\]]*)\\]\\([^)]*\\)", "$1");
        s = s.replaceAll("<[^>]+>", "");
        s = s.replaceAll("(?m)^\\s{0,3}#{1,6}\\s*", "");
        s = s.replaceAll("(?m)^\\s*>\\s?", "");
        s = s.replaceAll("`([^`]*)`", "$1");
        s = s.replaceAll("(?m)^\\s*[-*+]\\s+", "  ");
        s = s.replaceAll("\\|", " ");
        s = s.replaceAll("[ \\t]+", " ");
        s = s.replaceAll("\\n{3,}", "\n\n");
        s = s.trim();
        if (s.length() > max) s = s.substring(0, max) + " …";
        return s;
    }

    // ---- 详情缓存序列化（预加载用） ----
    public static String detailToJson(Detail d) {
        try {
            JSONObject o = new JSONObject();
            o.put("full", d.full);
            o.put("author", d.author);
            o.put("avatar", d.avatar == null ? "" : d.avatar);
            o.put("desc", d.desc);
            o.put("homepage", d.homepage);
            o.put("language", d.language);
            o.put("license", d.license);
            o.put("updated", d.updated);
            o.put("stars", d.stars);
            o.put("forks", d.forks);
            o.put("issues", d.issues);
            o.put("readme", d.readme);
            JSONArray im = new JSONArray();
            if (d.images != null) for (String u : d.images) im.put(u);
            o.put("images", im);
            JSONArray t = new JSONArray();
            for (String s : d.topics) t.put(s);
            o.put("topics", t);
            JSONArray cs = new JSONArray();
            for (Comment c : d.comments) {
                JSONObject co = new JSONObject();
                co.put("number", c.number);
                co.put("user", c.user);
                co.put("title", c.title);
                co.put("body", c.body);
                co.put("date", c.date);
                co.put("replies", c.replies);
                cs.put(co);
            }
            o.put("comments", cs);
            o.put("error", d.error == null ? "" : d.error);
            return o.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    public static Detail detailFromJson(String s) {
        Detail d = new Detail();
        try {
            JSONObject o = new JSONObject(s);
            d.full = o.optString("full", "");
            d.author = o.optString("author", "");
            d.avatar = o.optString("avatar", "");
            d.desc = o.optString("desc", "");
            d.homepage = o.optString("homepage", "");
            d.language = o.optString("language", "");
            d.license = o.optString("license", "");
            d.updated = o.optString("updated", "");
            d.stars = o.optLong("stars", 0);
            d.forks = o.optLong("forks", 0);
            d.issues = o.optLong("issues", 0);
            d.readme = o.optString("readme", "");
            JSONArray im = o.optJSONArray("images");
            if (im != null) for (int i = 0; i < im.length(); i++) d.images.add(im.optString(i));
            JSONArray t = o.optJSONArray("topics");
            if (t != null) for (int i = 0; i < t.length(); i++) d.topics.add(t.optString(i));
            JSONArray cs = o.optJSONArray("comments");
            if (cs != null) {
                for (int i = 0; i < cs.length(); i++) {
                    JSONObject co = cs.getJSONObject(i);
                    Comment c = new Comment();
                    c.number = co.optInt("number", 0);
                    c.user = co.optString("user", "");
                    c.title = co.optString("title", "");
                    c.body = co.optString("body", "");
                    c.date = co.optString("date", "");
                    c.replies = co.optInt("replies", 0);
                    d.comments.add(c);
                }
            }
            String err = o.optString("error", "");
            d.error = err.isEmpty() ? null : err;
        } catch (Exception e) {
            return null;
        }
        return d;
    }

    // ------------------------------------------------------------- 搜索

    public static List<Repo> search(Context c, String kw, int page, int perPage) throws Exception {
        return search(c, kw, page, perPage, "", "desc", "", 0, 0);
    }

    /** 强制走网络搜索，不使用本地磁盘缓存（用于下拉刷新）。 */
    public static List<Repo> searchFresh(Context c, String kw, int page, int perPage) throws Exception {
        List<Repo> list = queryFull(c, kw, page, perPage, "", "desc", "", 0, 0, false, true);
        return new ArrayList<Repo>(list);
    }

    /** sort: ""（最佳匹配）/stars/forks/updated；order: asc/desc；lang 为空不过滤。 */
    public static List<Repo> search(Context c, String kw, int page, int perPage, String sort,
                                    String order, String lang, int minStars, int days) throws Exception {
        List<Repo> list = queryFull(c, kw, page, perPage, sort, order, lang, minStars, days, false);
        return new ArrayList<Repo>(list);
    }

    public static List<Repo> cachedSearch(Context c, String kw, int page, int perPage) {
        return cachedSearch(c, kw, page, perPage, "", "desc", "", 0, 0);
    }

    public static List<Repo> cachedSearch(Context c, String kw, int page, int perPage, String sort,
                                          String order, String lang, int minStars, int days) {
        try {
            List<Repo> list = queryFull(c, kw, page, perPage, sort, order, lang, minStars, days, true);
            return new ArrayList<Repo>(list);
        } catch (Exception e) {
            return null;
        }
    }

    /** 按综合相关度排序（保留兼容，主搜索已改用 GitHub 服务端排序）。 */
    public static void sortByNameRelevance(List<Repo> list, final String kw) {
        final String k = kw == null ? "" : kw.toLowerCase(Locale.US).trim();
        final String[] toks = k.split("[\\s,，。/]+");
        Collections.sort(list, new Comparator<Repo>() {
            public int compare(Repo a, Repo b) {
                return score(b) - score(a);
            }

            int score(Repo r) {
                String full = r.full.toLowerCase(Locale.US);
                String name = full.contains("/") ? full.substring(full.indexOf('/') + 1) : full;
                String d = r.desc == null ? "" : r.desc.toLowerCase(Locale.US);
                String tp = r.topics == null ? "" : r.topics.toLowerCase(Locale.US);
                int s = 0;
                if (name.equals(k)) s += 120;
                if (name.startsWith(k)) s += 50;
                if (name.contains(k)) s += 30;
                if (full.contains(k)) s += 10;
                if (d.contains(k)) s += 14;
                if (tp.contains(k)) s += 10;
                for (String t : toks) {
                    if (t.length() >= 2) {
                        if (name.contains(t)) s += 6;
                        if (d.contains(t)) s += 3;
                        if (tp.contains(t)) s += 3;
                        if (full.contains(t)) s += 2;
                    }
                }
                if (r.stars > 0) s += (int) Math.min(3, Math.log10(r.stars));
                return s;
            }
        });
    }

    static List<Repo> query(Context c, String kw, int page, int perPage, boolean minStars, boolean cacheOnly) throws Exception {
        return queryFull(c, kw, page, perPage, "", "desc", "", minStars ? 20 : 0, 0, cacheOnly);
    }

    static final ThreadLocal<Integer> LAST_RAW_COUNT = new ThreadLocal<Integer>();

    public static int lastRawCount() {
        Integer v = LAST_RAW_COUNT.get();
        return v == null ? 0 : v;
    }

    static List<Repo> queryFull(Context c, String kw, int page, int perPage, String sort,
                                String order, String lang, int minStars, int days, boolean cacheOnly) throws Exception {
        return queryFull(c, kw, page, perPage, sort, order, lang, minStars, days, cacheOnly, false);
    }

    static List<Repo> queryFull(Context c, String kw, int page, int perPage, String sort,
                                String order, String lang, int minStars, int days,
                                boolean cacheOnly, boolean fresh) throws Exception {
        String k = kw == null ? "" : kw.trim();
        StringBuilder q = new StringBuilder(k);
        // 与 Komi Store 一致：只搜名称和简介，排除归档，允许 fork
        q.append(" in:name,description archived:false fork:true");
        if (minStars > 0) q.append(" stars:>=").append(minStars);
        if (lang != null && !lang.trim().isEmpty()) {
            q.append(" language:").append(lang.trim().replace(" ", ""));
        }
        if (days > 0) {
            try {
                java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
                f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
                String d = f.format(new java.util.Date(System.currentTimeMillis() - (long) days * 86400000L));
                q.append(" pushed:>=").append(d);
            } catch (Exception ignore) {
            }
        }
        String path = "/search/repositories?q=" + URLEncoder.encode(q.toString(), "UTF-8")
                + "&per_page=" + perPage + "&page=" + page;
        if (sort != null && !sort.isEmpty()) {
            path += "&sort=" + sort + "&order=" + ("asc".equals(order) ? "asc" : "desc");
        }
        String key = "search:" + path;
        String body = fresh ? null : DiskCache.get(c, key);
        if (body == null) {
            if (cacheOnly) return new ArrayList<Repo>();
            body = Net.api(path);
            DiskCache.put(c, key, body);
        }
        List<Repo> list = parseItems(body);
        LAST_RAW_COUNT.set(list.size());
        return filterJunk(list);
    }

    public static List<Repo> related(List<Repo> in, String kw) {
        String k = kw.toLowerCase();
        String[] toks = k.split("[\\s,，。/]+");
        List<Repo> hit = new ArrayList<Repo>();
        List<Repo> miss = new ArrayList<Repo>();
        for (Repo r : in) {
            String d = (r.desc == null ? "" : r.desc).toLowerCase(Locale.US);
            String n = r.full.toLowerCase(Locale.US);
            String tp = (r.topics == null ? "" : r.topics).toLowerCase(Locale.US);
            boolean h = d.contains(k) || n.contains(k) || tp.contains(k);
            if (!h) {
                for (String t : toks) {
                    if (t.length() >= 2 && (d.contains(t) || n.contains(t) || tp.contains(t))) {
                        h = true;
                        break;
                    }
                }
            }
            if (h) hit.add(r);
            else miss.add(r);
        }
        hit.addAll(miss);
        return hit;
    }

    /** 过滤乱码 / 灌水 / 无意义项目。 */
    public static List<Repo> filterJunk(List<Repo> in) {
        List<Repo> out = new ArrayList<Repo>();
        for (Repo r : in) {
            if (r == null || r.blocked) continue;
            if (!isJunk(r)) out.add(r);
        }
        return out;
    }

    /** 用户指定屏蔽词：仓库名、作者名、简介或 topics 命中即过滤。 */
    public static final String[] BLOCK_WORDS = {
            "cirosantilli", "戊边", "戍边", "戌边", "边防", "李鹏", "刁进平", "习尽评",
            "刁进评", "刁进平吓抬", "习尽评吓台", "刁进评下台", "下台", "吓台", "吓抬", "毛泽东",
            "周恩来", "刘少奇", "朱德", "彭德怀", "林彪", "刘伯承", "陈毅", "贺龙",
            "聂荣臻", "徐向前", "罗荣桓", "叶剑英", "李大钊", "陈独秀", "孙中山", "孙文",
            "孙逸仙", "邓小平", "陈云", "江泽民", "朱镕基", "李瑞环", "尉健行", "李岚清",
            "胡锦涛", "罗干", "温家宝", "吴邦国", "曾庆红", "贾庆林", "黄菊", "吴官正",
            "李长春", "吴仪", "回良玉", "曾培炎", "曹刚川", "唐家璇", "华建敏", "陈至立",
            "张德江", "俞正声", "王乐泉", "刘云山", "王刚", "王兆国", "刘淇", "贺国强",
            "郭伯雄", "胡耀邦", "习近平", "李克强", "张高丽", "刘延东", "彭丽媛", "王岐山",
            "华国锋", "曾荫权", "习大大", "吴帮国", "无帮国", "无邦国", "无帮过", "瘟家宝",
            "假庆林", "甲庆林", "假青林", "离长春", "习远平", "袭近平", "李磕墙", "贺过墙",
            "和锅枪", "胡主席", "习主席", "毛主席", "布什", "布莱尔", "小泉", "纯一郎",
            "萨马兰奇", "安南", "阿拉法特", "普京", "默克尔", "克林顿", "里根", "尼克松",
            "林肯", "杜鲁门", "赫鲁晓夫", "列宁", "斯大林", "马克思", "恩格斯", "金正日",
            "金日成", "萨达姆", "胡志明", "西哈努克", "希拉克", "撒切尔", "阿罗约", "曼德拉",
            "卡斯特罗", "富兰克林", "华盛顿", "艾森豪威尔", "拿破仑", "亚历山大", "路易", "拉姆斯菲尔德",
            "劳拉", "鲍威尔", "奥巴马", "梅德韦杰夫", "金正恩", "安倍晋三", "本拉登", "奥马尔",
            "柴玲", "达赖", "达赖喇嘛", "江青", "张春桥", "姚文元", "王洪文", "东条英机",
            "希特勒", "墨索里尼", "冈村秀树", "冈村宁次", "高丽朴", "赵紫阳", "王丹", "沃尔开西",
            "李洪志", "李大师", "赖昌星", "马加爵", "班禅", "额尔德尼", "山本五十六", "阿扁",
            "阿扁万岁", "热那亚", "薄熙来", "周永康", "王立军", "令计划", "默罕默德", "徐才厚",
            "粥永康", "轴永康", "肘永康", "周健康", "粥健康", "周小康", "陈良宇", "李登辉",
            "连战", "宋楚瑜", "吕秀莲", "郁慕明", "蒋介石", "蒋中正", "蒋经国", "马英九",
            "新疆势力", "港独", "香港", "乱港", "和平示威", "黑色恐怖", "反蒙面法", "香港人权与民主法案",
            "戴耀廷", "陈健民", "朱耀明", "罗冠聪", "林昶佐", "香港问题", "反送中", "辱华",
            "精日", "建国同志", "中联办", "民族自决", "六四", "六四运动", "东方闪电", "茉莉花",
            "美国之音", "密宗", "民国", "民进党", "民运", "民主", "民主潮", "摩门教",
            "纳粹", "南华早报", "南蛮", "明慧网", "起义", "亲民党", "瘸腿帮", "人民报",
            "法轮功", "法轮大法", "打倒共产党", "台独万岁", "圣战", "示威", "台独", "台独分子",
            "台联", "台湾民国", "台湾岛国", "台湾国", "台湾独立", "太子党", "天安门事件", "屠杀",
            "新党", "新疆独立", "新疆分裂", "新疆国", "疆独", "西藏独立", "西藏分裂", "西藏国",
            "藏独", "藏青会", "藏妇会", "学潮", "学运", "一党专政", "一中一台", "两个中国",
            "一贯道", "游行", "圆满", "造反", "真善忍", "镇压", "政变", "政治",
            "政治反对派", "政治犯", "中共", "共产党", "反党", "反共", "政府", "民主党",
            "中国之春", "转法轮", "自焚", "共党", "共匪", "苏家屯", "基地组织", "塔利班",
            "东亚病夫", "支那", "高治联", "高自联", "专政", "专制", "四人帮", "新闻管制",
            "核工业基地", "核武器", "铀", "原子弹", "氢弹", "导弹", "核潜艇", "大参考",
            "小参考", "国内动态清样", "东突", "中央电视台", "雪山狮子旗", "占领中环", "两国论", "一边一国",
            "赤匪", "道教", "多维", "佛教", "佛祖", "释迦牟尼", "如来", "阿弥陀佛",
            "观世音", "普贤", "文殊", "地藏", "河殇", "回教", "穆罕默德", "穆斯林",
            "升天", "圣母", "耶和华", "耶稣", "伊斯兰", "真主安拉", "白莲教", "天主教",
            "基督教", "东正教", "大法", "法轮", "真理教", "劳动党", "人民党", "国民大会党",
            "自由民主党", "立宪民主党", "穆斯林联盟（谢里夫派）", "人民联盟", "民族主义党", "为泰党", "巫统", "人民公正党",
            "人民行动党", "民主斗争党", "专业集团党", "自由党", "民族主义人民联盟", "共同民主党", "国民力量党", "利库德集团",
            "工党", "正义与发展党", "共和人民党", "伊斯兰共和党", "共和党", "保守党", "基督教民主联盟", "基督教社会联盟",
            "社会民主党", "联盟90/绿党", "复兴党", "社会党", "国民联盟", "统一党", "联邦共产党", "兄弟党",
            "工人社会党", "温和党", "民族联合党", "法律与公正党", "公民纲领", "新民主党", "激进左翼联盟", "青年民主主义者联盟",
            "正义党", "自由前进党", "劳工党", "革命制度党", "国家行动党", "红党", "民族党", "非洲人国民大会",
            "民主联盟", "人民解放运动", "解放阵线党", "全体进步大会党", "人民民主党", "繁荣党", "联合民主联盟", "国家党",
            "国民党", "过敏党", "国敏当"
    };

    public static boolean containsBlockWord(String q) {
        if (q == null) return false;
        String low = q.toLowerCase(Locale.ROOT);
        for (String bw : BLOCK_WORDS) if (low.contains(bw)) return true;
        return false;
    }

    public static boolean isJunk(Repo r) {
        if (r == null || r.full == null) return true;
        String blockHay = (r.full + " " + (r.desc == null ? "" : r.desc)
                + " " + (r.topics == null ? "" : r.topics)).toLowerCase(Locale.ROOT);
        for (String bw : BLOCK_WORDS) {
            if (blockHay.contains(bw)) return true;
        }
        String[] parts = r.full.split("/");
        String name = parts.length > 1 ? parts[1] : r.full;
        String d = r.desc == null ? "" : r.desc;
        String low = (name + " " + d).toLowerCase();
        if (low.matches(".*?(.)\\1{6,}.*")) return true;
        String[] spam = {"test test test", "hello world", "qwertyuiop", "asdfghjkl",
                "1234567890", "lorem ipsum", "just a test", "my test repo"};
        for (String s : spam) if (low.contains(s)) return true;
        String compact = name.replaceAll("[^A-Za-z]", "");
        if (compact.length() >= 14) {
            int vowels = 0;
            for (char ch : compact.toCharArray()) {
                if ("aeiouyAEIOUY".indexOf(ch) >= 0) vowels++;
            }
            if (vowels * 10 < compact.length()) return true;
        }
        String dtrim = d.trim();
        if (dtrim.length() >= 8) {
            int meaningful = 0, total = 0;
            for (int i = 0; i < dtrim.length(); i++) {
                char ch = dtrim.charAt(i);
                if (ch < 128) {
                    if (Character.isLetterOrDigit(ch)) {
                        meaningful++;
                        total++;
                    } else if (ch != ' ' && ch != '\t' && ch != '\n') {
                        total++;
                    }
                } else {
                    if ((ch >= 0x4E00 && ch <= 0x9FFF) || (ch >= 0x3000 && ch <= 0x30FF)) meaningful++;
                    total++;
                }
            }
            if (total > 0 && meaningful * 10 < total * 4) return true;
        }
        return false;
    }

    public static List<Repo> rank(Context c, boolean force, int page, int perPage) throws Exception {
        String key = "rank_p" + page + "_" + perPage;
        if (!force) {
            String cached = DiskCache.get(c, "rank:" + page + "_" + perPage);
            if (cached == null) cached = Prefs.rankPageGet(c, key);
            if (cached != null) return filterJunk(parseItems(cached));
        }
        String q = URLEncoder.encode("topic:android-app stars:>200", "UTF-8");
        String body = Net.api("/search/repositories?q=" + q
                + "&sort=stars&order=desc&per_page=" + perPage + "&page=" + page);
        Prefs.rankPagePut(c, key, body);
        DiskCache.put(c, "rank:" + page + "_" + perPage, body);
        return filterJunk(parseItems(body));
    }

    public static List<Repo> cachedRank(Context c, int page, int perPage) {
        try {
            String cached = DiskCache.get(c, "rank:" + page + "_" + perPage);
            if (cached == null) cached = Prefs.rankPageGet(c, "rank_p" + page + "_" + perPage);
            if (cached == null) return null;
            return filterJunk(parseItems(cached));
        } catch (Exception e) {
            return null;
        }
    }

    public static void cacheDetail(Context c, Detail d) {
        if (c == null || d == null || d.error != null || d.full == null) return;
        DiskCache.put(c, "detail:" + d.full, detailToJson(d));
    }

    public static Detail cachedDetail(Context c, String full) {
        if (c == null || full == null) return null;
        String s = DiskCache.get(c, "detail:" + full);
        if (s == null) return null;
        Detail d = detailFromJson(s);
        return (d != null && d.error == null) ? d : null;
    }

    public static List<Repo> parseItems(String body) throws Exception {
        JSONArray items = new JSONObject(body).optJSONArray("items");
        return parseRepoArray(items);
    }

    static List<Repo> parseRepoArray(JSONArray items) throws Exception {
        List<Repo> out = new ArrayList<Repo>();
        if (items == null) return out;
        for (int i = 0; i < items.length(); i++) {
            Repo r = repoFromJson(items.getJSONObject(i));
            if (r != null) out.add(r);
        }
        return out;
    }

    static String smallAvatar(String av) {
        if (av == null) return "";
        av = av.trim();
        if (av.contains("avatars.githubusercontent.com") && !av.matches(".*[?&]s=\\d+.*")) {
            av += (av.contains("?") ? "&" : "?") + "s=96";
        }
        return av;
    }

    static Repo repoFromJson(JSONObject o) {
        if (o == null) return null;
        String full = o.optString("full_name", "");
        if (full.isEmpty()) return null;
        Repo r = new Repo();
        r.full = full;
        r.desc = o.optString("description", "");
        if ("null".equals(r.desc)) r.desc = "";
        r.stars = o.optLong("stargazers_count", -1);
        r.language = o.optString("language", "");
        if ("null".equals(r.language)) r.language = "";
        r.pushedAt = o.optString("pushed_at", "");
        r.blocked = o.optBoolean("disabled", false) || o.optBoolean("blocked", false);
        JSONObject owner = o.optJSONObject("owner");
        r.avatar = smallAvatar(owner != null ? owner.optString("avatar_url", "") : "");
        if (r.avatar.isEmpty()) {
            String ow = full.contains("/") ? full.substring(0, full.indexOf('/')) : "";
            if (!ow.isEmpty()) r.avatar = "https://avatars.githubusercontent.com/" + ow + "?s=96";
        }
        JSONArray tps = o.optJSONArray("topics");
        if (tps != null) {
            StringBuilder tsb = new StringBuilder();
            for (int t = 0; t < tps.length(); t++) {
                if (tsb.length() > 0) tsb.append(' ');
                tsb.append(tps.optString(t, ""));
            }
            r.topics = tsb.toString();
        }
        return r;
    }

    /** 通过 owner/repo 直接查询仓库信息（用于 GitHub 链接搜索）。 */
    public static Repo repoInfo(String full) throws Exception {
        String body = Net.api("/repos/" + full);
        Repo r = repoFromJson(new JSONObject(body));
        if (r == null) throw new java.io.IOException("仓库无法解析");
        if (r.full == null || r.full.isEmpty()) r.full = full;
        if (r.blocked) throw new java.io.IOException("该项目已被 GitHub 屏蔽");
        return r;
    }

    public static java.util.Map<String, Long> starsOf(Context c, List<String> fulls, boolean force)
            throws Exception {
        java.util.Map<String, Long> out = new java.util.HashMap<String, Long>();
        List<String> missing = new ArrayList<String>();
        for (String f : fulls) {
            long v = force ? -1 : Prefs.starGet(c, f);
            if (v >= 0) out.put(f.toLowerCase(), v);
            else missing.add(f);
        }
        if (missing.isEmpty()) return out;

        // 一次搜索批量取（GitHub 搜索支持多个 repo: 限定）
        StringBuilder q = new StringBuilder();
        for (String f : missing) {
            if (q.length() > 0) q.append(' ');
            q.append("repo:").append(f);
        }
        try {
            String body = Net.api("/search/repositories?q=" + URLEncoder.encode(q.toString(), "UTF-8")
                    + "&per_page=100");
            JSONArray items = new JSONObject(body).optJSONArray("items");
            if (items != null) {
                for (int i = 0; i < items.length(); i++) {
                    JSONObject o = items.getJSONObject(i);
                    String fn = o.optString("full_name", "");
                    long v = o.optLong("stargazers_count", -1);
                    if (!fn.isEmpty() && v >= 0) {
                        out.put(fn.toLowerCase(), v);
                        Prefs.starPut(c, fn, v);
                    }
                }
            }
        } catch (Exception ignore) {
        }

        // 搜索索引里没有的，逐个补（按缓存缺失的来，最多 8 个）
        int extra = 0;
        for (String f : missing) {
            if (out.containsKey(f.toLowerCase())) continue;
            if (extra++ >= 8) break;
            try {
                JSONObject o = new JSONObject(Net.api("/repos/" + f));
                long v = o.optLong("stargazers_count", -1);
                if (v >= 0) {
                    out.put(f.toLowerCase(), v);
                    Prefs.starPut(c, f, v);
                }
            } catch (Exception ignore) {
            }
        }
        return out;
    }

    public static String starText(long s) {
        if (s < 0) return "";
        if (s >= 1000) return String.format("%.1fk", s / 1000.0);
        return String.valueOf(s);
    }

    public static String countText(long n) {
        if (n <= 0) return "0";
        if (n >= 100000000L) return String.format("%.1f亿", n / 100000000.0);
        if (n >= 10000) return String.format("%.1f万", n / 10000.0);
        if (n >= 1000) return String.format("%.1fk", n / 1000.0);
        return String.valueOf(n);
    }
}
