package cc.ghstore;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 后台扫描已安装的第三方应用：先做本地“有没有可能是 GitHub 项目”的快速筛选，
 * 只有可能命中的才联网匹配仓库 / 查最新版本，并并发执行优化速度。
 */
public class InstalledProjects {

    public static class App {
        public String pkg, label, installed, repo, latest, err, ownerHint, apkUrl, apkName;
        public boolean hasUpdate, matched;
        public String installedSig = "", latestVersion = "", latestDigest = "", verdict = "";
        public long installedVCode = 0, latestVCode = 0, latestSize = 0;
        public String apkPkg = "", apkSig = "", apkVersion = "";
        public long apkVCode = 0;
    }

    public interface Cb {
        void done(List<App> matched, int scanned, int candidates);
        /** 进度：已检测 done 个候选，共 total 个。 */
        void progress(int done, int total);
    }

    static final Map<String, String> KNOWN = new HashMap<String, String>();
    static {
        KNOWN.put("com.termux", "termux/termux-app");
        KNOWN.put("org.videolan.vlc", "videolan/vlc-android");
        KNOWN.put("org.fdroid.fdroid", "fdroid/fdroidclient");
        KNOWN.put("org.schabi.newpipe", "TeamNewPipe/NewPipe");
        KNOWN.put("com.topjohnwu.magisk", "topjohnwu/Magisk");
        KNOWN.put("com.keylesspalace.tusky", "tuskyapp/Tusky");
        KNOWN.put("com.nextcloud.client", "nextcloud/android");
        KNOWN.put("io.github.diareuse.jnotes", "diareuse/jnotes");
        KNOWN.put("li.songe.gkd", "gkd-kit/gkd");
        KNOWN.put("moe.shizuku.privileged.api", "RikkaApps/Shizuku");
        KNOWN.put("af.shizuku.plus.api", "RikkaApps/Shizuku");
        KNOWN.put("org.lsposed.manager", "LSPosed/LSPosed");
        KNOWN.put("me.weishu.kernelsu", "tiann/KernelSU");
    }

    static final String[] VENDOR = {
            "com.google.", "com.android.", "com.samsung.", "com.miui.", "com.xiaomi.",
            "com.huawei.", "com.honor.", "com.oppo.", "com.coloros.", "com.heytap.",
            "com.vivo.", "com.oneplus.", "com.tencent.", "com.alibaba.", "com.taobao.",
            "com.bytedance.", "com.ss.android.", "com.baidu.", "com.netease.", "com.sina.",
            "com.facebook.", "com.instagram.", "com.whatsapp.", "com.spotify.", "com.netflix.",
            "com.microsoft.", "com.amazon.", "com.ubercab.", "com.twitter.", "com.snapchat.",
            "com.paypal.", "com.linkedin.", "com.zhihu.", "com.quark.", "com.UCMobile.",
            "com.eg.android.AlipayGphone", "com.unionpay.", "com.icbc.", "com.chinamworld.",
            "com.autonavi.", "com.baidu.BaiduMap", "com.sankuai.", "com.dianping.",
            "cn.", "com.qiyi.", "com.youku.", "com.tencent.qqlive", "tv.danmaku.", "com.bilibili."
    };

    static final Set<String> GENERIC = new HashSet<String>();
    static {
        for (String s : new String[]{"app", "android", "mobile", "client", "free", "pro",
                "debug", "release", "beta", "open", "source", "test", "demo"}) GENERIC.add(s);
    }

    static final int MAX_SEARCH = 8;

    public static void scan(final Context ctx, final Cb cb) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    Net.token = Prefs.token(ctx);
                    ensureMappings(ctx);
                    PackageManager pm = ctx.getPackageManager();
                    Map<String, String> mapped = UpdateDb.repoMap(ctx);
                    List<PackageInfo> all;
                    try {
                        all = pm.getInstalledPackages(0);
                    } catch (Exception e) {
                        all = new ArrayList<PackageInfo>();
                    }
                    List<App> candidates = new ArrayList<App>();
                    List<String> searchQueries = new ArrayList<String>();
                    int scanned = 0;
                    for (PackageInfo pi : all) {
                        ApplicationInfo ai = pi.applicationInfo;
                        if (ai == null) continue;
                        boolean system = (ai.flags & (ApplicationInfo.FLAG_SYSTEM
                                | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
                        String pkg = pi.packageName;
                        if ("cc.ghstore".equals(pkg)) continue;
                        // 已知开源应用即使被 ROM 预装或没有桌面启动入口，也允许参与识别。
                        boolean knownPackage = KNOWN.containsKey(pkg)
                                || (pkg != null && pkg.toLowerCase(Locale.US).contains("shizuku"));
                        if (system && !knownPackage) continue;
                        if (!knownPackage) {
                            try {
                                if (pm.getLaunchIntentForPackage(pkg) == null) continue;
                            } catch (Exception ignore) {
                            }
                        }
                        scanned++;
                        App a = new App();
                        a.pkg = pkg;
                        try {
                            a.label = String.valueOf(ai.loadLabel(pm));
                        } catch (Exception ex) {
                            a.label = pkg;
                        }
                        a.installed = pi.versionName == null ? "" : pi.versionName;
                        String repo = knownRepo(pkg);
                        if (repo == null) repo = mapped.get(pkg);
                        if (repo != null) {
                            a.repo = repo;
                            a.matched = true;
                            candidates.add(a);
                            continue;
                        }
                        // 先做本地可能性判断：厂商/封闭包直接排除；其它只取少量进行搜索验证
                        if (isVendorBlocked(pkg)) continue;
                        if ("com.mobileticket".equalsIgnoreCase(pkg)
                                || (a.label != null && (a.label.contains("12306") || a.label.contains("铁路")))) continue;
                        String oh = ownerHint(pkg);
                        if (oh == null || oh.isEmpty()) continue; // 无法判断作者，直接排除
                        String q = guessQuery(a);
                        if (q == null) continue;
                        a.ownerHint = oh;
                        if (searchQueries.size() < MAX_SEARCH) {
                            searchQueries.add(q);
                            a.latest = q; // 暂存 query，稍后替换
                            candidates.add(a);
                        }
                    }
                    final int scannedFinal = scanned;
                    final int candSize = candidates.size();
                    final AtomicInteger pending = new AtomicInteger(candidates.size());
                    final List<App> matched = Collections.synchronizedList(new ArrayList<App>());
                    postProgress(cb, 0, candSize);
                    if (pending.get() == 0) {
                        postDone(cb, candidates, scannedFinal, candSize);
                        return;
                    }
                    final ExecutorService pool = Executors.newFixedThreadPool(8);
                    final java.util.concurrent.atomic.AtomicBoolean scanDone =
                            new java.util.concurrent.atomic.AtomicBoolean(false);
                    final java.util.Timer timer = new java.util.Timer(true);
                    timer.schedule(new java.util.TimerTask() {
                        public void run() {
                            if (scanDone.compareAndSet(false, true)) {
                                pool.shutdownNow();
                                postDone(cb, candidates, scannedFinal, candSize);
                            }
                        }
                    }, 40000);
                    for (final App a : candidates) {
                        pool.execute(new Runnable() {
                            public void run() {
                                try {
                                    String repo = a.repo;
                                    if (repo == null) {
                                        String q = a.latest;
                                        repo = searchRepo(ctx, q, a.ownerHint);
                                        a.latest = null;
                                        if (repo != null) {
                                            bindRepo(ctx, a.pkg, repo);
                                        }
                                    }
                                    if (repo != null && repo.indexOf('/') > 0) {
                                        a.repo = repo;
                                        a.matched = true;
                                        checkLatest(ctx, a, repo);
                                        validateReleaseMatch(a);
                                        if (a.matched) {
                                            UpdateDb.save(ctx, a);
                                            matched.add(a);
                                        }
                                    } else {
                                        a.err = "未找到对应项目";
                                    }
                                } catch (Exception ignore) {
                                } finally {
                                    int left = pending.decrementAndGet();
                                    postProgress(cb, candSize - left, candSize);
                                    if (left == 0 && scanDone.compareAndSet(false, true)) {
                                        timer.cancel();
                                        pool.shutdownNow();
                                        postDone(cb, candidates, scannedFinal, candSize);
                                    }
                                }
                            }
                        });
                    }
                } catch (Exception e) {
                    postProgress(cb, 0, 0);
                    postDone(cb, new ArrayList<App>(), 0, 0);
                }
            }
        }).start();
    }

    static void postProgress(final Cb cb, final int done, final int total) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            public void run() { cb.progress(done, total); }
        });
    }

    /** 只检测用户手动选中的应用（返回全部选中项，未匹配的也会显示“未找到对应项目”）。 */
    public static void scanSelected(final Context ctx, final List<String> pkgs, final Cb cb) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    Net.token = Prefs.token(ctx);
                    ensureMappings(ctx);
                    PackageManager pm = ctx.getPackageManager();
                    Map<String, String> mapped = UpdateDb.repoMap(ctx);
                    final List<App> list = new ArrayList<App>();
                    List<String> searchQueries = new ArrayList<String>();
                    int scanned = 0;
                    for (String pkg : pkgs) {
                        PackageInfo pi;
                        try {
                            pi = pm.getPackageInfo(pkg, 0);
                        } catch (Exception e) {
                            continue;
                        }
                        ApplicationInfo ai = pi.applicationInfo;
                        if (ai == null) continue;
                        scanned++;
                        App a = new App();
                        a.pkg = pkg;
                        try { a.label = String.valueOf(ai.loadLabel(pm)); } catch (Exception ex) { a.label = pkg; }
                        a.installed = pi.versionName == null ? "" : pi.versionName;
                        String repo = knownRepo(pkg);
                        if (repo == null) repo = mapped.get(pkg);
                        if (repo != null) {
                            a.repo = repo;
                            a.matched = true;
                        } else {
                            String oh = ownerHint(pkg);
                            String q = guessQuery(a);
                            if (oh != null && !oh.isEmpty() && q != null
                                    && searchQueries.size() < MAX_SEARCH) {
                                a.ownerHint = oh;
                                a.latest = q; // 暂存 query
                                searchQueries.add(q);
                            } else {
                                a.err = "未找到对应项目";
                            }
                        }
                        list.add(a);
                    }
                    final int scannedFinal = scanned;
                    final int total = list.size();
                    postProgress(cb, 0, total);
                    if (total == 0) {
                        postDone(cb, list, scannedFinal, 0);
                        return;
                    }
                    final AtomicInteger pending = new AtomicInteger(total);
                    final ExecutorService pool = Executors.newFixedThreadPool(8);
                    final java.util.concurrent.atomic.AtomicBoolean scanDone =
                            new java.util.concurrent.atomic.AtomicBoolean(false);
                    final java.util.Timer timer = new java.util.Timer(true);
                    timer.schedule(new java.util.TimerTask() {
                        public void run() {
                            if (scanDone.compareAndSet(false, true)) {
                                pool.shutdownNow();
                                postDone(cb, list, scannedFinal, total);
                            }
                        }
                    }, 40000);
                    for (final App a : list) {
                        pool.execute(new Runnable() {
                            public void run() {
                                try {
                                    if (a.matched && a.repo != null) {
                                        checkLatest(ctx, a, a.repo);
                                        validateReleaseMatch(a);
                                        if (a.matched) UpdateDb.save(ctx, a);
                                    } else if (a.latest != null) {
                                        String q = a.latest;
                                        a.latest = null;
                                        String repo = searchRepo(ctx, q, a.ownerHint);
                                        if (repo != null) {
                                            a.repo = repo;
                                            a.matched = true;
                                            bindRepo(ctx, a.pkg, repo);
                                            checkLatest(ctx, a, repo);
                                            validateReleaseMatch(a);
                                            if (a.matched) UpdateDb.save(ctx, a);
                                        } else {
                                            a.err = "未找到对应项目";
                                        }
                                    }
                                } catch (Exception ignore) {
                                } finally {
                                    int left = pending.decrementAndGet();
                                    postProgress(cb, total - left, total);
                                    if (left == 0 && scanDone.compareAndSet(false, true)) {
                                        timer.cancel();
                                        pool.shutdownNow();
                                        postDone(cb, list, scannedFinal, total);
                                    }
                                }
                            }
                        });
                    }
                } catch (Exception e) {
                    postProgress(cb, 0, 0);
                    postDone(cb, new ArrayList<App>(), 0, 0);
                }
            }
        }).start();
    }

    static void postDone(final Cb cb, final List<App> list, final int scanned, final int candidates) {
        try {
            Collections.sort(list, new Comparator<App>() {
                public int compare(App a, App b) {
                    if (a.hasUpdate != b.hasUpdate) return a.hasUpdate ? -1 : 1;
                    return (a.label == null ? "" : a.label).compareToIgnoreCase(b.label == null ? "" : b.label);
                }
            });
        } catch (Exception ignore) {
        }
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            public void run() { cb.done(list, scanned, candidates); }
        });
    }

    static void bindRepo(Context ctx, String pkg, String repo) {
        try {
            Prefs.setPkgRepo(ctx, pkg, repo);
            UpdateDb.setRepo(ctx, pkg, repo);
        } catch (Exception ignore) {
        }
    }

    static int apkScore(String name) {
        if (name == null) return 0;
        String low = name.toLowerCase(Locale.US);
        int score = 0;
        try {
            if (Build.SUPPORTED_ABIS != null) {
                for (String abi : Build.SUPPORTED_ABIS) {
                    if (abi != null && !abi.isEmpty() && low.contains(abi.toLowerCase(Locale.US))) {
                        score += 100;
                        break;
                    }
                }
            }
        } catch (Exception ignore) {
        }
        if (low.contains("arm64") || low.contains("aarch64")) score += 60;
        if (low.contains("armeabi")) score += 40;
        if (low.contains("universal")) score += 25;
        if (low.contains("x86") || low.contains("x64")) {
            boolean arm = false;
            try {
                for (String abi : Build.SUPPORTED_ABIS) if (abi != null && abi.contains("arm")) arm = true;
            } catch (Exception ignore) {
            }
            if (arm) score -= 80;
        }
        return score;
    }

    static void checkLatest(Context ctx, App a, String repo) {
        try {
            // 与 Komi 类似：取最近 Release 窗口，选最新一个稳定版且带 APK 的 Release
            JSONArray rels;
            try {
                rels = new JSONArray(Net.api("/repos/" + repo + "/releases?per_page=5"));
            } catch (Exception e1) {
                // 仓库改名/转移后旧地址可能失效：尝试通过 /repos/{old} 跟随重定向拿到新 full_name
                try {
                    JSONObject ro = new JSONObject(Net.api("/repos/" + repo));
                    String canonical = ro.optString("full_name", "");
                    if (!canonical.isEmpty() && !canonical.equalsIgnoreCase(repo)) {
                        bindRepo(ctx, a.pkg, canonical);
                        a.repo = canonical;
                        repo = canonical;
                        rels = new JSONArray(Net.api("/repos/" + canonical + "/releases?per_page=5"));
                    } else {
                        throw e1;
                    }
                } catch (Exception e2) {
                    throw e1;
                }
            }
            JSONObject chosen = null;
            JSONObject picked = null;
            for (int i = 0; i < rels.length(); i++) {
                JSONObject rel = rels.optJSONObject(i);
                if (rel == null || rel.optBoolean("draft", false) || rel.optBoolean("prerelease", false)) continue;
                JSONArray assets = rel.optJSONArray("assets");
                if (assets == null) continue;
                JSONObject best = null;
                long bestSize = 0;
                int bestScore = Integer.MIN_VALUE;
                for (int j = 0; j < assets.length(); j++) {
                    JSONObject asset = assets.optJSONObject(j);
                    if (asset == null) continue;
                    String name = asset.optString("name", "");
                    if (!name.toLowerCase(Locale.US).endsWith(".apk")) continue;
                    String u = asset.optString("browser_download_url", "");
                    if (u.isEmpty()) continue;
                    int sc = apkScore(name);
                    long sz = asset.optLong("size", 0);
                    if (best == null || sc > bestScore || (sc == bestScore && sz > 0 && (bestSize <= 0 || sz < bestSize))) {
                        best = asset; bestScore = sc; bestSize = sz;
                    }
                }
                if (best != null) {
                    chosen = rel;
                    picked = best;
                    break;
                }
            }
            if (chosen == null || picked == null) {
                // 最近窗口内没有带 APK 的稳定版本：判定为没有更新
                a.hasUpdate = false;
                a.err = null;
                a.verdict = "UP_TO_DATE";
                return;
            }
            String tag = chosen.optString("tag_name", "");
            a.latest = tag;
            a.latestVersion = tag;
            if (tag == null || tag.isEmpty()) {
                a.err = "没有版本信息";
                a.verdict = "UNKNOWN";
                return;
            }
            if (!UpdateDb.checkEnabled(ctx, a.pkg)) {
                a.hasUpdate = false;
                a.err = null;
                a.verdict = "UP_TO_DATE";
                return;
            }
            if (tag.equals(UpdateDb.skipTag(ctx, a.pkg))) {
                a.hasUpdate = false;
                a.err = null;
                a.verdict = "UP_TO_DATE";
                return;
            }
            String apkUrl = picked.optString("browser_download_url", "");
            String apkName = picked.optString("name", "");
            String apkDigest = picked.optString("digest", "");
            a.apkUrl = apkUrl;
            a.apkName = apkName;
            a.latestDigest = apkDigest;
            a.latestSize = picked.optLong("size", 0);

            // 先做版本号快速预判：tag 明显不高于当前版本时无需下载 APK
            String ln = UpdateChecker.norm(tag);
            String iv = UpdateChecker.norm(a.installed);
            boolean tagNumeric = ln.length() > 0 && Character.isDigit(ln.charAt(0));
            boolean instNumeric = iv.length() > 0 && Character.isDigit(iv.charAt(0));
            if (tagNumeric && instNumeric) {
                int vc = UpdateChecker.cmp(ln, iv);
                if (vc < 0) {
                    a.hasUpdate = false;
                    a.err = null;
                    a.verdict = "UP_TO_DATE";
                    return;
                }
                if (vc == 0) {
                    // 同一 tag 可能是 nightly 重新发布：只有资产摘要变化时才需要重新解析 APK
                    UpdateDb.Rec old = UpdateDb.get(ctx, a.pkg);
                    if (old != null && tag.equals(old.latestTag)
                            && (apkDigest == null ? "" : apkDigest).equals(old.latestDigest)
                            && "UP_TO_DATE".equals(old.verdict)) {
                        a.hasUpdate = false;
                        a.err = null;
                        a.verdict = "UP_TO_DATE";
                        return;
                    }
                }
            }

            // 获取已安装应用的包名 / 签名 / versionCode
            ApkVerifier.Info inst;
            try {
                inst = ApkVerifier.installed(ctx, a.pkg);
            } catch (Exception e) {
                a.err = "读取已安装应用失败";
                a.verdict = "UNKNOWN";
                return;
            }
            if (inst == null || inst.sig == null || inst.sig.isEmpty()) {
                a.err = "无法读取应用签名";
                a.verdict = "UNKNOWN";
                return;
            }
            a.installedSig = inst.sig;
            a.installedVCode = inst.versionCode;

            // 同一 Release + 同一资产摘要 + 已安装版本未变：直接复用上次结论，避免重复下载 APK
            UpdateDb.Rec old = UpdateDb.get(ctx, a.pkg);
            if (old != null && tag.equals(old.latestTag)
                    && (apkDigest == null ? "" : apkDigest).equals(old.latestDigest)
                    && ("UP_TO_DATE".equals(old.verdict) || "UPDATE_AVAILABLE".equals(old.verdict))
                    && old.installedVCode == inst.versionCode
                    && old.installedSig != null && !old.installedSig.isEmpty()
                    && old.installedSig.equalsIgnoreCase(inst.sig)) {
                a.latestVersion = tag;
                a.latestVCode = old.latestVCode;
                a.apkPkg = old.apkPkg;
                a.apkSig = old.apkSig;
                a.apkVersion = old.apkVersion;
                a.apkVCode = old.apkVCode;
                a.hasUpdate = "UPDATE_AVAILABLE".equals(old.verdict);
                a.err = null;
                a.verdict = old.verdict;
                return;
            }

            // 解析最新 Release 的 APK 信息（按 tag 缓存，避免重复下载）
            ApkVerifier.Info rem = ApkVerifier.cached(ctx, repo, tag, apkDigest);
            if (rem == null) {
                File f = null;
                try {
                    f = ApkVerifier.download(ctx, apkUrl);
                    if (f != null) {
                        if (apkDigest != null && apkDigest.startsWith("sha256:")) {
                            String got = ApkVerifier.sha256File(f);
                            String want = apkDigest.substring("sha256:".length());
                            if (!got.isEmpty() && !got.equalsIgnoreCase(want)) {
                                a.err = "安装包摘要不一致";
                                a.hasUpdate = false;
                                a.verdict = "UNKNOWN";
                                f.delete();
                                return;
                            }
                        }
                        rem = ApkVerifier.archive(ctx, f);
                    }
                    if (rem != null && rem.pkg != null && !rem.pkg.isEmpty()) {
                        ApkVerifier.cache(ctx, repo, tag, apkDigest, rem);
                    }
                } catch (Exception ignore) {
                } finally {
                    try { if (f != null) f.delete(); } catch (Exception ignore) {}
                }
            }
            if (rem == null || rem.pkg == null || rem.pkg.isEmpty()) {
                a.err = "安装包解析失败";
                a.hasUpdate = false;
                a.verdict = "UNKNOWN";
                return;
            }
            a.apkPkg = rem.pkg;
            a.apkSig = rem.sig;
            a.latestVCode = rem.versionCode;
            a.apkVersion = rem.versionName;
            a.apkVCode = rem.versionCode;
            if (!a.pkg.equals(rem.pkg)) {
                a.err = "安装包与已安装应用不匹配";
                a.hasUpdate = false;
                a.verdict = "UNKNOWN";
                return;
            }
            if (rem.sig == null || rem.sig.isEmpty() || !inst.sig.equalsIgnoreCase(rem.sig)) {
                a.err = "签名与已安装应用不一致";
                a.hasUpdate = false;
                a.verdict = "UNKNOWN";
                return;
            }
            boolean newer;
            if (rem.versionCode > 0 && inst.versionCode > 0) {
                newer = rem.versionCode > inst.versionCode;
            } else if (rem.versionName != null && !rem.versionName.isEmpty() && instNumeric) {
                newer = UpdateChecker.cmp(UpdateChecker.norm(rem.versionName), iv) > 0;
            } else {
                newer = false;
            }
            a.hasUpdate = newer;
            a.verdict = newer ? "UPDATE_AVAILABLE" : "UP_TO_DATE";
            if (!newer) a.err = null;
        } catch (Exception e) {
            a.err = e.getMessage() == null ? "检测失败" : e.getMessage();
            a.verdict = "UNKNOWN";
        }
    }

    static String knownRepo(String pkg) {
        if (pkg != null && pkg.toLowerCase(Locale.US).contains("shizuku")) return "RikkaApps/Shizuku";
        String r = KNOWN.get(pkg);
        if (r != null) return r;
        if (pkg.startsWith("com.github.") || pkg.startsWith("io.github.")) {
            String[] parts = pkg.split("\\.");
            if (parts.length >= 4 && parts[2].length() > 0 && parts[3].length() > 0) {
                return parts[2] + "/" + parts[3];
            }
        }
        return null;
    }

    static boolean isVendorBlocked(String pkg) {
        for (String v : VENDOR) {
            if (pkg.startsWith(v)) return true;
        }
        return false;
    }

    static String guessQuery(App a) {
        String[] parts = a.pkg.split("\\.");
        String last = parts.length > 0 ? parts[parts.length - 1] : "";
        String label = a.label == null ? "" : a.label.trim();
        String q = null;
        if (last.length() >= 4 && last.matches("[A-Za-z][A-Za-z0-9_-]+")
                && !GENERIC.contains(last.toLowerCase(Locale.US))) {
            q = last;
        } else if (label.matches("[A-Za-z0-9 ._-]+") && label.length() >= 3) {
            q = label;
        }
        if (q == null) return null;
        q = q.replaceAll("[^A-Za-z0-9 _-]", " ").trim();
        return q.length() >= 3 ? q : null;
    }

    /** 从包名推测作者/组织名，用于校验搜到的 GitHub 仓库作者是否一致。 */
    static String ownerHint(String pkg) {
        if (pkg == null) return "";
        String[] p = pkg.split("\\.");
        if (p.length >= 4 && (p[0].equals("com") || p[0].equals("io")) && p[1].equals("github")) {
            return p[2];
        }
        if (p.length >= 3) {
            if (p[0].equals("com") || p[0].equals("org") || p[0].equals("io")
                    || p[0].equals("net") || p[0].equals("me") || p[0].equals("dev")) {
                if (p[1].equals("github") && p.length >= 4) return p[2];
                return p[1];
            }
        }
        return "";
    }

    /** 搜索/绑定得到的仓库如果没有可下载 APK Release，就不应当被当作已识别项目。 */
    static void validateReleaseMatch(App a) {
        if (a == null || !a.matched) return;
        if ((a.apkName == null || a.apkName.isEmpty())
                && "UP_TO_DATE".equals(a.verdict)) {
            a.matched = false;
            a.repo = null;
            a.err = "未找到对应项目";
        }
    }

    static String searchRepo(Context ctx, String q, String ownerHint) {
        if (q == null || q.length() < 3) return null;
        try {
            String url = "/search/repositories?q=" + URLEncoder.encode(q + " in:name fork:false", "UTF-8")
                    + "&per_page=5";
            JSONObject o = new JSONObject(Net.api(url));
            JSONArray arr = o.optJSONArray("items");
            if (arr == null) return null;
            String qn = q.replace(" ", "").toLowerCase(Locale.US);
            String oh = ownerHint == null ? "" : ownerHint.toLowerCase(Locale.US);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject r = arr.getJSONObject(i);
                String full = r.optString("full_name", "");
                int slash = full.indexOf('/');
                if (slash <= 0) continue;
                String owner = full.substring(0, slash);
                String nm = full.substring(slash + 1).toLowerCase(Locale.US);
                boolean hit = nm.equals(qn) || nm.startsWith(qn) || (qn.length() >= 5 && qn.startsWith(nm));
                if (!hit) continue;
                // 作者名一致性：仓库 owner 必须与包名推测的作者匹配
                JSONObject oo = r.optJSONObject("owner");
                String login = oo != null ? oo.optString("login", owner) : owner;
                String ll = login.toLowerCase(Locale.US);
                boolean authorOk = oh.isEmpty() || ll.equals(oh) || ll.contains(oh) || oh.contains(ll);
                if (authorOk) return full;
            }
        } catch (Exception ignore) {
        }
        return null;
    }

    static void ensureMappings(Context ctx) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences("ghstore", Context.MODE_PRIVATE);
            Set<String> ids = new HashSet<String>();
            for (String k : sp.getAll().keySet()) {
                if (k.startsWith("d_repo_")) ids.add(k.substring("d_repo_".length()));
            }
            PackageManager pm = ctx.getPackageManager();
            for (String id : ids) {
                String repo = sp.getString("d_repo_" + id, "");
                String name = sp.getString("d_name_" + id, "");
                if (repo == null || repo.isEmpty() || name == null) continue;
                if (!name.toLowerCase().endsWith(".apk")) continue;
                File f = Prefs.apkFile(ctx, name);
                if (!f.exists() || f.length() <= 0) continue;
                try {
                    PackageInfo api = pm.getPackageArchiveInfo(f.getAbsolutePath(), 0);
                    if (api != null && api.packageName != null) {
                        bindRepo(ctx, api.packageName, repo);
                    }
                } catch (Exception ignore) {
                }
            }
        } catch (Exception ignore) {
        }
    }
}
