package cc.ghstore;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** 设置 + 缓存。 */
public class Prefs {

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("ghstore", Context.MODE_PRIVATE);
    }

    // ---- 下载通道（保留，供兜底/兼容） ----
    public static int channel(Context c) {
        return sp(c).getInt("channel", 1);
    }

    public static void setChannel(Context c, int v) {
        sp(c).edit().putInt("channel", v).apply();
    }

    /** 下载通道：-1 = 自动选最快；0..4 = 手动指定 */
    public static int dlChannel(Context c) {
        return sp(c).getInt("dl_channel_sel", -1);
    }

    public static void setDlChannel(Context c, int v) {
        sp(c).edit().putInt("dl_channel_sel", v).apply();
    }

    public static int apiIdx(Context c) {
        return sp(c).getInt("api_idx", 0);
    }

    public static void setApiIdx(Context c, int v) {
        sp(c).edit().putInt("api_idx", v).apply();
    }

    public static String token(Context c) {
        SharedPreferences sp = sp(c);
        String raw = sp.getString("token", "");
        String v = SecureStore.decrypt(c, raw);
        if (!raw.isEmpty() && !raw.startsWith(SecureStore.PREFIX) && !v.isEmpty()) {
            sp.edit().putString("token", SecureStore.encrypt(c, v)).apply();
        }
        return v;
    }

    public static void setToken(Context c, String v) {
        sp(c).edit().putString("token", SecureStore.encrypt(c, v == null ? "" : v.trim())).apply();
    }

    // ---- GitHub 登录（App 内 Token 登录） ----
    public static String ghUser(Context c) {
        return sp(c).getString("gh_user", "");
    }

    public static void setGhUser(Context c, String v) {
        sp(c).edit().putString("gh_user", v == null ? "" : v).apply();
    }

    public static boolean loggedIn(Context c) {
        return ghUser(c).length() > 0 && token(c).length() > 10;
    }

    // ---- 主题：0 亮色，1 暗色 ----
    public static int themeMode(Context c) {
        int m = sp(c).getInt("theme_mode", -1);
        if (m == 0 || m == 1) return m;
        if (m == 2 || m == 3) {
            // 旧版视觉模式统一回亮色
            sp(c).edit().putInt("theme_mode", 0).putBoolean("light", true).apply();
            return 0;
        }
        return sp(c).getBoolean("light", false) ? 0 : 1;
    }

    public static void setThemeMode(Context c, int m) {
        if (m != 0 && m != 1) m = 1;
        sp(c).edit().putInt("theme_mode", m).putBoolean("light", m != 1).apply();
    }

    public static boolean light(Context c) {
        return themeMode(c) == 0;
    }

    /** 毛玻璃开关：只改变卡片、导航栏、弹窗等组件材质，不模糊页面背景。 */
    public static boolean frosted(Context c) {
        return sp(c).getBoolean("frosted", false);
    }

    public static void setFrosted(Context c, boolean v) {
        sp(c).edit().putBoolean("frosted", v).apply();
    }

    public static String aiChatJson(Context c) {
        return sp(c).getString("ai_chat_json", "");
    }

    public static void setAiChatJson(Context c, String v) {
        sp(c).edit().putString("ai_chat_json", v == null ? "" : v).apply();
    }

    public static int seenUpdateVersion(Context c) {
        return sp(c).getInt("seen_update_version", 0);
    }

    public static void setSeenUpdateVersion(Context c, int v) {
        sp(c).edit().putInt("seen_update_version", v).apply();
    }

    public static String noticeSeen(Context c) {
        return sp(c).getString("notice_seen", "");
    }

    public static long rootDlId(Context c, String key) {
        return sp(c).getLong("rdlid_" + Integer.toHexString(key == null ? 0 : key.hashCode()), -1L);
    }

    public static String rootDlFile(Context c, String key) {
        return sp(c).getString("rdlfile_" + Integer.toHexString(key == null ? 0 : key.hashCode()), "");
    }

    public static void putRootDl(Context c, String key, long id, String file) {
        sp(c).edit().putLong("rdlid_" + Integer.toHexString(key.hashCode()), id)
                .putString("rdlfile_" + Integer.toHexString(key.hashCode()), file == null ? "" : file).apply();
    }

    public static void clearRootDl(Context c, String key) {
        sp(c).edit().remove("rdlid_" + Integer.toHexString(key == null ? 0 : key.hashCode())).apply();
    }

    public static String rootFavJson(Context c) {
        return sp(c).getString("root_favs", "[]");
    }

    public static void setRootFavJson(Context c, String v) {
        sp(c).edit().putString("root_favs", v == null ? "[]" : v).apply();
    }

    public static void setNoticeSeen(Context c, String v) {
        sp(c).edit().putString("notice_seen", v == null ? "" : v).apply();
    }

    public static String safetyGet(Context c, String key) {
        return sp(c).getString("sf_" + Integer.toHexString(key.hashCode()), "");
    }

    public static void safetyPut(Context c, String key, String value) {
        sp(c).edit().putString("sf_" + Integer.toHexString(key.hashCode()),
                value == null ? "" : value).apply();
    }

    /** 开屏动画，默认开启。 */
    public static boolean splashOn(Context c) {
        return sp(c).getBoolean("splash_on", true);
    }

    public static void setSplashOn(Context c, boolean v) {
        sp(c).edit().putBoolean("splash_on", v).apply();
    }

    public static void setLight(Context c, boolean v) {
        setThemeMode(c, v ? 0 : 1);
    }

    private static SharedPreferences forOwn(Context c) {
        return sp(c);
    }

    public static int accentColor(Context c) {
        return sp(c).getInt("accent", 0xFF2F81F7);
    }

    public static void setAccentColor(Context c, int v) {
        sp(c).edit().putInt("accent", v).apply();
    }

    public static int glassAlpha(Context c) {
        return sp(c).getInt("glass_alpha", 70);
    }

    public static void setGlassAlpha(Context c, int v) {
        sp(c).edit().putInt("glass_alpha", v).apply();
    }

    public static int glassBorder(Context c) {
        return sp(c).getInt("glass_border", 55);
    }

    public static void setGlassBorder(Context c, int v) {
        sp(c).edit().putInt("glass_border", v).apply();
    }

    public static int liquidSpeed(Context c) {
        return sp(c).getInt("liquid_speed", 50);
    }

    public static void setLiquidSpeed(Context c, int v) {
        sp(c).edit().putInt("liquid_speed", v).apply();
    }

    public static int liquidStrength(Context c) {
        return sp(c).getInt("liquid_strength", 60);
    }

    public static void setLiquidStrength(Context c, int v) {
        sp(c).edit().putInt("liquid_strength", v).apply();
    }

    // ---- 排序 ----
    /** 0 相关度 1 下载量 */
    public static int sortMode(Context c) {
        return sp(c).getInt("sort_mode", 0);
    }

    public static void setSortMode(Context c, int v) {
        sp(c).edit().putInt("sort_mode", v).apply();
    }

    // ---- AI 翻译 ----
    public static boolean aiTranslate(Context c) {
        return sp(c).getBoolean("ai_translate", false);
    }

    public static void setAiTranslate(Context c, boolean v) {
        sp(c).edit().putBoolean("ai_translate", v).apply();
    }

    public static String deepseekKey(Context c) {
        SharedPreferences sp = sp(c);
        String raw = sp.getString("deepseek_key", "");
        String v = SecureStore.decrypt(c, raw);
        if (!raw.isEmpty() && !raw.startsWith(SecureStore.PREFIX) && !v.isEmpty()) {
            sp.edit().putString("deepseek_key", SecureStore.encrypt(c, v)).apply();
        }
        return v;
    }

    public static void setDeepseekKey(Context c, String v) {
        sp(c).edit().putString("deepseek_key", SecureStore.encrypt(c, v == null ? "" : v.trim())).apply();
    }

    public static String customAiBase(Context c) {
        return sp(c).getString("custom_ai_base", "");
    }

    public static void setCustomAiBase(Context c, String v) {
        sp(c).edit().putString("custom_ai_base", v == null ? "" : v.trim()).apply();
    }

    public static String customAiModel(Context c) {
        return sp(c).getString("custom_ai_model", "");
    }

    public static void setCustomAiModel(Context c, String v) {
        sp(c).edit().putString("custom_ai_model", v == null ? "" : v.trim()).apply();
    }

    public static String customAiKey(Context c) {
        String raw = sp(c).getString("custom_ai_key", "");
        String v = SecureStore.decrypt(c, raw);
        if (!raw.isEmpty() && !raw.startsWith(SecureStore.PREFIX) && !v.isEmpty()) {
            sp(c).edit().putString("custom_ai_key", SecureStore.encrypt(c, v)).apply();
        }
        return v;
    }

    public static void setCustomAiKey(Context c, String v) {
        sp(c).edit().putString("custom_ai_key",
                SecureStore.encrypt(c, v == null ? "" : v.trim())).apply();
    }

    public static String aiModel(Context c) {
        return sp(c).getString("ai_model", "openai/gpt-4o-mini");
    }

    public static void setAiModel(Context c, String v) {
        sp(c).edit().putString("ai_model", v).apply();
    }

    public static long aiTokens(Context c) {
        return sp(c).getLong("ai_tokens", 0);
    }

    public static double aiCost(Context c) {
        return Float.intBitsToFloat(sp(c).getInt("ai_cost_bits", 0));
    }

    public static void addAiUsage(Context c, long tokens, double cost) {
        sp(c).edit()
                .putLong("ai_tokens", aiTokens(c) + tokens)
                .putInt("ai_cost_bits", Float.floatToIntBits((float) (aiCost(c) + cost)))
                .apply();
    }

    // ---- 下载完成自动安装 ----
    public static boolean autoInstall(Context c) {
        return sp(c).getBoolean("auto_install", false);
    }

    public static void setAutoInstall(Context c, boolean v) {
        sp(c).edit().putBoolean("auto_install", v).apply();
    }

    // ---- 本地收藏 ----
    public static List<String> favList(Context c) {
        List<String> out = new ArrayList<String>();
        String s = sp(c).getString("favs", "");
        if (s.isEmpty()) return out;
        for (String line : s.split("\n")) {
            if (!line.trim().isEmpty()) out.add(line.trim());
        }
        return out;
    }

    public static boolean favHas(Context c, String full) {
        return favList(c).contains(full);
    }

    public static void favSetList(Context c, List<String> list) {
        StringBuilder sb = new StringBuilder();
        for (String f : list) {
            if (f == null || f.trim().isEmpty()) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(f.trim());
        }
        sp(c).edit().putString("favs", sb.toString()).apply();
    }

    public static String descGet(Context c, String full) {
        return sp(c).getString("ds_" + full, "");
    }

    public static void descPut(Context c, String full, String desc) {
        if (desc != null && !desc.isEmpty()) {
            sp(c).edit().putString("ds_" + full, desc).apply();
        }
    }

    public static boolean favToggle(Context c, String full) {
        List<String> list = favList(c);
        boolean add;
        if (list.contains(full)) {
            list.remove(full);
            add = false;
        } else {
            list.add(0, full);
            add = true;
        }
        StringBuilder sb = new StringBuilder();
        for (String f : list) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(f);
        }
        sp(c).edit().putString("favs", sb.toString()).apply();
        return add;
    }

    // ---- 推荐轮换 ----
    public static String lastBatch(Context c) {
        return sp(c).getString("last_batch", "");
    }

    public static void setLastBatch(Context c, String v) {
        sp(c).edit().putString("last_batch", v).apply();
    }

    public static long lastRotate(Context c) {
        return sp(c).getLong("last_rotate", 0);
    }

    public static void setLastRotate(Context c, long v) {
        sp(c).edit().putLong("last_rotate", v).apply();
    }

    // ---- 下载量缓存（一天） ----
    public static long dcGet(Context c, String full) {
        if (!rankToday().equals(sp(c).getString("dcd_" + full, ""))) return -1;
        return sp(c).getLong("dcv_" + full, -1);
    }

    public static void dcPut(Context c, String full, long v) {
        sp(c).edit().putString("dcd_" + full, rankToday()).putLong("dcv_" + full, v).apply();
    }

    // ---- release 缓存，24 小时 ----
    public static String cacheGet(Context c, String key) {
        long t = sp(c).getLong("t:" + key, 0);
        if (System.currentTimeMillis() - t > 86_400_000L) return null;
        return sp(c).getString("c:" + key, null);
    }

    public static void cachePut(Context c, String key, String json) {
        sp(c).edit().putString("c:" + key, json).putLong("t:" + key, System.currentTimeMillis()).apply();
    }

    // ---- 隐藏后台（Cloudflare Worker + D1） ----
    public static String backendUrl(Context c) {
        return sp(c).getString("backend_url", "");
    }
    public static void setBackendUrl(Context c, String v) {
        sp(c).edit().putString("backend_url", v == null ? "" : v.trim()).apply();
    }
    public static String adminToken(Context c) {
        String raw = sp(c).getString("backend_admin_token", "");
        String v = SecureStore.decrypt(c, raw);
        if (!raw.isEmpty() && !raw.startsWith(SecureStore.PREFIX) && !v.isEmpty()) {
            sp(c).edit().putString("backend_admin_token", SecureStore.encrypt(c, v)).apply();
        }
        return v;
    }
    public static void setAdminToken(Context c, String v) {
        sp(c).edit().putString("backend_admin_token",
                SecureStore.encrypt(c, v == null ? "" : v.trim())).apply();
    }
    public static String installId(Context c) {
        String v = sp(c).getString("backend_install_id", "");
        if (v.isEmpty()) {
            v = java.util.UUID.randomUUID().toString().replace("-", "");
            sp(c).edit().putString("backend_install_id", v).apply();
        }
        return v;
    }
    public static String userCode(Context c) { return sp(c).getString("backend_user_code", ""); }
    public static void setUserCode(Context c, String v) { sp(c).edit().putString("backend_user_code", v == null ? "" : v).apply(); }
    public static boolean userBanned(Context c) { return sp(c).getBoolean("backend_banned", false); }
    public static void setUserBanned(Context c, boolean v) { sp(c).edit().putBoolean("backend_banned", v).apply(); }
    public static String userPrivilege(Context c) { return sp(c).getString("backend_privilege", "normal"); }
    public static void setUserPrivilege(Context c, String v) {
        if (v == null || v.isEmpty()) v = "normal";
        sp(c).edit().putString("backend_privilege", v).apply();
    }
    public static String backendGithub(Context c) { return sp(c).getString("backend_github", ""); }
    public static void setBackendGithub(Context c, String v) {
        sp(c).edit().putString("backend_github", v == null ? "" : v).apply();
    }
    public static int userDaysOnline(Context c) { return sp(c).getInt("backend_days_online", 0); }
    public static void setUserDaysOnline(Context c, int v) { sp(c).edit().putInt("backend_days_online", v).apply(); }

    // ---- 联网统计（App 直接上报到免费计数器，默认开启） ----
    public static boolean statsRepoReported(Context c, String repo) {
        return sp(c).getString("stats_repos2", "").contains("[" + repo + "]");
    }

    public static void markStatsRepo(Context c, String repo) {
        String s = sp(c).getString("stats_repos2", "");
        if (!s.contains("[" + repo + "]")) {
            sp(c).edit().putString("stats_repos2", s + "[" + repo + "]").apply();
        }
    }

    /** 累计使用人数缓存（打开 App 时后台预取，进统计页秒开）。 */
    public static long statsUsers(Context c) {
        return sp(c).getLong("stats_users", -1);
    }

    public static long statsUsersTs(Context c) {
        return sp(c).getLong("stats_users_ts", 0);
    }

    public static void setStatsUsers(Context c, long v) {
        if (v < 0) return;
        sp(c).edit().putLong("stats_users", v)
                .putLong("stats_users_ts", System.currentTimeMillis()).apply();
    }

    public static boolean statsInstallReported(Context c) {
        return sp(c).getBoolean("stats_inst3", false);
    }

    public static void markStatsInstall(Context c) {
        sp(c).edit().putBoolean("stats_inst3", true).apply();
    }

    // ---- 搜索记录 ----
    static String histKey(String scope) {
        return (scope == null || scope.isEmpty() || "home".equals(scope))
                ? "search_hist" : "search_hist_" + scope;
    }

    public static java.util.List<String> searchHistory(Context c) {
        return searchHistory(c, "home");
    }

    public static java.util.List<String> searchHistory(Context c, String scope) {
        java.util.List<String> out = new java.util.ArrayList<String>();
        String s = sp(c).getString(histKey(scope), "");
        if (s.isEmpty()) return out;
        for (String line : s.split("\n")) {
            if (!line.trim().isEmpty()) out.add(line.trim());
        }
        return out;
    }

    public static void addSearchHistory(Context c, String q) {
        addSearchHistory(c, "home", q);
    }

    public static void addSearchHistory(Context c, String scope, String q) {
        q = q == null ? "" : q.trim();
        if (q.isEmpty()) return;
        java.util.List<String> list = searchHistory(c, scope);
        list.remove(q);
        list.add(0, q);
        while (list.size() > 12) list.remove(list.size() - 1);
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(s);
        }
        sp(c).edit().putString(histKey(scope), sb.toString()).apply();
    }

    public static void removeSearchHistory(Context c, String q) {
        removeSearchHistory(c, "home", q);
    }

    public static void removeSearchHistory(Context c, String scope, String q) {
        java.util.List<String> list = searchHistory(c, scope);
        list.remove(q == null ? "" : q.trim());
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(s);
        }
        sp(c).edit().putString(histKey(scope), sb.toString()).apply();
    }

    public static void clearSearchHistory(Context c) {
        clearSearchHistory(c, "home");
    }

    public static void clearSearchHistory(Context c, String scope) {
        sp(c).edit().remove(histKey(scope)).apply();
    }

    // ---- 星榜：一天一次 ----
    public static String rankToday() {
        return new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
                .format(new java.util.Date());
    }

    public static String rankGet(Context c) {
        if (!rankToday().equals(sp(c).getString("rank_date", ""))) return null;
        return sp(c).getString("rank_json", null);
    }

    public static void rankPut(Context c, String json) {
        sp(c).edit().putString("rank_date", rankToday()).putString("rank_json", json).apply();
    }

    // ---- 翻译缓存 ----
    public static String trGet(Context c, String k) {
        return sp(c).getString("tr_" + k, null);
    }

    public static void trPut(Context c, String k, String v) {
        sp(c).edit().putString("tr_" + k, v).apply();
    }

    // ---- releases 列表缓存，24 小时 ----
    public static String relsGet(Context c, String full) {
        long t = sp(c).getLong("rt2:" + full, 0);
        if (System.currentTimeMillis() - t > 86_400_000L) return null;
        return sp(c).getString("rc2:" + full, null);
    }

    public static void relsPut(Context c, String full, String json) {
        sp(c).edit().putString("rc2:" + full, json).putLong("rt2:" + full, System.currentTimeMillis()).apply();
    }

    // ---- 仓库星数缓存 ----
    public static long starGet(Context c, String full) {
        return sp(c).getLong("st_" + full, -1);
    }

    public static void starPut(Context c, String full, long v) {
        if (v >= 0) sp(c).edit().putLong("st_" + full, v).apply();
    }

    // ---- 榜单分页缓存（一天） ----
    public static String rankPageGet(Context c, String key) {
        if (!rankToday().equals(sp(c).getString("rd_" + key, ""))) return null;
        return sp(c).getString("rj_" + key, null);
    }

    public static void rankPagePut(Context c, String key, String json) {
        sp(c).edit().putString("rd_" + key, rankToday()).putString("rj_" + key, json).apply();
    }

    /** 清掉榜单分页缓存，用于下拉刷新时强制重新拉取。 */
    public static void clearRankCache(Context c) {
        android.content.SharedPreferences sp = sp(c);
        android.content.SharedPreferences.Editor ed = sp.edit();
        for (String k : sp.getAll().keySet()) {
            if (k.startsWith("rj_") || k.startsWith("rd_")) ed.remove(k);
        }
        ed.apply();
    }

    // ---- 精选仓库星标缓存（一天） ----
    public static String starsGet(Context c) {
        if (!rankToday().equals(sp(c).getString("sd", ""))) return null;
        return sp(c).getString("sj", null);
    }

    public static void starsPut(Context c, String json) {
        sp(c).edit().putString("sd", rankToday()).putString("sj", json).apply();
    }

    // ---- 下载记录: id -> 路径 ----
    public static void putDownload(Context c, long id, String name, String repo, String path, String version) {
        sp(c).edit()
                .putString("d_name_" + id, name)
                .putString("d_repo_" + id, repo)
                .putString("d_path_" + id, path)
                .putString("d_ver_" + id, version)
                .apply();
    }

    public static void putDownloadSize(Context c, long id, long size) {
        if (id > 0 && size > 0) sp(c).edit().putLong("d_size_" + id, size).apply();
    }

    public static long dlSize(Context c, long id) {
        return sp(c).getLong("d_size_" + id, 0L);
    }

    public static String dlPath(Context c, long id) {
        return sp(c).getString("d_path_" + id, null);
    }

    public static String dlRepo(Context c, long id) {
        return sp(c).getString("d_repo_" + id, null);
    }

    public static void putDownloadModule(Context c, long id, String json) {
        if (id > 0) sp(c).edit().putString("d_mod_" + id, json == null ? "" : json).apply();
    }

    public static String dlModule(Context c, long id) {
        return sp(c).getString("d_mod_" + id, null);
    }

    // ---- 已安装应用包名 -> GitHub 仓库映射（用于更新检测） ----
    public static void setPkgRepo(Context c, String pkg, String repo) {
        if (pkg == null || pkg.isEmpty() || repo == null || repo.isEmpty()) return;
        sp(c).edit().putString("pkgrepo_" + pkg, repo).apply();
    }

    public static java.util.Map<String, String> pkgRepos(Context c) {
        java.util.Map<String, String> out = new java.util.LinkedHashMap<String, String>();
        try {
            for (java.util.Map.Entry<String, ?> e : sp(c).getAll().entrySet()) {
                if (!e.getKey().startsWith("pkgrepo_")) continue;
                Object v = e.getValue();
                if (v instanceof String) out.put(e.getKey().substring(8), (String) v);
            }
        } catch (Exception ignore) {
        }
        return out;
    }

    // ---- 更新检测：跳过指定版本 / 单应用开关 ----
    public static String skipTag(Context c, String pkg) {
        return sp(c).getString("skiptag_" + pkg, "");
    }
    public static void setSkipTag(Context c, String pkg, String tag) {
        sp(c).edit().putString("skiptag_" + pkg, tag == null ? "" : tag).apply();
    }
    public static boolean checkEnabled(Context c, String pkg) {
        return sp(c).getBoolean("check_" + pkg, true);
    }
    public static void setCheckEnabled(Context c, String pkg, boolean on) {
        sp(c).edit().putBoolean("check_" + pkg, on).apply();
    }
    public static void setInstPkgs(Context c, java.util.List<String> pkgs) {
        StringBuilder sb = new StringBuilder();
        if (pkgs != null) for (String p : pkgs) {
            if (p == null || p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(p);
        }
        sp(c).edit().putString("inst_pkgs", sb.toString()).apply();
    }

    public static java.util.ArrayList<String> instPkgs(Context c) {
        java.util.ArrayList<String> out = new java.util.ArrayList<String>();
        String s = sp(c).getString("inst_pkgs", "");
        if (s != null && !s.isEmpty()) for (String p : s.split(",")) if (!p.isEmpty()) out.add(p);
        return out;
    }

    public static void instCacheSave(Context c, String json, long at) {
        sp(c).edit().putString("inst_cache_json", json == null ? "" : json)
                .putLong("inst_cache_at", at).apply();
    }

    public static String instCacheJson(Context c) {
        return sp(c).getString("inst_cache_json", "");
    }

    public static long instCacheAt(Context c) {
        return sp(c).getLong("inst_cache_at", 0L);
    }

    public static void instCacheClear(Context c) {
        sp(c).edit().remove("inst_cache_json").remove("inst_cache_at").apply();
    }

    public static boolean instAuto(Context c) {
        return sp(c).getBoolean("inst_auto", false);
    }

    public static void setInstAuto(Context c, boolean v) {
        sp(c).edit().putBoolean("inst_auto", v).apply();
    }

    public static boolean needInstRecheck(Context c) {
        return sp(c).getBoolean("inst_recheck", false);
    }

    public static void setNeedInstRecheck(Context c, boolean v) {
        sp(c).edit().putBoolean("inst_recheck", v).apply();
    }

    public static boolean notifAsked(Context c) {
        return sp(c).getBoolean("notif_asked", false);
    }
    public static void setNotifAsked(Context c, boolean v) {
        sp(c).edit().putBoolean("notif_asked", v).apply();
    }
    public static boolean amoled(Context c) {
        return sp(c).getBoolean("amoled_black", false);
    }
    public static void setAmoled(Context c, boolean v) {
        sp(c).edit().putBoolean("amoled_black", v).apply();
    }
    public static boolean onboarded(Context c) {
        return sp(c).getBoolean("onboarded", false);
    }
    public static void setOnboarded(Context c, boolean v) {
        sp(c).edit().putBoolean("onboarded", v).apply();
    }

    // ---- 已下载文件：按 资产名 索引 ----
    public static File apkFile(Context c, String assetName) {
        File dir = new File(c.getExternalFilesDir(null), "apk");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, safe(assetName));
    }

    public static String safe(String name) {
        return name.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    public static Uri uriFor(Context c, File f) {
        return new Uri.Builder().scheme("content").authority("cc.ghstore.files")
                .appendPath(f.getName()).build();
    }

    // ---- 每个页面独立的自定义背景（URI 来自系统文件选择器，持久化读取授权） ----
    public static String bgUri(Context c, String page) {
        if (page == null || page.isEmpty()) return "";
        return sp(c).getString("page_bg_uri_" + page, "");
    }
    public static void setBgUri(Context c, String page, String uri) {
        if (page == null || page.isEmpty()) return;
        sp(c).edit().putString("page_bg_uri_" + page, uri == null ? "" : uri).apply();
    }
    public static int cardTransparency(Context c) {
        return Math.max(0, Math.min(100, sp(c).getInt("card_transparency", 100)));
    }
    public static void setCardTransparency(Context c, int v) {
        sp(c).edit().putInt("card_transparency", Math.max(0, Math.min(100, v))).apply();
    }
    public static int cardBlur(Context c) {
        return Math.max(0, Math.min(25, sp(c).getInt("card_blur", 18)));
    }
    public static void setCardBlur(Context c, int v) {
        sp(c).edit().putInt("card_blur", Math.max(0, Math.min(25, v))).apply();
    }

    public static int bgTransparency(Context c, String page) {
        if (page == null || page.isEmpty()) return 0;
        return sp(c).getInt("page_bg_alpha_" + page, 0);
    }
    public static void setBgTransparency(Context c, String page, int transparency) {
        if (page == null || page.isEmpty()) return;
        sp(c).edit().putInt("page_bg_alpha_" + page,
                Math.max(0, Math.min(100, transparency))).apply();
    }
    /** 所有页面背景配置的稳定签名，用于主题同步和页面重建判断。 */
    public static String bgSig(Context c) {
        SharedPreferences s = sp(c);
        StringBuilder b = new StringBuilder();
        java.util.Map<String, ?> all = s.getAll();
        java.util.TreeSet<String> keys = new java.util.TreeSet<String>();
        for (String k : all.keySet()) if (k != null && k.startsWith("page_bg_")) keys.add(k);
        for (String k : keys) {
            Object v = all.get(k);
            b.append(k).append('=').append(String.valueOf(v)).append(';');
        }
        return b.toString();
    }

    // ---- 定向消息：记录已处理的最后一条消息，避免重复通知 ----
    public static long messageLastId(Context c) { return sp(c).getLong("message_last_id", 0); }
    public static void setMessageLastId(Context c, long v) { sp(c).edit().putLong("message_last_id", Math.max(0, v)).apply(); }
    public static long messageReadId(Context c) { return sp(c).getLong("message_read_id", 0); }
    public static void setMessageReadId(Context c, long v) { sp(c).edit().putLong("message_read_id", Math.max(0, v)).apply(); }
    public static int messageUnread(Context c) { return sp(c).getInt("message_unread", 0); }
    public static void setMessageUnread(Context c, int v) { sp(c).edit().putInt("message_unread", Math.max(0, v)).apply(); }
    public static long adminReplyReadId(Context c) { return sp(c).getLong("admin_reply_read_id", 0); }
    public static void setAdminReplyReadId(Context c, long v) { sp(c).edit().putLong("admin_reply_read_id", Math.max(0, v)).apply(); }
    public static long adminChatReadId(Context c, String code) {
        if (code == null || code.isEmpty()) return 0;
        return sp(c).getLong("admin_chat_read_" + code, 0);
    }
    public static void setAdminChatReadId(Context c, String code, long v) {
        if (code == null || code.isEmpty()) return;
        sp(c).edit().putLong("admin_chat_read_" + code, Math.max(0, v)).apply();
    }
    public static String messagePreview(Context c) { return sp(c).getString("message_preview", ""); }
    public static void setMessagePreview(Context c, String v) { sp(c).edit().putString("message_preview", v == null ? "" : v).apply(); }
}
