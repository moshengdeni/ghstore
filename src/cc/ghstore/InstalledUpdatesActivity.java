package cc.ghstore;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.UnsupportedEncodingException;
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

/**
 * 已安装项目识别与更新检测：扫描手机里已安装的第三方应用，自动匹配 GitHub 仓库并比对最新 Release。
 * 匹配顺序：本应用下载记录映射 → 内置常见开源应用表 → GitHub 搜索（限流保护）。
 */
public class InstalledUpdatesActivity extends Activity {

    static final Map<String, String> KNOWN = new HashMap<String, String>();
    static {
        KNOWN.put("cc.ghstore", "moshengdeni/ghstore");
        KNOWN.put("com.termux", "termux/termux-app");
        KNOWN.put("org.videolan.vlc", "videolan/vlc-android");
        KNOWN.put("org.fdroid.fdroid", "fdroid/fdroidclient");
        KNOWN.put("org.schabi.newpipe", "TeamNewPipe/NewPipe");
        KNOWN.put("com.topjohnwu.magisk", "topjohnwu/Magisk");
        KNOWN.put("com.keylesspalace.tusky", "tuskyapp/Tusky");
        KNOWN.put("com.nextcloud.client", "nextcloud/android");
        KNOWN.put("com.keylesspalace.tusky.posts", "tuskyapp/Tusky");
        KNOWN.put("io.github.diareuse.jnotes", "diareuse/jnotes");
    }

    Palette p;
    int BG, CARD, LINE, TXT, SUB, DIM, ACC, ONACC, OK, WARN, ERR;
    LinearLayout listBox;
    TextView subtitle;
    ScrollView sv;
    final Handler ui = new Handler(Looper.getMainLooper());
    final ExecutorService pool = Executors.newFixedThreadPool(3);
    int gen = 0;
    boolean loading = false;
    static final int MAX_SEARCH = 6;

    static class AppItem {
        String pkg, repo, label, installed, query;
        LinearLayout card;
        TextView status, action, source;
        boolean matched;
    }

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp < 12 ? 12 : sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, android.graphics.Typeface.BOLD);
        return t;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = Palette.of(this);
        BG = p.bg; CARD = p.card; LINE = p.line; TXT = p.text; SUB = p.sub;
        DIM = p.dim; ACC = p.accent; ONACC = p.onAccent; OK = p.ok; WARN = p.warn; ERR = p.err;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Glass.bg(this));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(12), dp(10), dp(14), dp(6));
        TextView back = tv("‹", 26, TXT, false);
        back.setPadding(dp(6), 0, dp(8), dp(2));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        top.addView(back);
        top.addView(tv("检测项目更新", 18, TXT, true), new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView refresh = tv("刷新", 13, ACC, true);
        refresh.setPadding(dp(10), dp(6), dp(6), dp(6));
        refresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { reload(); }
        });
        PressFx.attach(refresh);
        top.addView(refresh);
        root.addView(top);

        subtitle = tv("", 12, DIM, false);
        subtitle.setPadding(dp(16), 0, dp(16), dp(8));
        root.addView(subtitle);

        sv = new NoScrollView(this);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(16), dp(4), dp(16), dp(32));
        sv.addView(listBox, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        Bars.full(this, root);
        Bars.applyIconFlags(this);
        reload();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ui.removeCallbacksAndMessages(null);
        pool.shutdownNow();
    }

    /** 将本应用下载过的 APK 解析出包名，保存「包名 -> 仓库」映射。 */
    void ensureMappings() {
        try {
            SharedPreferences sp = getSharedPreferences("ghstore", MODE_PRIVATE);
            Set<String> ids = new HashSet<String>();
            for (String k : sp.getAll().keySet()) {
                if (k.startsWith("d_repo_")) ids.add(k.substring("d_repo_".length()));
            }
            PackageManager pm = getPackageManager();
            for (String id : ids) {
                String repo = sp.getString("d_repo_" + id, "");
                String name = sp.getString("d_name_" + id, "");
                if (repo == null || repo.isEmpty() || name == null) continue;
                if (!name.toLowerCase().endsWith(".apk")) continue;
                File f = Prefs.apkFile(this, name);
                if (!f.exists() || f.length() <= 0) continue;
                try {
                    PackageInfo api = pm.getPackageArchiveInfo(f.getAbsolutePath(), 0);
                    if (api != null && api.packageName != null) {
                        Prefs.setPkgRepo(this, api.packageName, repo);
                    }
                } catch (Exception ignore) {
                }
            }
        } catch (Exception ignore) {
        }
    }

    String knownRepo(String pkg) {
        if (pkg == null) return null;
        String r = KNOWN.get(pkg);
        if (r != null) return r;
        // 常见包名前缀 com.github.owner.repo / io.github.owner.repo
        if (pkg.startsWith("com.github.") || pkg.startsWith("io.github.")) {
            String[] parts = pkg.split("\\.");
            if (parts.length >= 4) {
                String owner = parts[2], repo = parts[3];
                if (owner.length() > 0 && repo.length() > 0) return owner + "/" + repo;
            }
        }
        return null;
    }

    String guessQuery(AppItem it) {
        String label = it.label == null ? "" : it.label.trim();
        // 优先用包名最后一段英文标识，其次用纯英文标签
        String[] parts = it.pkg.split("\\.");
        String last = parts.length > 0 ? parts[parts.length - 1] : "";
        String generic = "app,android,mobile,client,free,pro,debug,release,beta,open,source";
        if (last.length() >= 4 && last.matches("[A-Za-z0-9_-]+")
                && !generic.contains("," + last.toLowerCase(Locale.US) + ",")) return last;
        if (label.matches("[A-Za-z0-9 ._-]+") && label.length() >= 3) return label;
        return last;
    }

    String searchRepo(AppItem it) {
        String q = it.query;
        if (q == null || q.length() < 3) return null;
        try {
            String url = "/search/repositories?q=" + URLEncoder.encode(q + " in:name fork:false", "UTF-8")
                    + "&per_page=5";
            JSONObject o = new JSONObject(Net.api(url));
            JSONArray arr = o.optJSONArray("items");
            String qn = q.replace(" ", "").toLowerCase(Locale.US);
            if (arr == null) return null;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject r = arr.getJSONObject(i);
                String full = r.optString("full_name", "");
                int slash = full.indexOf('/');
                if (slash <= 0) continue;
                String nm = full.substring(slash + 1).toLowerCase(Locale.US);
                boolean hit = nm.equals(qn) || nm.startsWith(qn) || (qn.length() >= 5 && qn.startsWith(nm));
                if (hit) return full;
            }
        } catch (Exception ignore) {
        }
        return null;
    }

    void reload() {
        if (loading) return;
        loading = true;
        gen++;
        final int myGen = gen;
        listBox.removeAllViews();
        subtitle.setText("正在识别手机里的应用…");
        ensureMappings();
        final Map<String, String> mapped = Prefs.pkgRepos(this);
        final PackageManager pm = getPackageManager();
        List<PackageInfo> all;
        try {
            all = pm.getInstalledPackages(0);
        } catch (Exception e) {
            all = new ArrayList<PackageInfo>();
        }
        final List<AppItem> items = new ArrayList<AppItem>();
        for (PackageInfo pi : all) {
            ApplicationInfo ai = pi.applicationInfo;
            if (ai == null) continue;
            // 只列出用户自己安装的第三方应用
            boolean system = (ai.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
            if (system) continue;
            String pkg = pi.packageName;
            if ("cc.ghstore".equals(pkg)) continue;
            try {
                if (pm.getLaunchIntentForPackage(pkg) == null) continue;
            } catch (Exception ignore) {
            }
            AppItem it = new AppItem();
            it.pkg = pkg;
            try {
                it.label = String.valueOf(ai.loadLabel(pm));
            } catch (Exception ex) {
                it.label = pkg;
            }
            it.installed = pi.versionName == null ? "" : pi.versionName;
            it.query = guessQuery(it);
            it.repo = mapped.get(pkg);
            if (it.repo == null) it.repo = knownRepo(pkg);
            items.add(it);
        }
        try {
            Collections.sort(items, new Comparator<AppItem>() {
                public int compare(AppItem a, AppItem b) {
                    return a.label.compareToIgnoreCase(b.label);
                }
            });
        } catch (Exception ignore) {
        }
        if (items.size() > 80) items.subList(80, items.size()).clear();
        if (items.isEmpty()) {
            loading = false;
            subtitle.setText("没有发现可识别的第三方已安装应用。");
            return;
        }
        subtitle.setText("识别到 " + items.size() + " 个第三方应用，正在联网匹配 GitHub 项目…");
        final int[] pending = {items.size()};
        final int[] searchQuota = {MAX_SEARCH};
        for (final AppItem it : items) {
            buildCard(it);
            pool.execute(new Runnable() {
                public void run() {
                    String repo = it.repo;
                    String err = null;
                    if (repo == null) {
                        synchronized (searchQuota) {
                            if (searchQuota[0] > 0) {
                                searchQuota[0]--;
                                repo = searchRepo(it);
                            }
                        }
                    }
                    if (repo != null && repo.indexOf('/') > 0) {
                        Prefs.setPkgRepo(InstalledUpdatesActivity.this, it.pkg, repo);
                    }
                    String latest = null;
                    if (repo != null && repo.indexOf('/') > 0) {
                        try {
                            JSONObject o = new JSONObject(Net.api("/repos/" + repo + "/releases/latest"));
                            latest = o.optString("tag_name", "");
                            if (latest.isEmpty()) err = "没有版本号";
                        } catch (Exception e) {
                            err = e.getMessage() == null ? "检测失败" : e.getMessage();
                        }
                    }
                    final String fr = repo, fl = latest, fe = err;
                    ui.post(new Runnable() {
                        public void run() {
                            if (myGen != gen || isFinishing()) return;
                            applyResult(it, fr, fl, fe);
                            pending[0]--;
                            if (pending[0] <= 0) {
                                loading = false;
                                subtitle.setText("共 " + items.size() + " 个已安装应用 · 识别完成（已匹配的会显示项目）");
                            }
                        }
                    });
                }
            });
        }
    }

    void buildCard(final AppItem it) {
        it.card = new LinearLayout(this);
        it.card.setOrientation(LinearLayout.VERTICAL);
        it.card.setPadding(dp(16), dp(12), dp(16), dp(12));
        it.card.setBackground(Glass.make(this, CARD, LINE, 18, true));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        listBox.addView(it.card, lp);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(this);
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(it.pkg, 0);
            if (pi != null && pi.applicationInfo != null) {
                icon.setImageDrawable(pi.applicationInfo.loadIcon(getPackageManager()));
            }
        } catch (Exception ignore) {
        }
        head.addView(icon, new LinearLayout.LayoutParams(dp(Design.SIZE_40), dp(Design.SIZE_40)));
        TextView title = tv(it.label, 15, TXT, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(10);
        head.addView(title, tlp);
        it.status = tv("识别中…", 12, SUB, false);
        head.addView(it.status);
        it.card.addView(head);

        TextView meta = tv("包名 " + it.pkg + "  ·  已安装 "
                + (it.installed.isEmpty() ? "未知" : "v" + it.installed), 12, DIM, false);
        meta.setPadding(0, dp(6), 0, 0);
        meta.setSingleLine(true);
        meta.setEllipsize(TextUtils.TruncateAt.END);
        it.card.addView(meta);
        it.source = tv("正在匹配对应的 GitHub 项目…", 12, SUB, false);
        it.source.setPadding(0, dp(3), 0, 0);
        it.card.addView(it.source);

        it.action = tv("搜索 GitHub", 12, ACC, true);
        it.action.setPadding(dp(14), dp(7), dp(14), dp(7));
        it.action.setBackground(Glass.make(this, Glass.wash(ACC), 0, 16, false));
        it.action.setVisibility(View.GONE);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dp(8);
        alp.gravity = Gravity.END;
        it.card.addView(it.action, alp);
        PressFx.attach(it.action);
        it.action.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openFor(it); }
        });
        it.card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openFor(it); }
        });
    }

    void openFor(AppItem it) {
        if (it.matched && it.repo != null && it.repo.indexOf('/') > 0) {
            Nav.enterForward = true;
            Nav.pendingEnterDir = 1;
            Intent i = new Intent(this, DetailActivity.class);
            i.putExtra("repo", it.repo);
            startActivity(i);
            overridePendingTransition(0, 0);
        } else {
            try {
                String q = URLEncoder.encode(it.label + " android", "UTF-8");
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/search?q=" + q + "&type=repositories")));
            } catch (Exception ignore) {
            }
        }
    }

    void applyResult(AppItem it, String repo, String latest, String err) {
        if (repo == null || repo.indexOf('/') <= 0) {
            it.matched = false;
            it.status.setText("未找到对应项目");
            it.status.setTextColor(DIM);
            it.source.setText("未自动识别到 GitHub 项目，可以点右侧搜索 GitHub");
            it.action.setText("搜索 GitHub");
            it.action.setVisibility(View.VISIBLE);
            return;
        }
        it.matched = true;
        it.repo = repo;
        it.source.setText("对应项目  " + repo);
        if (err != null) {
            it.status.setText("无更新");
            it.status.setTextColor(SUB);
            it.action.setText("查看项目");
            it.action.setVisibility(View.VISIBLE);
            return;
        }
        String ln = UpdateChecker.norm(latest);
        String iv = UpdateChecker.norm(it.installed);
        boolean numeric = ln.length() > 0 && Character.isDigit(ln.charAt(0));
        if (!numeric) {
            it.status.setText("最新 " + latest);
            it.status.setTextColor(SUB);
            it.action.setText("查看项目");
            it.action.setVisibility(View.VISIBLE);
            return;
        }
        int c = UpdateChecker.cmp(ln, iv);
        if (c > 0) {
            it.status.setText("有更新！");
            it.status.setTextColor(ACC);
            it.action.setText("去更新");
        } else {
            it.status.setText("无更新");
            it.status.setTextColor(OK);
            it.action.setText("查看项目");
        }
        it.action.setVisibility(View.VISIBLE);
    }
}
