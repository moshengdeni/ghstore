package cc.ghstore;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Intent;
import android.database.Cursor;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.text.InputType;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Root 模块页：结构与交互按项目主页复刻，数据源为 ShizuSU / RootAtlas。 */
public class RootModuleActivity extends Activity {
    static final String[] SRC_NAMES = {"LSPosed", "Magisk"};
    static final String[] SRC_URLS = {
            "https://raw.githubusercontent.com/cesaryuan/LSPosed-Modules-F-Droid/main/fdroid/repo/index-v1.json",
            "https://qianyumeng0228.github.io/ShizuSU-Modules/modules.json"
    };
    static final String[][] SRC_MIRRORS = {
            {
                    SRC_URLS[0],
                    "https://cdn.jsdelivr.net/gh/cesaryuan/LSPosed-Modules-F-Droid@main/fdroid/repo/index-v1.json",
                    "https://gh-proxy.com/" + SRC_URLS[0]
            },
            {
                    SRC_URLS[1],
                    "https://raw.githubusercontent.com/qianyumeng0228/ShizuSU-Modules/main/modules.json",
                    "https://cdn.jsdelivr.net/gh/qianyumeng0228/ShizuSU-Modules@main/modules.json"
            }
    };

    /** 多个镜像并行下载索引，取最快返回的一份。fresh=true 时带时间戳绕过 CDN 缓存。 */
    static String fetchSource(int source) throws Exception {
        return fetchSource(source, false);
    }

    static String fetchSource(int source, boolean fresh) throws Exception {
        String[] base = SRC_MIRRORS[source];
        String[] urls;
        if (fresh) {
            // 先拿仓库最新提交 SHA，再按 SHA 拉索引，彻底绕过 main 分支/CDN 旧缓存
            String repo = source == 0
                    ? "cesaryuan/LSPosed-Modules-F-Droid" : "qianyumeng0228/ShizuSU-Modules";
            String path = source == 0
                    ? "fdroid/repo/index-v1.json" : "modules.json";
            String sha = "";
            try {
                JSONObject commit = new JSONObject(Net.api("/repos/" + repo + "/commits/main"));
                sha = commit.optString("sha", "");
            } catch (Exception ignore) {
            }
            if (!sha.isEmpty()) {
                String raw = "https://raw.githubusercontent.com/" + repo + "/" + sha + "/" + path;
                urls = new String[]{
                        raw,
                        "https://cdn.jsdelivr.net/gh/" + repo + "@" + sha + "/" + path,
                        "https://gh-proxy.com/" + raw
                };
            } else {
                urls = base.clone();
                long t = System.currentTimeMillis();
                for (int i = 0; i < urls.length; i++) {
                    urls[i] = urls[i] + (urls[i].contains("?") ? "&" : "?") + "_ts=" + t + "_" + i;
                }
            }
        } else {
            // 非强制刷新只保留两个镜像，减少同时占用的连接
            urls = base.length > 2 ? new String[]{base[0], base[1]} : base.clone();
        }
        return Net.raceGet(urls, 12000);
    }

    static List<RootModule> sharedFor(int source) {
        return source == 0 ? SHARED_LSPOSED : SHARED_MAGISK;
    }

    static volatile boolean preloading = false;

    /** 应用启动后后台预取两个模块索引，进入模块页时直接显示。 */
    static void preloadAsync(final android.content.Context c) {
        if (preloading) return;
        if (SHARED_LSPOSED != null && SHARED_MAGISK != null) return;
        preloading = true;
        new Thread(new Runnable() {
            public void run() {
                try {
                    for (int s = 0; s < 2; s++) {
                        if (s == 0 && SHARED_LSPOSED != null) continue;
                        if (s == 1 && SHARED_MAGISK != null) continue;
                        try {
                            String raw = fetchSource(s, false);
                            List<RootModule> list = s == 0
                                    ? RootModule.parseLsposed(raw) : RootModule.parseShizu(raw);
                            java.util.Collections.shuffle(list);
                            if (s == 0) SHARED_LSPOSED = list; else SHARED_MAGISK = list;
                        } catch (Exception ignore) {
                        }
                    }
                } finally {
                    preloading = false;
                }
            }
        }).start();
    }

    static final int PAGE_SIZE = 24;

    Palette p;
    int BG, CARD, LINE, TXT, SUB, DIM, ACC, ONACC, ERR, GOLD, OK;
    LinearLayout root, listBox, sourceRow, filterPanel;
    boolean filterOpen = false;
    LinearLayout historyLine, historyRow, tabRow;
    HorizontalScrollView historyScroll;
    PullScrollView scroll;
    TopFadeLayout contentWrap;
    EditText search;
    TextView searchBtn, foot, filterToggle, aiBtn;
    int source = 0, page = 0, gen = 0, sortMode = 0, typeFilter = 0;
    boolean loading = false, hasMore = false, refreshing = false;
    String query = "";
    List<String> aiIds = null;
    List<RootModule> all = new ArrayList<RootModule>();
    List<RootModule> shown = new ArrayList<RootModule>();
    List<RootModule> cacheShizu, cacheAtlas;
    // 进程内共享缓存：切页导致页面重建时直接复用，不重新加载/随机
    static List<RootModule> SHARED_LSPOSED, SHARED_MAGISK;
    static int LAST_SOURCE = 0;
    java.util.Set<String> legacyLsposed, legacyMagisk;
    int pendingSlide = 0;
    boolean ticking = false;
    File pendingSaveFile;
    static class CardRef {
        RootModule m;
        TextView dl, action, save, status;
        long did = -1;
        File file;
        boolean done = false;
        String githubAsset = "";
    }
    final Map<Long, CardRef> active = new HashMap<Long, CardRef>();
    final Map<String, CardRef> refs = new HashMap<String, CardRef>();
    boolean receiverOn = false;
    final android.content.BroadcastReceiver dlReceiver = new android.content.BroadcastReceiver() {
        public void onReceive(android.content.Context c, Intent intent) {
            if (DownloadManager.ACTION_DOWNLOAD_COMPLETE.equals(intent == null ? null : intent.getAction())) {
                refreshCardsAfterDownload();
            }
        }
    };
    final Handler ui = new Handler(Looper.getMainLooper());
    final ExecutorService pool = Executors.newFixedThreadPool(2);

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    Drawable round(int fill, int stroke, float r) { return Glass.make(this, fill, stroke, r, false); }
    Drawable round(int fill, int stroke) { return Glass.make(this, fill, stroke, 18, true); }
    Drawable pill(int fill, int stroke) { return Glass.make(this, fill, stroke, 20, false); }

    Drawable outline(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x00000000);
        g.setCornerRadius(dp(999));
        g.setStroke(Math.max(1, dp(1)), color);
        return g;
    }

    TextView tv(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s == null ? "" : s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp < 12 ? 12 : sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, android.graphics.Typeface.BOLD);
        return t;
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        source = LAST_SOURCE;
        p = Palette.of(this);
        BG = p.bg; CARD = p.card; LINE = p.line; TXT = p.text; SUB = p.sub;
        DIM = p.dim; ACC = p.accent; ONACC = p.onAccent; ERR = p.err; GOLD = p.gold; OK = p.ok;
        buildUi();
        List<RootModule> shared = source == 0 ? SHARED_LSPOSED : SHARED_MAGISK;
        if (shared != null && !shared.isEmpty()) {
            if (source == 0) cacheAtlas = shared; else cacheShizu = shared;
            all = shared;
            applyFilter();
        } else {
            loadSource(false);
        }
    }

    void registerDlReceiver() {
        if (receiverOn) return;
        try {
            android.content.IntentFilter f = new android.content.IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
            if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(dlReceiver, f, Context.RECEIVER_EXPORTED);
            else registerReceiver(dlReceiver, f);
            receiverOn = true;
        } catch (Exception ignore) {}
    }

    void unregisterDlReceiver() {
        if (!receiverOn) return;
        try { unregisterReceiver(dlReceiver); } catch (Exception ignore) {}
        receiverOn = false;
    }

    void refreshCardsAfterDownload() {
        for (CardRef ref : new java.util.ArrayList<CardRef>(refs.values())) {
            File f = ModuleDownload.savedFile(this, ref.m);
            if (f != null) {
                if (ref.did > 0) active.remove(ref.did);
                showDoneActions(ref, f);
            } else if (ref.file == null) {
                restoreDownload(ref);
            }
        }
        if (!active.isEmpty()) tickDownloads();
    }

    @Override protected void onResume() {
        super.onResume();
        registerDlReceiver();
        for (CardRef ref : refs.values()) {
            if (ref.file == null) restoreDownload(ref);
        }
    }

    @Override protected void onPause() {
        super.onPause();
        unregisterDlReceiver();
    }

    void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Dock.isEmbedded(this) ? null : Glass.bg(this));
        root.setFitsSystemWindows(false);

        LinearLayout navWrap = new LinearLayout(this);
        navWrap.setOrientation(LinearLayout.VERTICAL);
        navWrap.setBackgroundColor(0x00000000);

        // 搜索行：与项目主页完全一致
        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setPadding(dp(16), dp(14), dp(16), dp(4));

        search = new EditText(this);
        search.setHint("搜索模块名 / 作者，或粘贴模块 ID");
        search.setHintTextColor(SUB);
        search.setTextColor(TXT);
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        search.setSingleLine(true);
        search.setPadding(dp(16), dp(10), dp(16), dp(10));
        search.setBackground(outline(LINE));
        Motion.bindFocus(search);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setInputType(InputType.TYPE_CLASS_TEXT);
        search.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int actionId, KeyEvent e) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    doSearch();
                    return true;
                }
                return false;
            }
        });
        searchRow.addView(search, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        searchBtn = tv("搜索", 13, ONACC, true);
        searchBtn.setGravity(Gravity.CENTER);
        searchBtn.setPadding(dp(16), dp(10), dp(16), dp(10));
        searchBtn.setBackground(pill(ACC, 0));
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sblp.leftMargin = dp(8);
        searchRow.addView(searchBtn, sblp);
        PressFx.attach(searchBtn);
        searchBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { doSearch(); }
        });
        navWrap.addView(searchRow);

        // 搜索记录行
        historyLine = new LinearLayout(this);
        historyLine.setOrientation(LinearLayout.HORIZONTAL);
        historyLine.setGravity(Gravity.CENTER_VERTICAL);
        historyLine.setPadding(dp(16), 0, 0, dp(2));
        historyLine.setVisibility(View.GONE);
        TextView historyLabel = tv("搜索记录", 12, DIM, false);
        historyLabel.setPadding(0, 0, dp(6), 0);
        historyLine.addView(historyLabel);
        FrameLayout historyWrap = new FrameLayout(this);
        historyScroll = new HorizontalScrollView(this);
        historyScroll.setHorizontalScrollBarEnabled(false);
        historyScroll.setPadding(0, 0, dp(18), 0);
        historyRow = new LinearLayout(this);
        historyRow.setOrientation(LinearLayout.HORIZONTAL);
        historyRow.setGravity(Gravity.CENTER_VERTICAL);
        historyScroll.addView(historyRow, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        historyWrap.addView(historyScroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        View historyFade = new View(this);
        historyFade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{(BG & 0x00FFFFFF), (BG | 0xFF000000)}));
        FrameLayout.LayoutParams hflp = new FrameLayout.LayoutParams(dp(26), dp(26));
        hflp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        historyWrap.addView(historyFade, hflp);
        historyLine.addView(historyWrap, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        navWrap.addView(historyLine, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // 标签行：来源标签 + AI 筛选 + 筛选 ▾，位置同项目主页
        tabRow = new LinearLayout(this);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        tabRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setGravity(Gravity.CENTER_VERTICAL);
        tabBar.setPadding(dp(16), dp(6), dp(16), dp(2));
        tabBar.addView(tabRow, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        aiBtn = tv("AI 筛选", 12, ACC, true);
        aiBtn.setPadding(dp(14), dp(7), dp(14), dp(7));
        aiBtn.setBackground(outline(ACC));
        PressFx.attach(aiBtn);
        aiBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(RootModuleActivity.this, RootModuleAiActivity.class);
                i.putExtra("source", source);
                i.putExtra("draft", search == null ? "" : search.getText().toString());
                startActivity(i);
            }
        });
        LinearLayout.LayoutParams ailp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ailp.rightMargin = dp(8);
        tabBar.addView(aiBtn, ailp);
        filterToggle = tv("筛选 ▾", 12, SUB, false);
        filterToggle.setPadding(dp(14), dp(7), dp(14), dp(7));
        filterToggle.setBackground(outline(LINE));
        PressFx.attach(filterToggle);
        filterToggle.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { toggleFilter(); }
        });
        tabBar.addView(filterToggle);
        navWrap.addView(tabBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(navWrap, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        filterPanel = new LinearLayout(this);
        filterPanel.setOrientation(LinearLayout.VERTICAL);
        filterPanel.setVisibility(View.GONE);
        root.addView(filterPanel, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0));
        paintTabs();
        renderHistory();

        // 列表：PullScrollView + 顶部 20dp 透明渐隐，与项目主页一致
        scroll = new PullScrollView(this);
        scroll.setOnRefreshListener(new PullScrollView.OnRefresh() {
            public void onRefresh() {
                if (loading) { scroll.finishRefresh(); return; }
                refreshing = true;
                loadSource(true);
            }
        });
        listBox = scroll.getContent();
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(16), dp(4), dp(16), dp(104));
        contentWrap = new TopFadeLayout(this);
        contentWrap.setFadeHeight(dp(20));
        contentWrap.addView(scroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        scroll.setOnScrollListener(new PullScrollView.OnScroll() {
            public void onScrollChanged(int l, int sy, int oldl, int oldy) {
                contentWrap.setFadeActive(sy > 0);
                if (!loading && hasMore) {
                    View child = scroll.getChildAt(0);
                    if (child != null && sy + scroll.getHeight() >= child.getHeight() - dp(160))
                        appendPage();
                }
            }
        });
        root.addView(contentWrap, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        if (Dock.isEmbedded(this)) Bars.embedded(this);
        else { Bars.full(this, root); Bars.applyIconFlags(this); }
    }

    void renderHistory() {
        List<String> hist = Prefs.searchHistory(this, "module");
        historyRow.removeAllViews();
        if (hist.isEmpty()) {
            historyLine.setVisibility(View.GONE);
            return;
        }
        historyLine.setVisibility(View.VISIBLE);
        for (final String h : hist) {
            TextView chip = tv(h, 12, SUB, false);
            chip.setPadding(dp(12), dp(4), dp(12), dp(4));
            chip.setBackground(pill(CARD, LINE));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(8);
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    search.setText(h);
                    search.setSelection(search.getText().length());
                    doSearch();
                }
            });
            historyRow.addView(chip, lp);
        }
        // 与项目主页一致：搜索记录末尾提供清空按钮
        TextView clear = tv("清空", 12, SUB, false);
        clear.setPadding(dp(8), dp(4), dp(4), dp(4));
        clear.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Prefs.clearSearchHistory(RootModuleActivity.this, "module");
                renderHistory();
            }
        });
        historyRow.addView(clear);
    }

    void doSearch() {
        String raw = search.getText().toString().trim();
        if (raw.isEmpty()) {
            toast("输入模块名、作者或模块 ID");
            return;
        }
        hideIme();
        Prefs.addSearchHistory(this, "module", raw);
        renderHistory();
        search.setText("");
        query = "";
        aiIds = null;
        page = 0;
        applyFilter();
        Intent i = new Intent(this, RootModuleSearchActivity.class);
        i.putExtra("query", raw);
        i.putExtra("source", source);
        startActivity(i);
    }

    void hideIme() {
        try {
            InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null) im.hideSoftInputFromWindow(search.getWindowToken(), 0);
        } catch (Exception ignore) {}
    }

    /** 切换 LSPosed/Magisk 前停止列表惯性，避免旧分类的滑动带到新分类。 */
    void stopListScroll() {
        if (scroll == null) return;
        ScrollStop.abort(scroll);
        scroll.scrollTo(0, 0);
        if (listBox != null) {
            listBox.animate().cancel();
            listBox.setTranslationX(0f);
        }
    }

    void scrollToTopSoon() {
        if (scroll == null) return;
        scroll.post(new Runnable() {
            public void run() {
                if (scroll != null) scroll.scrollTo(0, 0);
            }
        });
    }

    void paintTabs() {
        tabRow.removeAllViews();
        addSourceChip(SRC_NAMES[0], 0);
        addSourceChip(SRC_NAMES[1], 1);
    }

    void addSourceChip(String label, final int idx) {
        boolean on = source == idx;
        TextView chip = tv(label, 13, on ? ACC : SUB, on);
        chip.setPadding(dp(16), dp(8), dp(16), dp(8));
        chip.setBackground(outline(on ? ACC : LINE));
        PressFx.attach(chip);
        chip.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (source == idx || loading) return;
                // 与首页推荐/星榜完全一致：停惯性 → 保留旧分类 → 清掉目标分类缓存 → 重新加载 → 切换动画
                stopListScroll();
                int old = source;
                source = idx;
                LAST_SOURCE = idx;
                pendingSlide = idx > old ? 1 : -1;
                page = 0;
                query = "";
                aiIds = null;
                search.setText("");
                paintTabs();
                if (idx == 0 && (cacheAtlas != null || SHARED_LSPOSED != null)) {
                    cacheAtlas = cacheAtlas != null ? cacheAtlas : SHARED_LSPOSED;
                    useCache(cacheAtlas);
                } else if (idx == 1 && (cacheShizu != null || SHARED_MAGISK != null)) {
                    cacheShizu = cacheShizu != null ? cacheShizu : SHARED_MAGISK;
                    useCache(cacheShizu);
                } else {
                    loadSource(false);
                }
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        tabRow.addView(chip, lp);
    }

    void useCache(List<RootModule> list) {
        all = list;
        loading = false;
        applyFilter();
        if (pendingSlide != 0) {
            animateListSlide(pendingSlide > 0);
            pendingSlide = 0;
        }
        scrollToTopSoon();
    }

    static String[] legacyUrls(int source) {
        if (source == 0) {
            String u = "https://raw.githubusercontent.com/cesaryuan/LSPosed-Modules-F-Droid/main/fdroid/repo/index-v1.json";
            return new String[]{u,
                    "https://cdn.jsdelivr.net/gh/cesaryuan/LSPosed-Modules-F-Droid@main/fdroid/repo/index-v1.json",
                    "https://gh-proxy.com/" + u};
        }
        String u = "https://raw.githubusercontent.com/stupidgiraffe/rootatlas/main/json/modules.json";
        return new String[]{u,
                "https://cdn.jsdelivr.net/gh/stupidgiraffe/rootatlas@main/json/modules.json",
                "https://gh-proxy.com/" + u};
    }

    static String githubFull(String url) {
        if (url == null) return "";
        String s = url.trim();
        int i = s.indexOf("github.com/");
        if (i < 0) return "";
        s = s.substring(i + "github.com/".length());
        if (s.startsWith("/")) s = s.substring(1);
        int q = s.indexOf('?'); if (q >= 0) s = s.substring(0, q);
        int h = s.indexOf('#'); if (h >= 0) s = s.substring(0, h);
        String[] parts = s.split("/");
        if (parts.length < 2) return "";
        String owner = parts[0], repo = parts[1];
        if (repo.endsWith(".git")) repo = repo.substring(0, repo.length() - 4);
        if (owner.isEmpty() || repo.isEmpty()) return "";
        return (owner + "/" + repo).toLowerCase(Locale.ROOT);
    }

    /** 旧模块索引 → GitHub 仓库白名单；LSPosed 用 F-Droid 索引，Magisk 用 RootAtlas。 */
    java.util.Set<String> legacyRepos(final int s, boolean force) {
        if (!force) {
            java.util.Set<String> cached = s == 0 ? legacyLsposed : legacyMagisk;
            if (cached != null) return cached;
        }
        try {
            String raw = Net.raceGet(legacyUrls(s), 12000);
            JSONObject root = new JSONObject(raw);
            java.util.Set<String> set = new java.util.HashSet<String>();
            if (s == 0) {
                JSONArray apps = root.optJSONArray("apps");
                if (apps != null) {
                    for (int i = 0; i < apps.length(); i++) {
                        JSONObject a = apps.optJSONObject(i);
                        if (a == null) continue;
                        String f = githubFull(a.optString("sourceCode", ""));
                        if (!f.isEmpty()) set.add(f);
                    }
                }
            } else {
                JSONArray mods = root.optJSONArray("modules");
                if (mods != null) {
                    for (int i = 0; i < mods.length(); i++) {
                        JSONObject m = mods.optJSONObject(i);
                        if (m == null) continue;
                        JSONObject tr = m.optJSONObject("track");
                        if (tr != null) {
                            String f = githubFull(tr.optString("source", ""));
                            if (!f.isEmpty()) set.add(f);
                        }
                    }
                }
            }
            if (s == 0) legacyLsposed = set; else legacyMagisk = set;
            return set;
        } catch (Exception e) {
            return null;
        }
    }

    void loadSource(final boolean force) {
        if (loading) return;
        final int s = source;
        final int g = ++gen;
        loading = true;
        if (!refreshing) {
            all = new ArrayList<RootModule>();
            shown = new ArrayList<RootModule>();
            listBox.removeAllViews();
            setFoot("加载中…", false);
        }
        new Thread(new Runnable() {
            public void run() {
                try {
                    String raw = fetchSource(s, force);
                    List<RootModule> list = s == 0
                            ? RootModule.parseLsposed(raw) : RootModule.parseShizu(raw);
                    if (g != gen) return;
                    if (s == 0) { cacheAtlas = list; SHARED_LSPOSED = list; }
                    else { cacheShizu = list; SHARED_MAGISK = list; }
                    final List<RootModule> out = list;
                    ui.post(new Runnable() {
                        public void run() {
                            if (isFinishing() || isDestroyed() || g != gen) return;
                            loading = false;
                            all = out;
                            // 每次加载模块完成后先随机排序，再显示
                            java.util.Collections.shuffle(all);
                            sortMode = 0;
                            applyFilter();
                            if (pendingSlide != 0) {
                                animateListSlide(pendingSlide > 0);
                                pendingSlide = 0;
                            }
                            scrollToTopSoon();
                            if (refreshing) {
                                refreshing = false;
                                scroll.finishRefresh();
                                toast("已刷新，共 " + list.size() + " 个模块");
                            }
                        }
                    });
                } catch (final Exception e) {
                    if (g != gen) return;
                    ui.post(new Runnable() {
                        public void run() {
                            if (isFinishing() || isDestroyed() || g != gen) return;
                            loading = false;
                            if (refreshing) {
                                refreshing = false;
                                scroll.finishRefresh();
                                toast("刷新失败，请稍后重试");
                            } else {
                                listBox.removeAllViews();
                                setFoot("加载失败，点我重试", true);
                            }
                        }
                    });
                }
            }
        }).start();
    }

    void applyFilter() {
        if (listBox == null) return;
        refs.clear();
        active.clear();
        ticking = false;
        page = 0;
        shown = new ArrayList<RootModule>();
        for (RootModule m : all) {
            boolean qok = query.isEmpty() || (m.name + " " + m.summary + " " + m.author + " " + m.id)
                    .toLowerCase(Locale.ROOT).contains(query);
            boolean tok = typeFilter == 0
                    || (typeFilter == 1 && m.metamodule)
                    || (typeFilter == 2 && m.zygisk)
                    || (typeFilter == 3 && m.verified);
            boolean aok = aiIds == null || aiIds.contains(m.id);
            if (qok && tok && aok) shown.add(m);
        }
        if (sortMode == 1) java.util.Collections.sort(shown, new java.util.Comparator<RootModule>() {
            public int compare(RootModule a, RootModule b) { return Long.compare(b.stars, a.stars); }
        });
        else if (sortMode == 2) java.util.Collections.sort(shown, new java.util.Comparator<RootModule>() {
            public int compare(RootModule a, RootModule b) { return Long.compare(b.timestamp, a.timestamp); }
        });
        else if (sortMode == 3) java.util.Collections.sort(shown, new java.util.Comparator<RootModule>() {
            public int compare(RootModule a, RootModule b) {
                return String.valueOf(a.name).compareToIgnoreCase(String.valueOf(b.name));
            }
        });
        listBox.removeAllViews();
        if (shown.isEmpty()) {
            setFoot(loading ? "加载中…" : (all.isEmpty() ? "暂无模块" : "没有结果"), false);
            hasMore = false;
            return;
        }
        appendPage();
    }

    void appendPage() {
        int from = page * PAGE_SIZE;
        if (from >= shown.size()) { hasMore = false; return; }
        int to = Math.min(shown.size(), from + PAGE_SIZE);
        for (int i = from; i < to; i++) listBox.addView(card(shown.get(i), i));
        page++;
        hasMore = to < shown.size();
        if (hasMore) setFoot("上滑加载更多（已显示 " + to + " / " + shown.size() + "）", false);
        else setFoot("— 共 " + shown.size() + " 个模块 —", false);
    }

    void setFoot(String s, boolean retry) {
        if (foot != null && foot.getParent() == listBox) listBox.removeView(foot);
        foot = tv(s, 12, retry ? ERR : DIM, false);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(dp(10), dp(16), dp(10), dp(16));
        if (retry) foot.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { loadSource(true); }
        });
        listBox.addView(foot);
    }

    float cardFactor(int idx) {
        float f = Math.min(1f, idx / 8f);
        return f * f * (3f - 2f * f);
    }

    void preCard(View wrap, int idx) {
        float f = cardFactor(idx);
        wrap.setTranslationY(dp(34) * f);
        wrap.setScaleX(1f - 0.06f * f);
        wrap.setScaleY(1f - 0.06f * f);
    }

    void animateCard(View wrap, int idx) {
        if (Motion.reduced(this)) {
            wrap.setTranslationY(0f);
            wrap.setScaleX(1f);
            wrap.setScaleY(1f);
            wrap.setAlpha(1f);
            return;
        }
        float f = cardFactor(idx);
        if (f <= 0.02f) return;
        long delay = Math.min(idx, 5) * Motion.STAGGER_MS;
        wrap.animate().cancel();
        wrap.animate().translationY(0f).scaleX(1f).scaleY(1f)
                .setStartDelay(delay).setDuration(Motion.CARD_MS)
                .setInterpolator(Motion.SPRING).start();
    }

    void animateListSlide(boolean forward) {
        if (listBox == null) return;
        float w = getResources().getDisplayMetrics().widthPixels;
        listBox.animate().cancel();
        listBox.setTranslationX(forward ? w : -w);
        listBox.animate().translationX(0f).setDuration(Motion.PANEL_MS)
                .setInterpolator(Motion.STANDARD).start();
    }

    View moduleIcon(RootModule m, int sizeDp) {
        return RootModuleIcon.make(this, m, sizeDp);
    }

    /** 卡片结构按项目主页 addCard 复刻。 */
    LinearLayout card(final RootModule m, int index) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        card.setBackground(round(CARD, LINE));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);
        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openDetail(m); }
        });
        PressFx.attachPlain(card);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        View icon = moduleIcon(m, 32);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(32), dp(32));
        ilp.rightMargin = dp(8);
        head.addView(icon, ilp);
        TextView title = tv(m.name, 15, TXT, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        head.addView(title, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (m.stars >= 0) {
            TextView star = tv("★ " + m.stars, 11, GOLD, false);
            star.setPadding(dp(4), dp(3), 0, dp(3));
            head.addView(star);
        }
        card.addView(head);

        String line = m.id + "  ·  " + (m.version == null || m.version.isEmpty() ? "版本未知" : m.version);
        TextView idLine = tv(line, 11, DIM, false);
        idLine.setSingleLine(true);
        idLine.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        idLine.setPadding(0, dp(3), 0, 0);
        card.addView(idLine);

        String sum = m.summary == null ? "" : m.summary;
        TextView desc = tv(sum.isEmpty() ? "（没有简介）" : sum, 12, SUB, false);
        desc.setPadding(0, dp(6), 0, 0);
        desc.setMinLines(2);
        desc.setMaxLines(2);
        desc.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(desc);

        boolean isApk = "LSPosed".equals(m.source);
        final CardRef ref = new CardRef();
        ref.m = m;
        TextView dl = tv("下载", 14, ACC, true);
        ref.dl = dl;
        dl.setGravity(Gravity.CENTER);
        dl.setSingleLine(true);
        dl.setPadding(dp(10), dp(11), dp(10), dp(11));
        dl.setBackground(round(Glass.wash(ACC), 0, 16));
        PressFx.attach(dl);
        dl.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { onDownloadClick(ref); }
        });
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, dp(12), 0, 0);
        btnRow.addView(dl, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView action = tv("安装", 14, ONACC, true);
        ref.action = action;
        action.setGravity(Gravity.CENTER);
        action.setSingleLine(true);
        action.setPadding(dp(10), dp(11), dp(10), dp(11));
        action.setBackground(round(ACC, 0, 16));
        action.setVisibility(View.GONE);
        PressFx.attach(action);
        action.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (ref.file == null || !ref.file.exists()) return;
                if (!ModuleDownload.validFile(RootModuleActivity.this, ref.m, ref.file)) {
                    toast("安装包无效，已删除，请重新下载");
                    ref.file.delete();
                    ref.action.setVisibility(View.GONE);
                    ref.save.setVisibility(View.GONE);
                    ref.dl.setText("下载");
                    ref.status.setTextColor(ERR);
                    ref.status.setText("安装包校验失败，请重新下载");
                    return;
                }
                if (ref.file.getName().toLowerCase().endsWith(".apk")) {
                    UpdateChecker.installApk(RootModuleActivity.this, ref.file);
                } else startSaveFile(ref.file);
            }
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        alp.leftMargin = dp(8);
        btnRow.addView(action, alp);

        TextView save = tv("保存", 14, ACC, true);
        ref.save = save;
        save.setGravity(Gravity.CENTER);
        save.setSingleLine(true);
        save.setPadding(dp(10), dp(11), dp(10), dp(11));
        save.setBackground(round(0, LINE, 16));
        save.setVisibility(View.GONE);
        PressFx.attach(save);
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (ref.file != null && ref.file.exists()) startSaveFile(ref.file);
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        slp.leftMargin = dp(8);
        btnRow.addView(save, slp);
        card.addView(btnRow);

        TextView status = tv("", 11, SUB, false);
        ref.status = status;
        status.setPadding(0, dp(7), 0, 0);
        status.setVisibility(View.GONE);
        card.addView(status);

        refs.put(RootModule.key(m), ref);
        restoreDownload(ref);
        preCard(card, index);
        animateCard(card, index);
        return card;
    }

    void toggleFilter() {
        if (filterPanel == null) return;
        int w = filterPanel.getWidth();
        if (w <= 0) w = getResources().getDisplayMetrics().widthPixels;
        if (!filterOpen) {
            filterOpen = true;
            buildFilterPanel();
            filterPanel.setVisibility(View.VISIBLE);
            filterPanel.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            final int target = filterPanel.getMeasuredHeight();
            filterPanel.getLayoutParams().height = 0;
            filterPanel.requestLayout();
            android.animation.ValueAnimator va = android.animation.ValueAnimator.ofInt(0, target);
            va.setDuration(Motion.PANEL_MS);
            va.setInterpolator(Motion.STANDARD);
            va.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(android.animation.ValueAnimator a) {
                    filterPanel.getLayoutParams().height = (Integer) a.getAnimatedValue();
                    filterPanel.requestLayout();
                }
            });
            va.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator a) {
                    filterPanel.getLayoutParams().height = LinearLayout.LayoutParams.WRAP_CONTENT;
                    filterPanel.requestLayout();
                }
            });
            va.start();
        } else {
            filterOpen = false;
            final int start = filterPanel.getHeight();
            android.animation.ValueAnimator va = android.animation.ValueAnimator.ofInt(start, 0);
            va.setDuration(240);
            va.setInterpolator(Motion.EXIT);
            va.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(android.animation.ValueAnimator a) {
                    filterPanel.getLayoutParams().height = (Integer) a.getAnimatedValue();
                    filterPanel.requestLayout();
                }
            });
            va.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator a) {
                    filterPanel.getLayoutParams().height = 0;
                    filterPanel.setVisibility(View.GONE);
                    filterPanel.requestLayout();
                }
            });
            va.start();
        }
        filterToggle.setText(filterOpen ? "筛选 ▴" : "筛选 ▾");
    }

    void buildFilterPanel() {
        if (filterPanel == null) return;
        filterPanel.removeAllViews();
        filterPanel.setPadding(dp(16), dp(2), dp(16), dp(8));
        filterGroup("排序", new String[]{"默认", "Star", "更新", "名称"}, 0);
        filterGroup("类型", new String[]{"全部", "元模块", "Zygisk", "已验证"}, 1);
        filterChannelGroup();
    }

    void filterChannelGroup() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(6);
        filterPanel.addView(col, clp);
        col.addView(tv("下载通道", 11, DIM, false));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        int manual = Prefs.dlChannel(this);
        String[] labels = new String[Net.DL_NAMES.length + 1];
        labels[0] = "自动";
        for (int i = 0; i < Net.DL_NAMES.length; i++) labels[i + 1] = Net.DL_NAMES[i];
        int selected = manual < 0 ? 0 : manual + 1;
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean on = i == selected;
            TextView chip = tv(labels[i], 12, on ? ACC : SUB, on);
            chip.setPadding(dp(12), dp(6), dp(12), dp(6));
            chip.setBackground(outline(on ? ACC : LINE));
            PressFx.attach(chip);
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Prefs.setDlChannel(RootModuleActivity.this, idx == 0 ? -1 : idx - 1);
                    buildFilterPanel();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(8); lp.topMargin = dp(4);
            row.addView(chip, lp);
        }
        hs.addView(row);
        col.addView(hs);
    }

    void filterGroup(String label, String[] labels, final int kind) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(6);
        filterPanel.addView(col, clp);
        col.addView(tv(label, 11, DIM, false));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean on = kind == 0 ? sortMode == i : typeFilter == i;
            TextView chip = tv(labels[i], 12, on ? ACC : SUB, on);
            chip.setPadding(dp(12), dp(6), dp(12), dp(6));
            chip.setBackground(outline(on ? ACC : LINE));
            PressFx.attach(chip);
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (kind == 0) sortMode = idx; else typeFilter = idx;
                    buildFilterPanel();
                    applyFilter();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(8); lp.topMargin = dp(4);
            row.addView(chip, lp);
        }
        hs.addView(row);
        col.addView(hs);
    }

    void restoreDownload(final CardRef ref) {
        File f = ModuleDownload.savedFile(this, ref.m);
        if (f != null) {
            showDoneActions(ref, f);
            return;
        }
        long id = ModuleDownload.savedId(this, ref.m);
        if (id <= 0) return;
        DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        Cursor cur = null;
        try {
            cur = dm.query(new DownloadManager.Query().setFilterById(id));
            if (cur != null && cur.moveToFirst()) {
                int st = cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                if (st == DownloadManager.STATUS_RUNNING || st == DownloadManager.STATUS_PAUSED
                        || st == DownloadManager.STATUS_PENDING) {
                    ref.did = id;
                    active.put(id, ref);
                    ref.dl.setText("下载中");
                    ref.status.setVisibility(View.VISIBLE);
                    ref.status.setTextColor(SUB);
                    ref.status.setText("下载中…");
                    tickDownloads();
                } else if (st == DownloadManager.STATUS_FAILED) {
                    Prefs.clearRootDl(this, RootModule.key(ref.m));
                }
            }
        } catch (Exception ignore) {
        } finally {
            if (cur != null) cur.close();
        }
    }

    void onDownloadClick(final CardRef ref) {
        if (ref.did > 0 && active.containsKey(ref.did)) {
            ModuleDownload.cancel(this, ref.m);
            active.remove(ref.did);
            ref.did = -1;
            ref.dl.setText("下载");
            ref.status.setVisibility(View.VISIBLE);
            ref.status.setTextColor(SUB);
            ref.status.setText("已取消下载");
            return;
        }
        File old = ModuleDownload.savedFile(this, ref.m);
        if (old != null) { showDoneActions(ref, old); return; }
        ref.done = false;
        ref.dl.setText("准备中");
        ref.status.setVisibility(View.VISIBLE);
        ref.status.setTextColor(SUB);
        ref.status.setText("准备下载…");
        ModuleDownload.start(this, ref.m, new ModuleDownload.Cb() {
            public void onStart(long id, int channel) {
                ref.did = id;
                active.put(id, ref);
                boolean apk = ref.m.downloadUrl != null && ModuleDownload.fileName(ref.m).endsWith(".apk");
                ref.dl.setText(apk ? "0%" : "下载中");
                ref.status.setText("正在下载 " + ModuleDownload.fileName(ref.m)
                        + "  ·  通道 " + Net.DL_NAMES[channel]);
                tickDownloads();
            }
            public void onErr(String msg) {
                ref.dl.setText("下载");
                ref.status.setTextColor(ERR);
                ref.status.setText("下载失败：" + msg);
            }
        });
    }

    void onGithubDownloadClick(final CardRef ref) {
        if (ref.did > 0 && active.containsKey(ref.did)) {
            Downloader.cancel(this, ref.m.id);
            active.remove(ref.did); ref.did = -1;
            ref.dl.setText("下载");
            ref.status.setVisibility(View.VISIBLE);
            ref.status.setText("已取消下载");
            return;
        }
        ref.status.setVisibility(View.VISIBLE);
        ref.status.setTextColor(SUB);
        ref.status.setText("检测最快下载通道…");
        ref.dl.setText("准备中");
        Downloader.pick(this, ref.m.id, new Downloader.OnPick() {
            public void onPick(final Gh.Asset a, final String version) {
                Downloader.start(RootModuleActivity.this, ref.m.id, version, a, new Downloader.StartCb() {
                    public void onStart(long id, int ch) {
                        ref.did = id;
                        ref.githubAsset = a.name;
                        active.put(id, ref);
                        ref.status.setText("通道 " + Net.DL_NAMES[ch] + " · 下载中 " + a.name);
                        ref.dl.setText(a.isApk() ? "0%" : "下载中");
                        tickDownloads();
                    }
                    public void onErr(String msg) {
                        ref.dl.setText("下载");
                        ref.status.setTextColor(ERR);
                        ref.status.setText("下载失败：" + msg);
                    }
                });
            }
        });
    }

    void showDoneActions(CardRef ref, File f) {
        ref.file = f;
        ref.done = true;
        boolean apk = f.getName().toLowerCase().endsWith(".apk");
        ref.action.setText(apk ? "安装" : "保存");
        ref.action.setVisibility(View.VISIBLE);
        ref.save.setVisibility(apk ? View.VISIBLE : View.GONE);
        ref.dl.setText("下载");
        ref.status.setVisibility(View.VISIBLE);
        ref.status.setTextColor(OK);
        ref.status.setText("已下载 " + f.getName());
    }

    void startSaveFile(File f) {
        try {
            pendingSaveFile = f;
            FolderSave.pick(this, f, 7796);
        } catch (Exception e) {
            toast("打开保存位置失败：" + e.getMessage());
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 7796) return;
        File src = pendingSaveFile;
        pendingSaveFile = null;
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            String msg = FolderSave.save(this, data, src);
            if (msg != null) toast(msg);
        } catch (Exception e) {
            toast("保存失败：" + e.getMessage());
        }
    }

    void tickDownloads() {
        if (ticking) return;
        ticking = true;
        ui.post(new Runnable() {
            public void run() {
                if (active.isEmpty()) { ticking = false; return; }
                long[] ids = new long[active.size()];
                int k = 0;
                for (Long id : active.keySet()) ids[k++] = id;
                Cursor cur = null;
                java.util.HashSet<Long> found = new java.util.HashSet<Long>();
                try {
                    DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                    cur = dm.query(new DownloadManager.Query().setFilterById(ids));
                    if (cur != null) {
                        while (cur.moveToNext()) {
                            long id = cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_ID));
                            found.add(id);
                            int st = cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                            long done = cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                            long total = cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                            final CardRef ref = active.get(id);
                            if (ref == null) continue;
                            if (ref.done) { active.remove(id); continue; }
                            if (st == DownloadManager.STATUS_SUCCESSFUL) {
                                active.remove(id);
                                File f;
                                if (ref.m.githubModule && ref.githubAsset != null && !ref.githubAsset.isEmpty()) {
                                    f = new File(new File(getExternalFilesDir(null), "apk"),
                                            Prefs.safe(ref.githubAsset));
                                } else {
                                    f = ModuleDownload.savedFile(RootModuleActivity.this, ref.m);
                                }
                                if (f != null && f.exists()) {
                                    showDoneActions(ref, f);
                                    toast("下载完成：" + f.getName());
                                } else {
                                    ref.dl.setText("下载");
                                    ref.status.setTextColor(ERR);
                                    ref.status.setText("安装包校验失败或文件不存在，请重新下载");
                                }
                            } else if (st == DownloadManager.STATUS_FAILED) {
                                active.remove(id);
                                Prefs.clearRootDl(RootModuleActivity.this, RootModule.key(ref.m));
                                ref.dl.setText("下载");
                                ref.status.setTextColor(ERR);
                                ref.status.setText("下载失败，再点一次重试");
                            } else {
                                if (ref.done) continue;
                                boolean apk = ModuleDownload.fileName(ref.m).endsWith(".apk");
                                String t = "下载中";
                                if (apk) t = total > 0
                                        ? Math.min(99, done * 100 / total) + "%" : "下载中";
                                ref.dl.setText(t);
                            }
                        }
                    }
                } catch (Exception ignore) {
                } finally {
                    if (cur != null) cur.close();
                }
                for (Long id : new java.util.ArrayList<Long>(active.keySet())) {
                    if (found.contains(id)) continue;
                    CardRef ref = active.remove(id);
                    if (ref != null && !ref.done) {
                        ref.dl.setText("下载");
                        ref.status.setVisibility(View.VISIBLE);
                        ref.status.setTextColor(SUB);
                        ref.status.setText("已取消下载");
                    }
                }
                if (active.isEmpty()) ticking = false;
                else ui.postDelayed(this, DlProgress.POLL_MS);
            }
        });
    }

    void showAiDialog() {
        final android.app.Dialog d = new android.app.Dialog(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(16), dp(18), dp(16));
        panel.setBackground(Glass.make(this, CARD, LINE, 18, true));
        panel.addView(tv("AI 筛选", 17, TXT, true));
        final EditText input = new EditText(this);
        input.setHint("描述你想找的模块，例如：带 Zygisk 的网络代理");
        input.setHintTextColor(SUB);
        input.setTextColor(TXT);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        input.setPadding(dp(12), dp(10), dp(12), dp(10));
        input.setBackground(outline(LINE));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = dp(10); ilp.bottomMargin = dp(10);
        panel.addView(input, ilp);
        TextView go = tv("开始筛选", 15, ONACC, true);
        go.setGravity(Gravity.CENTER);
        go.setPadding(dp(12), dp(11), dp(12), dp(11));
        go.setBackground(Glass.make(this, ACC, 0, 999, false));
        PressFx.attach(go);
        go.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String req = input.getText().toString().trim();
                if (req.isEmpty()) { toast("先描述需求"); return; }
                Motion.dialogOut(d, panel, new Runnable() {
                    public void run() { runAiFilter(req); }
                });
            }
        });
        panel.addView(go);
        d.setContentView(panel);
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.88f);
            w.setLayout(width, LinearLayout.LayoutParams.WRAP_CONTENT);
        }
        d.show();
        Motion.dialogIn(d, panel);
    }

    void runAiFilter(final String req) {
        if (all.isEmpty()) { toast("模块列表还没加载完成"); return; }
        final List<RootModule> cand = new ArrayList<RootModule>();
        String q = req.toLowerCase(Locale.ROOT);
        for (RootModule m : all) {
            if (cand.size() >= 80) break;
            if ((m.name + " " + m.summary + " " + m.author).toLowerCase(Locale.ROOT).contains(q)
                    || cand.size() < 40) cand.add(m);
        }
        toast("AI 正在筛选…");
        new Thread(new Runnable() {
            public void run() {
                try {
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < cand.size(); i++) {
                        RootModule m = cand.get(i);
                        sb.append(i + 1).append(". ").append(m.id).append(" | ")
                                .append(m.name).append(" | ").append(m.summary).append("\n");
                    }
                    String user = "用户需求：" + req + "\n候选 Root 模块：\n" + sb
                            + "\n请按匹配度选出最多 8 个模块，只输出合法 JSON：{\"ids\":[\"模块id\"]}，不要输出其它文字。";
                    String ans = AiFilter.chat(RootModuleActivity.this,
                            "你是 Android Root 模块筛选助手，只返回合法 JSON。", user, 1200);
                    List<String> ids = new ArrayList<String>();
                    int a = ans.indexOf('{'), b = ans.lastIndexOf('}');
                    if (a >= 0 && b > a) {
                        JSONArray arr = new JSONObject(ans.substring(a, b + 1)).optJSONArray("ids");
                        if (arr != null) for (int i = 0; i < arr.length(); i++) ids.add(arr.optString(i));
                    }
                    final List<String> out = ids;
                    ui.post(new Runnable() {
                        public void run() {
                            if (isFinishing() || isDestroyed()) return;
                            if (out.isEmpty()) { toast("AI 没有选出匹配模块"); return; }
                            aiIds = out;
                            page = 0;
                            applyFilter();
                            toast("AI 已筛选 " + out.size() + " 个模块");
                        }
                    });
                } catch (final Exception e) {
                    ui.post(new Runnable() {
                        public void run() { toast("AI 筛选失败：" + e.getMessage()); }
                    });
                }
            }
        }).start();
    }

    void showFilterDialog() {
        final android.app.Dialog d = new android.app.Dialog(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(16), dp(18), dp(16));
        panel.setBackground(Glass.make(this, CARD, LINE, 18, true));
        panel.addView(tv("筛选与排序", 17, TXT, true));
        panel.addView(tv("排序", 12, DIM, false));
        String[] sorts = {"默认", "Star", "更新", "名称"};
        final TextView[] sortChips = new TextView[sorts.length];
        final int[] ns = {sortMode};
        LinearLayout sortRow = new LinearLayout(this);
        sortRow.setOrientation(LinearLayout.HORIZONTAL);
        sortRow.setPadding(0, dp(8), 0, dp(10));
        for (int i = 0; i < sorts.length; i++) {
            final int idx = i;
            sortChips[i] = tv(sorts[i], 12, SUB, true);
            sortChips[i].setGravity(Gravity.CENTER);
            sortChips[i].setPadding(dp(8), dp(7), dp(8), dp(7));
            PressFx.attach(sortChips[i]);
            sortChips[i].setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    ns[0] = idx;
                    for (int j = 0; j < sortChips.length; j++) paintSelectChip(sortChips[j], j == idx);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < sorts.length - 1 ? dp(6) : 0;
            sortRow.addView(sortChips[i], lp);
        }
        panel.addView(sortRow);
        for (int i = 0; i < sortChips.length; i++) paintSelectChip(sortChips[i], i == sortMode);
        panel.addView(tv("类型", 12, DIM, false));
        String[] types = {"全部", "元模块", "Zygisk", "已验证"};
        final TextView[] typeChips = new TextView[types.length];
        final int[] nt = {typeFilter};
        LinearLayout typeRow = new LinearLayout(this);
        typeRow.setOrientation(LinearLayout.HORIZONTAL);
        typeRow.setPadding(0, dp(8), 0, dp(12));
        for (int i = 0; i < types.length; i++) {
            final int idx = i;
            typeChips[i] = tv(types[i], 12, SUB, true);
            typeChips[i].setGravity(Gravity.CENTER);
            typeChips[i].setPadding(dp(8), dp(7), dp(8), dp(7));
            PressFx.attach(typeChips[i]);
            typeChips[i].setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    nt[0] = idx;
                    for (int j = 0; j < typeChips.length; j++) paintSelectChip(typeChips[j], j == idx);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < types.length - 1 ? dp(6) : 0;
            typeRow.addView(typeChips[i], lp);
        }
        panel.addView(typeRow);
        for (int i = 0; i < typeChips.length; i++) paintSelectChip(typeChips[i], i == typeFilter);
        TextView apply = tv("应用", 15, ONACC, true);
        apply.setGravity(Gravity.CENTER);
        apply.setPadding(dp(12), dp(11), dp(12), dp(11));
        apply.setBackground(Glass.make(this, ACC, 0, 999, false));
        PressFx.attach(apply);
        apply.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                sortMode = ns[0]; typeFilter = nt[0];
                Motion.dialogOut(d, panel, new Runnable() {
                    public void run() { applyFilter(); }
                });
            }
        });
        panel.addView(apply);
        d.setContentView(panel);
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.88f);
            w.setLayout(width, LinearLayout.LayoutParams.WRAP_CONTENT);
        }
        d.show();
        Motion.dialogIn(d, panel);
    }

    void paintSelectChip(TextView c, boolean on) {
        c.setTextColor(on ? ONACC : SUB);
        c.setBackground(on ? Glass.make(this, ACC, 0, 999, false) : outline(LINE));
    }

    void openDetail(RootModule m) {
        Intent i = new Intent(this, RootModuleDetailActivity.class);
        i.putExtra("source", m.source);
        i.putExtra("id", m.id);
        i.putExtra("name", m.name);
        i.putExtra("summary", m.summary);
        i.putExtra("author", m.author);
        i.putExtra("version", m.version);
        i.putExtra("downloadUrl", m.downloadUrl);
        i.putExtra("sourceUrl", m.sourceUrl);
        i.putExtra("readmeUrl", m.readmeUrl);
        i.putExtra("detailUrl", m.detailUrl);
        i.putExtra("license", m.license);
        i.putExtra("metamodule", m.metamodule);
        i.putExtra("zygisk", m.zygisk);
        i.putExtra("verified", m.verified);
        i.putExtra("stars", m.stars);
        startActivity(i);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ui.removeCallbacksAndMessages(null);
        pool.shutdownNow();
    }
}
