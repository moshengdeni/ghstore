package cc.ghstore;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 代码货架主页：推荐 / 星榜 / 搜索 / 收藏，20 条一页，滑到底自动加载。
 * 搜索按项目名称关联度排序；下拉刷新。
 */
public class MainActivity extends Activity implements Dock.Host {

    static final int TAB_REC = 0, TAB_RANK = 1, TAB_SEARCH = 2, TAB_FAV = 3;
    boolean rankMode = false;
    static final int PER_PAGE = 20;
    static final int FOOT_LOADING = 0, FOOT_END = 1, FOOT_ERR = 2;

    Palette p;
    int BG, CARD, LINE, TXT, SUB, ACC, OK, WARN, ERR, GOLD, DIM, CHIP, ONACC;

    LinearLayout root, listBox, foot, tabRow, dockBar, historyRow;
    View introNav, introContent;
    boolean introPending = false, introActive = false;
    long introStartAt = 0;
    HorizontalScrollView historyScroll;
    LinearLayout historyLine;
    PullScrollView scroll;
    EditText search;
    TextView searchBtn;
    DownloadManager dm;

    final Handler ui = new Handler(Looper.getMainLooper());
    final ExecutorService pool = Executors.newFixedThreadPool(8);
    final Map<Long, RepoCard> active = new HashMap<Long, RepoCard>();
    final Map<Long, String> activeAsset = new HashMap<Long, String>();
    final Map<Long, Integer> activeTry = new HashMap<Long, Integer>();
    final Map<Long, Integer> activeChan = new HashMap<Long, Integer>();

    int channel;
    int tab = TAB_REC;
    int page = 0;
    boolean hasMore = true;
    boolean loadingPage = false;
    boolean ticking = false;

    String searchRaw = "";
    String searchQ = "";
    int footState = FOOT_LOADING;
    String footMsg = "";
    List<String> recBatch = null;
    boolean pendingRecRefresh = false;

    static class TabState {
        List<Gh.Repo> items;
        int page;
        boolean hasMore;
        int scrollY;
        int emptyPages;
        boolean loaded;
    }
    static final Map<Integer, TabState> SHARED_TAB_STATES = new HashMap<Integer, TabState>();
    final Map<Integer, TabState> tabStates = SHARED_TAB_STATES;
    boolean pullRefreshing = false;
    int pendingFootState = -1;
    String pendingFootMsg = "";

    int fStars = 0;
    String fLang = "";
    String fPlatform = "";
    int fDays = 0;
    boolean filterOpen = false;
    TextView filterToggle;
    LinearLayout filterPanel;
    int emptyPages = 0;
    int listGen = 0;

    List<Gh.Repo> items = new ArrayList<Gh.Repo>();
    List<RepoCard> cardList = new ArrayList<RepoCard>();
    int cardAnim = 0;
    boolean uiReady = false;
    boolean pendingCardAnim = false;
    boolean progTicking = false;
    final Map<String, Integer> orderIdx = new HashMap<String, Integer>();

    String sig = "";
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        StatsClient.ensureInstall(this);
        StatsClient.preloadUsers(this);
        if (Flavor.ADMIN) {
            startActivity(new Intent(this, StatsActivity.class));
            finish();
            return;
        }
        Net.setApiIdx(Prefs.apiIdx(this));
        Net.token = Prefs.token(this);
        dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
        rankMode = getIntent() != null && getIntent().getBooleanExtra("rank_mode", false);
        if (rankMode) tab = TAB_RANK;
        sig = Palette.sig(this);
        applyPalette();
        buildUi();
        showTab(rankMode ? TAB_RANK : TAB_REC);
        UpdateChecker.checkOnLaunch(this);
        playIntro();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent == null) return;
        String dock = intent.getStringExtra("dock");
        if ("0".equals(dock)) {
            search.setText("");
            showTab(TAB_REC);
        }
    }

    public View content() {
        return root;
    }

    void playEnter() {
        if (Dock.isEmbedded(this)) { if (root != null) { root.animate().cancel(); root.setTranslationX(0f); root.setAlpha(1f); } return; }
        int d = Nav.pendingEnterDir;
        boolean full = Nav.pendingFullSlide;
        Nav.pendingEnterDir = 0;
        Nav.pendingFullSlide = false;
        if (root == null) return;
        if (!full || d == 0) {
            root.animate().cancel();
            root.setTranslationX(0f);
            root.setAlpha(1f);
            return;
        }
        float w = getResources().getDisplayMetrics().widthPixels;
        Nav.enter(root, d * w);
    }

    float cardFactor(int idx) {
        float f = Math.min(1f, idx / 8f);
        return f * f * (3f - 2f * f);
    }

    void preCard(View wrap, int idx) {
        if (introActive) {
            wrap.setTranslationX(-dp(64));
            wrap.setTranslationY(0);
            wrap.setScaleX(1f);
            wrap.setScaleY(1f);
            wrap.setAlpha(0f);
            return;
        }
        float f = cardFactor(idx);
        wrap.setTranslationY(dp(34) * f);
        wrap.setScaleX(1f - 0.06f * f);
        wrap.setScaleY(1f - 0.06f * f);
    }

    void animateCard(View wrap, int idx) {
        if (introActive) {
            long elapsed = android.os.SystemClock.uptimeMillis() - introStartAt;
            long base = Math.max(0L, 320L - elapsed);
            long delay = base + Math.min(idx, 10) * 55L;
            wrap.setTranslationX(-dp(64));
            wrap.setTranslationY(0);
            wrap.setScaleX(1f);
            wrap.setScaleY(1f);
            wrap.setAlpha(0f);
            wrap.animate().translationX(0f).alpha(1f)
                    .setStartDelay(delay).setDuration(300)
                    .setInterpolator(Motion.STANDARD).start();
            return;
        }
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

    void ensureUiReady() {
        if (uiReady) return;
        uiReady = true;
        if (pendingCardAnim && !cardList.isEmpty()) {
            pendingCardAnim = false;
            for (int i = 0; i < cardList.size(); i++) {
                animateCard(cardList.get(i).wrap, i);
            }
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) ensureUiReady();
    }

    void applyPalette() {
        p = Palette.of(this);
        BG = p.bg;
        CARD = p.card;
        LINE = p.line;
        TXT = p.text;
        SUB = p.sub;
        ACC = p.accent;
        OK = p.ok;
        WARN = p.warn;
        ERR = p.err;
        GOLD = p.gold;
        DIM = p.dim;
        CHIP = p.chip;
        ONACC = p.onAccent;
    }

    // ------------------------------------------------------------------ UI

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    Drawable round(int fill, int stroke, float radius) {
        return Glass.make(this, fill, stroke, radius, false);
    }

    Drawable round(int fill, int stroke) {
        return Glass.make(this, fill, stroke, 18, true);
    }

    Drawable pill(int fill, int stroke) {
        return Glass.make(this, fill, stroke, 20, false);
    }

    Drawable outline(int color) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(0x00000000);
        g.setCornerRadius(dp(999));
        g.setStroke(Math.max(1, dp(1)), color);
        return g;
    }

    TextView tv(String text, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp < 12 ? 12 : sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Dock.isEmbedded(this) ? null : Glass.bg(this));
        root.setFitsSystemWindows(false);

        // 顶部导航区（标题+搜索+历史+标签）统一一块底色
        LinearLayout navWrap = new LinearLayout(this);
        navWrap.setOrientation(LinearLayout.VERTICAL);
        navWrap.setBackgroundColor(0x00000000);
        introNav = navWrap;

        // ---- 搜索行（主页顶部不再显示标题/图标，搜索框直接贴到状态栏下方） ----
        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setPadding(dp(16), dp(14), dp(16), dp(4));

        search = new EditText(this);
        search.setHint("搜索项目名 / 作者，或粘贴 GitHub 链接");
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
        searchRow.addView(search, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        searchBtn = tv("搜索", 13, ONACC, true);
        searchBtn.setGravity(Gravity.CENTER);
        searchBtn.setPadding(dp(16), dp(10), dp(16), dp(10));
        searchBtn.setBackground(pill(ACC, 0));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = dp(8);
        searchRow.addView(searchBtn, blp);
        PressFx.attach(searchBtn);
        searchBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                doSearch();
            }
        });
        navWrap.addView(searchRow);

        // ---- 搜索记录：标签固定，记录横向滑动，右侧渐隐 ----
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
        historyFade.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{(BG & 0x00FFFFFF), (BG | 0xFF000000)}));
        FrameLayout.LayoutParams hflp = new FrameLayout.LayoutParams(dp(26), dp(26));
        hflp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        historyWrap.addView(historyFade, hflp);
        historyLine.addView(historyWrap, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        navWrap.addView(historyLine, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // ---- 标签行 ----
        tabRow = new LinearLayout(this);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        tabRow.setGravity(Gravity.CENTER_VERTICAL);
        tabRow.setPadding(dp(16), dp(6), dp(16), dp(2));
        // ---- 标签 + 筛选按钮同一行对齐 ----
        tabRow.setPadding(0, 0, 0, 0);
        LinearLayout tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setGravity(Gravity.CENTER_VERTICAL);
        tabBar.setPadding(dp(16), dp(6), dp(16), dp(2));
        tabBar.addView(tabRow, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView aiFilterBtn = tv("AI 筛选", 12, ACC, true);
        aiFilterBtn.setPadding(dp(14), dp(7), dp(14), dp(7));
        aiFilterBtn.setBackground(outline(ACC));
        PressFx.attach(aiFilterBtn);
        aiFilterBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showAiFilterDialog();
            }
        });
        LinearLayout.LayoutParams ailp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ailp.rightMargin = dp(8);
        tabBar.addView(aiFilterBtn, ailp);
        filterToggle = tv("筛选 ▾", 12, SUB, false);
        filterToggle.setPadding(dp(14), dp(7), dp(14), dp(7));
        filterToggle.setBackground(outline(LINE));
        PressFx.attach(filterToggle);
        filterToggle.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                toggleFilter();
            }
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
        buildFilterPanel();

        // ---- 列表 ----
        scroll = new PullScrollView(this);
        scroll.setTipVisible(false);
        scroll.setOnRefreshListener(new PullScrollView.OnRefresh() {
            public void onRefresh() {
                onPullRefresh();
            }
        });
        scroll.setOnRefreshEndListener(new Runnable() {
            public void run() {
                pullRefreshing = false;
                if (pendingRecRefresh && tab == TAB_REC) {
                    pendingRecRefresh = false;
                    recBatch = Preset.recommended(MainActivity.this);
                    tabStates.remove(TAB_REC);
                    showTab(TAB_REC);
                } else {
                    pendingRecRefresh = false;
                    if (pendingFootState != -1) {
                        int st = pendingFootState;
                        String fm = pendingFootMsg;
                        pendingFootState = -1;
                        setFoot(st, fm);
                    }
                }
            }
        });
        listBox = scroll.getContent();
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(16), dp(4), dp(16), dp(104));

        final TopFadeLayout contentWrap = new TopFadeLayout(this);
        contentWrap.setFadeHeight(dp(20));
        introContent = contentWrap;
        contentWrap.addView(scroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        scroll.setOnScrollListener(new PullScrollView.OnScroll() {
            public void onScrollChanged(int l, int sy, int oldl, int oldy) {
                contentWrap.setFadeActive(sy > 0);
                checkBottom();
            }
        });
        root.addView(contentWrap, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        FrameLayout shell = new FrameLayout(this);
        shell.setBackgroundColor(0x00000000);
        shell.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        dockBar = Dock.isEmbedded(this) ? null : Dock.overlay(shell, this, Dock.HOME);
        setContentView(shell);
        if (Dock.isEmbedded(this)) Bars.embedded(this); else Bars.full(this, root);
        if (search != null) search.clearFocus();
        root.setFocusableInTouchMode(true);
        root.requestFocus();
        ui.postDelayed(new Runnable() {
            public void run() {
                ensureUiReady();
            }
        }, 500);
        paintTabs();
        paintHistory();
        if (getIntent() != null && getIntent().getBooleanExtra("intro", false)) {
            introPending = true;
            introActive = true;
            introStartAt = android.os.SystemClock.uptimeMillis();
            introNav.setAlpha(0f);
            introNav.setTranslationY(-dp(28));
            if (dockBar != null) {
                dockBar.setAlpha(0f);
                dockBar.setTranslationY(dp(76));
            }
            introContent.setAlpha(0f);
            ui.postDelayed(new Runnable() {
                public void run() {
                    introActive = false;
                }
            }, 7000);
        }
    }

    /** 主页入场：搜索栏/筛选/推荐/星榜从上方弹出，dock 从下方弹出，内容区域随后显现。 */
    void playIntro() {
        if (!introPending) return;
        introPending = false;
        android.view.animation.DecelerateInterpolator dec =
                new android.view.animation.DecelerateInterpolator();
        if (introNav != null) {
            introNav.animate().translationY(0f).alpha(1f)
                    .setStartDelay(40).setDuration(300).setInterpolator(dec).start();
        }
        if (dockBar != null) {
            dockBar.animate().translationY(0f).alpha(1f)
                    .setStartDelay(140).setDuration(340).setInterpolator(dec).start();
        }
        if (introContent != null) {
            introContent.animate().alpha(1f)
                    .setStartDelay(230).setDuration(200).setInterpolator(dec).start();
        }
    }

    void paintHistory() {
        if (historyRow == null) return;
        historyRow.removeAllViews();
        List<String> hist = Prefs.searchHistory(this);
        if (hist.isEmpty()) {
            if (historyLine != null) historyLine.setVisibility(View.GONE);
            return;
        }
        if (historyLine != null) historyLine.setVisibility(View.VISIBLE);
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
                    search.setSelection(h.length());
                    doSearch();
                }
            });
            historyRow.addView(chip, lp);
        }
        TextView clear = tv("清空", 12, SUB, false);
        clear.setPadding(dp(8), dp(4), dp(4), dp(4));
        clear.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Prefs.clearSearchHistory(MainActivity.this);
                paintHistory();
            }
        });
        historyRow.addView(clear);
    }

    void startProgressSync() {
        if (progTicking) return;
        progTicking = true;
        ui.post(new Runnable() {
            public void run() {
                if (!progTicking) return;
                java.util.Map<String, DlProgress.Row> latest = DlProgress.latestByRepo(MainActivity.this);
                for (RepoCard c : cardList) {
                    String btnTxt = c.dlBtn.getText().toString();
                    if ("准备中".equals(btnTxt) || "解压中…".equals(btnTxt)) continue;
                    // 其它页面刚开始测速选通道：本页卡片也显示“准备中”
                    if (DlProgress.isPreparing(c.full)) {
                        c.extPrep = true;
                        c.dlBtn.setText("准备中");
                        if (c.status != null) {
                            c.status.setVisibility(View.VISIBLE);
                            c.status.setTextColor(SUB);
                            c.status.setText("检测最快通道…");
                        }
                        continue;
                    }
                    if (c.extPrep) {
                        c.extPrep = false;
                        c.dlBtn.setText("下载");
                        if (c.status != null) c.status.setVisibility(View.GONE);
                    }
                    DlProgress.Row r = latest.get(c.full);
                    if (r != null && r.active()) {
                        // 别的页面（详情页等）发起的下载：这里也同步显示进度
                        c.extActive = true;
                        boolean isApkFile = r.title != null
                                && r.title.toLowerCase(java.util.Locale.ROOT).endsWith(".apk");
                        c.dlBtn.setText(isApkFile ? r.pct() + "%" : "下载中");
                        if (!"准备中".equals(c.dlBtn.getText().toString()) && c.status != null) {
                            c.status.setVisibility(View.VISIBLE);
                            c.status.setTextColor(SUB);
                            c.status.setText(isApkFile
                                    ? "下载中：" + r.title + "  " + r.pct() + "%"
                                    : "下载中：" + r.title);
                        }
                    } else if (r != null && r.status == android.app.DownloadManager.STATUS_SUCCESSFUL) {
                        File f = Prefs.apkFile(MainActivity.this, r.title);
                        if (f.exists() && f.length() > 0) {
                            Gh.Asset a = new Gh.Asset();
                            a.name = r.title;
                            String ln = r.title == null ? "" : r.title.toLowerCase();
                            int kind = 3;
                            if (ln.endsWith(".apk")) kind = 1;
                            else if (ln.endsWith(".zip")) kind = 2;
                            a.kind = kind;
                            c.curAsset = a;
                            showDoneActions(c, r.title, f);
                            if (c.status != null) {
                                c.status.setVisibility(View.VISIBLE);
                                c.status.setTextColor(OK);
                                c.status.setText("已下载 " + r.title);
                            }
                            c.extActive = false;
                        } else if (c.extActive) {
                            c.dlBtn.setText("下载");
                            c.extActive = false;
                        }
                    } else {
                        if (c.extActive && c.dlBtn.getText().toString().endsWith("%")) {
                            c.dlBtn.setText("下载");
                            if (c.status != null && c.status.getText().toString().startsWith("下载中")) {
                                c.status.setVisibility(View.GONE);
                            }
                        }
                        c.extActive = false;
                    }
                }
                ui.postDelayed(this, DlProgress.POLL_MS);
            }
        });
    }

    @Override
    protected void onPause() {
        super.onPause();
        progTicking = false;
    }

    void checkBottom() {
        View child = scroll.getChildAt(0);
        if (child == null) return;
        int remain = child.getBottom() - (scroll.getHeight() + scroll.getScrollY());
        if (remain < dp(320) && !loadingPage && hasMore && !listBoxEmpty()) loadPage();
    }

    boolean listBoxEmpty() {
        return cardList.isEmpty();
    }

    void showAiFilterDialog() {
        hideIme();
        Nav.enterForward = true;
        Nav.pendingEnterDir = 1;
        Intent i = new Intent(this, AiFilterActivity.class);
        if (search != null) i.putExtra("draft", search.getText().toString().trim());
        startActivity(i);
        overridePendingTransition(0, 0);
    }

    // ---------------- 筛选（折叠面板带动画） ----------------

    void toggleFilter() {
        if (filterPanel == null) return;
        int w = filterPanel.getWidth();
        if (w <= 0) w = getResources().getDisplayMetrics().widthPixels;
        if (!filterOpen) {
            filterOpen = true;
            filterPanel.setVisibility(View.VISIBLE);
            filterPanel.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            final int target = filterPanel.getMeasuredHeight();
            filterPanel.getLayoutParams().height = 0;
            filterPanel.requestLayout();
            ValueAnimator va = ValueAnimator.ofInt(0, target);
            va.setDuration(Motion.PANEL_MS);
            va.setInterpolator(Motion.STANDARD);
            va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator a) {
                    filterPanel.getLayoutParams().height = (Integer) a.getAnimatedValue();
                    filterPanel.requestLayout();
                }
            });
            va.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator a) {
                    filterPanel.getLayoutParams().height = LinearLayout.LayoutParams.WRAP_CONTENT;
                    filterPanel.requestLayout();
                }
            });
            va.start();
        } else {
            filterOpen = false;
            final int start = filterPanel.getHeight();
            ValueAnimator va = ValueAnimator.ofInt(start, 0);
            va.setDuration(240);
            va.setInterpolator(Motion.EXIT);
            va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator a) {
                    filterPanel.getLayoutParams().height = (Integer) a.getAnimatedValue();
                    filterPanel.requestLayout();
                }
            });
            va.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator a) {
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
        filterGroup("星标",
                new String[]{"不限", "100+", "1k+", "10k+", "50k+"},
                new int[]{0, 100, 1000, 10000, 50000}, 0);
        filterGroup("语言",
                new String[]{"全部", "Java", "Kotlin", "Python", "JavaScript", "TypeScript", "C++", "Dart", "Go", "Rust"},
                null, 1);
        filterGroup("系统",
                new String[]{"不限", "Android", "iOS", "Windows", "macOS", "Linux", "Web"},
                null, 3);
        filterGroup("更新时间",
                new String[]{"不限", "近 30 天", "近一年"},
                new int[]{0, 30, 365}, 2);
    }

    void filterGroup(String label, String[] labels, final int[] values, final int kind) {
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
            boolean on;
            if (kind == 0) on = fStars == values[i];
            else if (kind == 1) on = (i == 0 ? fLang.isEmpty() : fLang.equalsIgnoreCase(labels[i]));
            else if (kind == 2) on = fDays == values[i];
            else on = (i == 0 ? fPlatform.isEmpty() : fPlatform.equals(labels[i]));
            TextView chip = tv(labels[i], 12, on ? ACC : SUB, on);
            chip.setPadding(dp(12), dp(6), dp(12), dp(6));
            chip.setBackground(outline(on ? ACC : LINE));
            PressFx.attach(chip);
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (kind == 0) fStars = values[idx];
                    else if (kind == 1) fLang = idx == 0 ? "" : labels[idx];
                    else if (kind == 2) fDays = values[idx];
                    else fPlatform = idx == 0 ? "" : labels[idx];
                    buildFilterPanel();
                    applyFilters();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(8);
            lp.topMargin = dp(4);
            row.addView(chip, lp);
        }
        hs.addView(row);
        col.addView(hs);
    }

    boolean hasActiveFilter() {
        return fStars > 0 || !fLang.isEmpty() || !fPlatform.isEmpty() || fDays > 0;
    }

    boolean passFilter(Gh.Repo r) {
        if (r == null) return true;
        if (fStars > 0 && r.stars < fStars) return false;
        if (!fLang.isEmpty() && (r.language == null || !r.language.equalsIgnoreCase(fLang))) return false;
        if (!fPlatform.isEmpty() && !matchPlatform(r, fPlatform)) return false;
        if (fDays > 0) {
            if (r.pushedAt == null || r.pushedAt.length() < 10) return false;
            try {
                java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
                f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
                long t = f.parse(r.pushedAt.substring(0, 10)).getTime();
                if (System.currentTimeMillis() - t > (long) fDays * 86400000L) return false;
            } catch (Exception e) {
                return false;
            }
        }
        return true;
    }

    boolean matchPlatform(Gh.Repo r, String p) {
        String low = ((r.full == null ? "" : r.full) + " "
                + (r.desc == null ? "" : r.desc) + " " + (r.topics == null ? "" : r.topics)
                + " " + (r.language == null ? "" : r.language)).toLowerCase(Locale.US);
        if ("Android".equals(p)) {
            return low.contains("android") || low.contains("apk") || low.contains("android-app");
        }
        if ("iOS".equals(p)) {
            return low.contains("ios") || low.contains("iphone") || low.contains("ipad")
                    || low.contains("swiftui") || low.contains("uikit") || low.contains("objective-c")
                    || low.contains("apple");
        }
        if ("Windows".equals(p)) {
            return low.contains("windows") || low.contains("win32") || low.contains("winui")
                    || low.contains("wpf") || low.contains("winform") || low.contains(".exe")
                    || low.contains("win10") || low.contains("win11");
        }
        if ("macOS".equals(p)) {
            return low.contains("macos") || low.contains("mac os") || low.contains("osx")
                    || low.contains("mac app") || low.contains("mac-app") || low.contains("darwin");
        }
        if ("Linux".equals(p)) {
            return low.contains("linux") || low.contains("ubuntu") || low.contains("debian")
                    || low.contains("flatpak") || low.contains("appimage") || low.contains(".deb")
                    || low.contains(".rpm") || low.contains("snap package");
        }
        if ("Web".equals(p)) {
            return low.contains("web") || low.contains("pwa") || low.contains("browser")
                    || low.contains("chrome extension");
        }
        return true;
    }

    void applyFilters() {
        tabStates.clear();
        showTab(tab);
    }

    void paintTabs() {
        tabRow.removeAllViews();
        addTabChip("推荐", TAB_REC);
        addTabChip("星榜", TAB_RANK);
    }

    void addTabChip(String label, final int t) {
        boolean on = tab == t;
        TextView chip = tv(label, 13, on ? ACC : SUB, on);
        chip.setPadding(dp(16), dp(8), dp(16), dp(8));
        chip.setBackground(outline(on ? ACC : LINE));
        PressFx.attach(chip);
        chip.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (tab == t || t == TAB_SEARCH) return;
                // 顶部菜单固定在当前页面，只切换下方内容；目标标签重新加载自己的列表
                stopListScroll();
                saveTabState(tab);
                showTab(t);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        tabRow.addView(chip, lp);
    }

    // -------------------------------------------------------------- 分页

    /** 切换推荐/星榜前停止列表惯性滚动，避免旧页面的滑动惯性带到新标签。 */
    void stopListScroll() {
        if (scroll == null) return;
        ScrollStop.abort(scroll);
        scroll.scrollTo(0, 0);
        if (listBox != null) {
            listBox.animate().cancel();
            listBox.setTranslationX(0f);
        }
    }

    void resetList() {
        listGen++;
        page = 0;
        emptyPages = 0;
        hasMore = true;
        loadingPage = false;
        items.clear();
        cardList.clear();
        cardAnim = 0;
        orderIdx.clear();
        pendingFootState = -1;
        if (listBox != null) {
            listBox.animate().cancel();
            listBox.setTranslationX(0f);
        }
        listBox.removeAllViews();
        foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, dp(14), 0, dp(20));
        foot.setVisibility(View.GONE);
        listBox.addView(foot);
        footState = FOOT_LOADING;
        footMsg = "";
        if (scroll != null) scroll.scrollTo(0, 0);
    }

    void addToList(View v) {
        if (foot != null && foot.getParent() == listBox) listBox.removeView(foot);
        listBox.addView(v);
        if (foot != null) listBox.addView(foot);
    }

    void setFoot(int state, String msg) {
        footState = state;
        footMsg = msg;
        if (pullRefreshing) {
            // 下拉刷新头还在转圈时，页脚（包括“加载中/上滑加载更多”的转圈）先隐藏，
            // 等刷新头收起后再恢复，避免出现两个加载动画
            pendingFootState = state;
            pendingFootMsg = msg;
            if (foot != null) foot.setVisibility(View.GONE);
            return;
        }
        pendingFootState = -1;
        if (foot == null) return;
        foot.setVisibility(View.VISIBLE);
        foot.removeAllViews();
        if (state == FOOT_LOADING) {
            ProgressBar pb = new ProgressBar(this);
            pb.setIndeterminate(true);
            try {
                pb.setIndeterminateTintList(ColorStateList.valueOf(SUB));
            } catch (Exception ignore) {
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(20), dp(20));
            lp.rightMargin = dp(8);
            foot.addView(pb, lp);
            foot.addView(tv(msg, 12, SUB, false));
        } else if (state == FOOT_END) {
            foot.addView(tv(msg, 12, DIM, false));
        } else {
            TextView t = tv(msg + "  点我重试", 12, ERR, false);
            t.setPadding(dp(10), dp(6), dp(10), dp(6));
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    loadPage();
                }
            });
            foot.addView(t);
        }
    }

    void saveTabState(int t) {
        if (scroll == null) return;
        TabState st = new TabState();
        st.items = new ArrayList<Gh.Repo>(items);
        st.page = page;
        st.hasMore = hasMore;
        st.scrollY = scroll.getScrollY();
        st.emptyPages = emptyPages;
        st.loaded = !items.isEmpty() || page > 0;
        tabStates.put(t, st);
    }

    void showTab(int t) {
        if (t == TAB_SEARCH) return;
        final int oldTab = tab;
        stopListScroll();
        // 两个标签作为两个独立页面：切换时保存各自的列表/分页/滚动位置
        if (t != oldTab && (oldTab == TAB_REC || oldTab == TAB_RANK)) {
            saveTabState(oldTab);
        }
        tab = t;
        paintTabs();
        resetList();
        TabState saved = tabStates.get(t);
        if (saved != null && saved.loaded) {
            page = saved.page;
            hasMore = saved.hasMore;
            emptyPages = saved.emptyPages;
            if (saved.items != null) {
                for (int i = 0; i < saved.items.size(); i++) {
                    Gh.Repo r = saved.items.get(i);
                    orderIdx.put(r.full, items.size());
                    items.add(r);
                    addCard(r, t == TAB_RANK ? i + 1 : 0);
                }
            }
            if (items.isEmpty()) {
                setFoot(FOOT_END, "没有更多结果");
            } else if (hasMore) {
                setFoot(FOOT_LOADING, "上滑加载更多");
            } else {
                setFoot(FOOT_END, "— 到底了 —");
            }
            final int restoreY = saved.scrollY;
            scroll.getViewTreeObserver().addOnPreDrawListener(
                    new android.view.ViewTreeObserver.OnPreDrawListener() {
                public boolean onPreDraw() {
                    scroll.getViewTreeObserver().removeOnPreDrawListener(this);
                    scroll.scrollTo(0, Math.max(0, restoreY));
                    return true;
                }
            });
            warmCache();
            if (oldTab != t) animateListSlide(t > oldTab);
            return;
        }
        if (t == TAB_REC) {
            if (recBatch == null) recBatch = Preset.recommended(this);
            if (hasActiveFilter()) {
                loadPage();
            } else {
                for (String full : recBatch) {
                    Gh.Repo r = mkRepo(full, Preset.descOf(full), -1);
                    orderIdx.put(r.full, items.size());
                    items.add(r);
                    addCard(r, 0);
                }
                loadPresetStars(new ArrayList<RepoCard>(cardList));
                warmCache();
                loadPage();
            }
        } else {
            loadPage();
        }
        if (oldTab != t) animateListSlide(t > oldTab);
    }

    /** 从推荐/星榜切回来时，重新加载当前标签的模块列表（旧页面内容仍保存在各自页面中）。 */
    void reloadCurrentTabForEntry() {
        if (tab != TAB_REC && tab != TAB_RANK) return;
        tabStates.remove(tab);
        showTab(tab);
    }

    void animateListSlide(boolean forward) {
        if (listBox == null) return;
        float w = getResources().getDisplayMetrics().widthPixels;
        listBox.animate().cancel();
        listBox.setTranslationX(forward ? w : -w);
        listBox.animate().translationX(0f).setDuration(Motion.PANEL_MS)
                .setInterpolator(Motion.STANDARD).start();
    }

    Gh.Repo mkRepo(String full, String desc, long stars) {
        Gh.Repo r = new Gh.Repo();
        r.full = full;
        r.desc = desc == null ? "" : desc;
        r.stars = stars;
        return r;
    }

    void loadPage() {
        if (loadingPage || !hasMore) return;
        if (page >= 50) {
            hasMore = false;
            setFoot(FOOT_END, items.isEmpty() ? "没有更多结果" : "— 到底了 —");
            return;
        }
        loadingPage = true;
        setFoot(FOOT_LOADING, "加载中…");
        final int next = page + 1;
        final int curTab = tab;
        final int gen = listGen;
        final String q = searchQ;
        // 缓存优先：先把磁盘缓存里的这一页立即显示出来，网络结果回来再合并
        if (curTab == TAB_REC || curTab == TAB_RANK) {
            List<Gh.Repo> cached = Gh.cachedRank(MainActivity.this, next, PER_PAGE);
            if (cached != null) {
                cached = SafetyFilter.applyCached(MainActivity.this, cached);
                int capCached = (curTab == TAB_REC && next == 1)
                        ? Math.max(0, PER_PAGE - (recBatch == null ? 0 : recBatch.size())) : PER_PAGE;
                int addedC = 0;
                for (Gh.Repo r : cached) {
                    if (!passFilter(r)) continue;
                    if (orderIdx.containsKey(r.full)) continue;
                    if (curTab == TAB_REC && next == 1 && !hasActiveFilter()
                            && recBatch != null && recBatch.contains(r.full)) continue;
                    if (addedC >= capCached) break;
                    orderIdx.put(r.full, items.size());
                    items.add(r);
                    addCard(r, curTab == TAB_RANK ? (next - 1) * PER_PAGE + addedC + 1 : 0);
                    addedC++;
                }
                if (addedC > 0) {
                    warmCache();
                    setFoot(FOOT_LOADING, "上滑加载更多");
                }
            }
        }
        pool.execute(new Runnable() {
            public void run() {
                List<Gh.Repo> list = null;
                String err = null;
                int rawCount = 0;
                try {
                    if (curTab == TAB_SEARCH) {
                        list = Gh.search(MainActivity.this, q, next, PER_PAGE);
                        rawCount = Gh.lastRawCount();
                    } else if (curTab == TAB_RANK || curTab == TAB_REC) {
                        list = Gh.rank(MainActivity.this, true, next, PER_PAGE);
                        rawCount = list == null ? 0 : list.size();
                    }
                } catch (Exception e) {
                    err = e.getMessage() == null ? "加载失败" : e.getMessage();
                }
                if (list != null) list = SafetyFilter.reviewBlocking(MainActivity.this, list);
                final List<Gh.Repo> out = list;
                final String e2 = err;
                final int rawSize = rawCount;
                ui.post(new Runnable() {
                    public void run() {
                        if (tab != curTab || gen != listGen) return;
                        loadingPage = false;
                        if (e2 != null) {
                            setFoot(FOOT_ERR, e2);
                            scroll.finishRefresh();
                            return;
                        }
                        page = next;
                        int added = 0;
                        cardAnim = 0;
                        boolean first = page == 1;
                        int cap = (curTab == TAB_REC && first)
                                ? Math.max(0, PER_PAGE - recBatch.size()) : PER_PAGE;
                        if (out != null) {
                            for (Gh.Repo r : out) {
                                if (!passFilter(r)) continue;
                                if (orderIdx.containsKey(r.full)) continue;
                                if (curTab == TAB_REC && first && !hasActiveFilter()
                                        && recBatch != null && recBatch.contains(r.full)) continue;
                                if (added >= cap) break;
                                orderIdx.put(r.full, items.size());
                                items.add(r);
                                addCard(r, curTab == TAB_RANK ? (page - 1) * PER_PAGE + added + 1 : 0);
                                added++;
                            }
                            hasMore = rawSize >= PER_PAGE;
                        } else {
                            hasMore = false;
                        }
                        if (hasMore && added == 0) {
                            // 本页全部被筛选条件滤掉：自动继续翻页，连续 6 页没有匹配就判定结束，
                            // 避免底部一直停在“上滑加载更多”反复请求
                            if (emptyPages < 6) {
                                emptyPages++;
                                setFoot(FOOT_LOADING, "加载中…");
                                scroll.finishRefresh();
                                loadPage();
                                return;
                            }
                            hasMore = false;
                        }
                        if (added > 0) emptyPages = 0;
                        if (!hasMore) {
                            String endMsg;
                            if (items.isEmpty()) {
                                endMsg = hasActiveFilter() ? "没有符合条件的项目" : "没有更多结果";
                            } else if (hasActiveFilter() && added == 0) {
                                endMsg = "— 没有更多符合条件的项目 —";
                            } else {
                                endMsg = "— 到底了 —";
                            }
                            setFoot(FOOT_END, endMsg);
                        } else {
                            setFoot(FOOT_LOADING, "上滑加载更多");
                        }
                        scroll.finishRefresh();
                        if (added > 0) {
                            ui.postDelayed(new Runnable() {
                                public void run() {
                                    checkBottom();
                                }
                            }, 260);
                        }
                    }
                });
            }
        });
    }

    void warmCache() {
        List<String> fs = new ArrayList<String>();
        for (int i = 0; i < cardList.size() && i < 60; i++) fs.add(cardList.get(i).full);
        CacheWarmer.warm(getApplicationContext(), fs);
    }

    void rerender() {
        resetList();
        for (int i = 0; i < items.size(); i++) {
            addCard(items.get(i), tab == TAB_RANK ? i + 1 : 0);
        }
        if (hasMore) {
            setFoot(FOOT_LOADING, "上滑加载更多");
        } else {
            setFoot(FOOT_END, items.isEmpty() ? "没有更多结果" : "— 到底了 —");
        }
    }

    // -------------------------------------------------------------- 卡片

    class RepoCard {
        String full;
        LinearLayout box, wrap;
        TextView title, desc, status, dlBtn, actionBtn, saveBtn, star;
        File doneFile;
        Gh.Asset curAsset;
        String curVersion;
        int curChannel, curTry;
        boolean extActive = false, extPrep = false;
    }

    void addCard(final Gh.Repo r, int rankNo) {
        final RepoCard c = new RepoCard();
        c.full = r.full;
        long stars = r.stars;
        if (stars >= 0) Prefs.starPut(this, r.full, stars);
        else {
            stars = Prefs.starGet(this, r.full);
            if (stars < 0) stars = Preset.stars(r.full);
        }

        c.box = new LinearLayout(this);
        c.box.setOrientation(LinearLayout.VERTICAL);
        c.box.setPadding(dp(16), dp(12), dp(16), dp(12));
        c.box.setBackground(round(CARD, LINE));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        String avUrl = r.avatar;
        if (avUrl == null || avUrl.isEmpty()) {
            String ow = r.full.contains("/") ? r.full.substring(0, r.full.indexOf('/')) : "";
            if (!ow.isEmpty()) avUrl = "https://avatars.githubusercontent.com/" + ow + "?s=96";
        }
        ImageView avatar = new ImageView(this);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatar.setBackground(Glass.make(this, CARD, LINE, 8, false));
        avatar.setClipToOutline(true);
        ImageLoader.load(avatar, avUrl, dp(Design.SIZE_32), dp(Design.SIZE_32));
        LinearLayout.LayoutParams avlp = new LinearLayout.LayoutParams(dp(Design.SIZE_32), dp(Design.SIZE_32));
        avlp.rightMargin = dp(Design.SPACE_8);
        head.addView(avatar, avlp);
        String shortName = r.full.contains("/") ? r.full.substring(r.full.indexOf('/') + 1) : r.full;
        String label = rankNo > 0 ? (rankNo + ". " + shortName) : shortName;
        c.title = tv(label, 15, TXT, true);
        c.title.setSingleLine(true);
        c.title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        head.addView(c.title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView star = tv(stars >= 0 ? ("★ " + Gh.starText(stars)) : "★ …", 11, GOLD, false);
        star.setPadding(dp(4), dp(3), 0, dp(3));
        star.setVisibility(View.VISIBLE);
        head.addView(star);
        c.star = star;
        c.box.addView(head);

        TextView repoLine = tv(r.full, 11, DIM, false);
        repoLine.setSingleLine(true);
        repoLine.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        repoLine.setPadding(0, dp(3), 0, 0);
        c.box.addView(repoLine);

        String sub = r.desc == null ? "" : r.desc;
        c.desc = tv(sub.isEmpty() ? "（没有简介）" : sub, 12, SUB, false);
        c.desc.setPadding(0, dp(6), 0, 0);
        c.desc.setSingleLine(false);
        c.desc.setMinLines(2);
        c.desc.setMaxLines(2);
        c.desc.setEllipsize(TextUtils.TruncateAt.END);
        c.box.addView(c.desc);

        c.dlBtn = tv("下载", 14, ACC, true);
        c.dlBtn.setGravity(Gravity.CENTER);
        c.dlBtn.setSingleLine(true);
        c.dlBtn.setPadding(dp(10), dp(11), dp(10), dp(11));
        c.dlBtn.setBackground(round(Glass.wash(ACC), 0, 16));
        c.actionBtn = tv("安装", 14, ONACC, true);
        c.actionBtn.setGravity(Gravity.CENTER);
        c.actionBtn.setSingleLine(true);
        c.actionBtn.setPadding(dp(10), dp(11), dp(10), dp(11));
        c.actionBtn.setBackground(round(ACC, 0, 16));
        c.actionBtn.setVisibility(View.GONE);
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        btnRow.addView(c.dlBtn, dlp);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        alp.leftMargin = dp(8);
        btnRow.addView(c.actionBtn, alp);
        c.saveBtn = tv("保存", 14, ACC, true);
        c.saveBtn.setGravity(Gravity.CENTER);
        c.saveBtn.setSingleLine(true);
        c.saveBtn.setPadding(dp(10), dp(11), dp(10), dp(11));
        c.saveBtn.setBackground(round(0, LINE, 16));
        c.saveBtn.setVisibility(View.GONE);
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        sblp.leftMargin = dp(8);
        btnRow.addView(c.saveBtn, sblp);
        PressFx.attach(c.saveBtn);
        c.saveBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (c.doneFile != null && c.doneFile.exists()) startSaveFile(c.doneFile);
            }
        });
        LinearLayout.LayoutParams brp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        brp.topMargin = dp(12);
        c.box.addView(btnRow, brp);
        c.actionBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (c.doneFile == null || !c.doneFile.exists()) return;
                String nm = c.doneFile.getName().toLowerCase();
                if (nm.endsWith(".apk")) install(c.doneFile);
                else startSaveFile(c.doneFile);
            }
        });
        PressFx.attach(c.actionBtn);

        c.status = tv("", 11, SUB, false);
        c.status.setPadding(0, dp(7), 0, 0);
        c.status.setVisibility(View.GONE);
        c.box.addView(c.status);

        c.dlBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                onDownloadButton(c);
            }
        });
        c.box.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                openDetail(c.full);
            }
        });
        PressFx.attachPlain(c.box);
        c.wrap = new LinearLayout(this);
        c.wrap.setOrientation(LinearLayout.VERTICAL);
        c.wrap.addView(c.box, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wlp.bottomMargin = dp(12);
        c.wrap.setLayoutParams(wlp);
        int idx = cardAnim++;
        if (uiReady) {
            animateCard(c.wrap, idx);
        } else {
            preCard(c.wrap, idx);
            pendingCardAnim = true;
        }
        addToList(c.wrap);
        cardList.add(c);
        PressFx.attach(c.dlBtn);
    }

    void loadPresetStars(final List<RepoCard> cards) {
        final List<String> fulls = new ArrayList<String>();
        for (RepoCard c : cards) fulls.add(c.full);
        if (fulls.isEmpty()) return;
        pool.execute(new Runnable() {
            public void run() {
                Map<String, Long> m = null;
                try {
                    m = Gh.starsOf(MainActivity.this, fulls, false);
                } catch (Exception ignore) {
                }
                final Map<String, Long> fm = m;
                if (fm == null) return;
                ui.post(new Runnable() {
                    public void run() {
                        for (RepoCard c : cards) {
                            if (c.wrap == null || c.wrap.getParent() == null) continue;
                            Long v = fm.get(c.full.toLowerCase(Locale.US));
                            if (v != null && v >= 0) applyStars(c, v);
                        }
                    }
                });
            }
        });
    }

    void applyStars(RepoCard c, long stars) {
        if (c.star == null) return;
        c.star.setText("★ " + Gh.starText(stars));
        if (c.star.getVisibility() != View.VISIBLE) {
            c.star.setVisibility(View.VISIBLE);
        }
    }

    void openDetail(String full) {
        Intent i = new Intent(this, DetailActivity.class);
        i.putExtra("repo", full);
        Nav.enterForward = true;
        Nav.pendingEnterDir = 1;
        startActivity(i);
        overridePendingTransition(0, 0);
    }

    void onDownloadButton(final RepoCard c) {
        String btnTxt = c.dlBtn == null ? "" : c.dlBtn.getText().toString();
        boolean preparing = DlProgress.isPreparing(c.full) || "准备中".equals(btnTxt);
        boolean active = DlProgress.activeByRepo(this).containsKey(c.full)
                || btnTxt.endsWith("%") || (c.extActive && btnTxt.endsWith("%"));
        if (preparing || active) {
            Downloader.cancel(this, c.full);
            c.extPrep = false;
            c.extActive = false;
            c.dlBtn.setEnabled(true);
            c.dlBtn.setText("下载");
            if (c.status != null) {
                c.status.setVisibility(View.VISIBLE);
                c.status.setTextColor(SUB);
                c.status.setText("已取消下载");
            }
            return;
        }
        Downloader.pick(this, c.full, new Downloader.OnPick() {
            public void onPick(Gh.Asset a, String version) {
                startDownloadFlow(c, a, version);
            }
        });
    }

    void startDownloadFlow(final RepoCard c, final Gh.Asset a, final String version) {
        c.curAsset = a;
        c.curVersion = version;
        c.curTry = 0;
        if (c.actionBtn != null) c.actionBtn.setVisibility(View.GONE);
        if (c.saveBtn != null) c.saveBtn.setVisibility(View.GONE);
        c.status.setVisibility(View.VISIBLE);
        c.status.setTextColor(SUB);
        c.status.setText("检测最快通道…");
        c.dlBtn.setText("准备中");
        Downloader.start(this, c.full, version, a, new Downloader.StartCb() {
            public void onStart(long id, int ch) {
                active.put(id, c);
                activeAsset.put(id, a.name);
                activeTry.put(id, 0);
                activeChan.put(id, ch);
                c.curChannel = ch;
                c.status.setTextColor(SUB);
                c.status.setText("通道 " + Net.DL_NAMES[ch] + "  下载中 " + a.name);
                c.dlBtn.setText(a.isApk() ? "0%" : "下载中");
                tickDownloads();
            }

            public void onErr(String msg) {
                c.status.setTextColor(ERR);
                c.status.setText("下载失败：" + msg);
                c.dlBtn.setText("下载");
            }
        });
    }

    void showDoneActions(final RepoCard c, String name, File f) {
        if (c.actionBtn == null || f == null || !f.exists()) return;
        c.doneFile = f;
        boolean apk = name != null && name.toLowerCase().endsWith(".apk");
        c.actionBtn.setText(apk ? "安装" : "保存");
        c.actionBtn.setVisibility(View.VISIBLE);
        if (c.saveBtn != null) c.saveBtn.setVisibility(apk ? View.VISIBLE : View.GONE);
        c.dlBtn.setText("下载");
    }

    File pendingSaveFile;

    void startSaveFile(File f) {
        try {
            pendingSaveFile = f;
            FolderSave.pick(this, f, 7791);
        } catch (Exception e) {
            toast("打开保存位置失败：" + e.getMessage());
        }
    }

    @Override
    public void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 7791) return;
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

    void openZip(RepoCard c, File zip) {
        File dir = Unzip.targetDir(this, zip.getName());
        File apk = Unzip.findApk(dir, 0);
        if (apk != null && apk.exists()) {
            install(apk);
            return;
        }
        if (Unzip.isUnzipped(this, zip.getName())) {
            toast("已解压到：" + dir.getAbsolutePath());
            c.status.setVisibility(View.VISIBLE);
            c.status.setTextColor(SUB);
            c.status.setText("已解压  " + dir.getAbsolutePath());
            return;
        }
        doUnzip(c, zip);
    }

    void doUnzip(final RepoCard c, final File zip) {
        c.dlBtn.setText("解压中…");
        c.status.setVisibility(View.VISIBLE);
        c.status.setTextColor(SUB);
        c.status.setText("正在解压 " + zip.getName());
        Unzip.runAsync(this, zip, new Unzip.Cb() {
            public void done(File dir, int files, File apk) {
                c.dlBtn.setText(apk != null ? "安装" : "已解压");
                c.status.setTextColor(OK);
                c.status.setText("解压出 " + files + " 个文件  " + dir.getAbsolutePath());
                if (apk != null) install(apk);
            }

            public void fail(String msg) {
                c.dlBtn.setText("解压");
                c.status.setTextColor(ERR);
                c.status.setText("解压失败：" + msg);
            }
        });
    }

    // ------------------------------------------------------------- 下载进度

    void tickDownloads() {
        if (ticking) return;
        ticking = true;
        ui.post(new Runnable() {
            public void run() {
                if (active.isEmpty()) {
                    ticking = false;
                    return;
                }
                long[] ids = new long[active.size()];
                int k = 0;
                for (Long id : active.keySet()) ids[k++] = id;
                Cursor cur = null;
                java.util.HashSet<Long> foundIds = new java.util.HashSet<Long>();
                try {
                    cur = dm.query(new DownloadManager.Query().setFilterById(ids));
                    if (cur != null) {
                        while (cur.moveToNext()) {
                            long id = cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_ID));
                            foundIds.add(id);
                            int st = cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                            long done = cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                            long total = cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                            RepoCard c = active.get(id);
                            String assetName = activeAsset.get(id);
                            if (c == null) continue;
                            if (st == DownloadManager.STATUS_SUCCESSFUL) {
                                active.remove(id);
                                activeAsset.remove(id);
                                activeTry.remove(id);
                                activeChan.remove(id);
                                boolean apk = c.curAsset != null && c.curAsset.isApk();
                                File doneF = Prefs.apkFile(MainActivity.this, assetName);
                                showDoneActions(c, assetName, doneF);
                                c.status.setTextColor(OK);
                                c.status.setText("已下载 " + assetName);
                                toast("下载完成：" + assetName);
                                if (apk && Prefs.autoInstall(MainActivity.this) && doneF.exists()) {
                                    install(doneF);
                                }
                            } else if (st == DownloadManager.STATUS_FAILED) {
                                int att = activeTry.containsKey(id) ? activeTry.get(id) : 0;
                                int ch = activeChan.containsKey(id) ? activeChan.get(id) : channel;
                                active.remove(id);
                                activeAsset.remove(id);
                                activeTry.remove(id);
                                activeChan.remove(id);
                                if (att < 2) {
                                    int next = (ch + 1) % Net.DL_NAMES.length;
                                    c.status.setTextColor(WARN);
                                    c.status.setText(Net.DL_NAMES[ch] + " 失败，换 " + Net.DL_NAMES[next] + " 重试");
                                    retryDownload(c, next, att + 1);
                                    continue;
                                }
                                int reason = cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON));
                                c.dlBtn.setText("下载");
                                c.status.setTextColor(ERR);
                                c.status.setText("下载失败（" + reasonText(reason) + "），再点一次重试");
                            } else {
                                boolean apkFile = c.curAsset != null && c.curAsset.isApk();
                                if (!apkFile) {
                                    c.dlBtn.setText("下载中");
                                } else {
                                    long fallback = Prefs.dlSize(MainActivity.this, id);
                                    int pct = DlProgress.percent(done, total, fallback);
                                    c.dlBtn.setText(pct + "%");
                                }
                            }
                        }
                    }
                } catch (Exception ignore) {
                } finally {
                    if (cur != null) cur.close();
                }
                // 用户取消后系统下载记录被删除：清掉本地映射并恢复按钮
                for (Long aid : new ArrayList<Long>(active.keySet())) {
                    if (foundIds.contains(aid)) continue;
                    RepoCard gc = active.remove(aid);
                    activeAsset.remove(aid);
                    activeTry.remove(aid);
                    activeChan.remove(aid);
                    if (gc != null && gc.dlBtn != null) {
                        String gt = gc.dlBtn.getText().toString();
                        if (gt.endsWith("%") || "准备中".equals(gt) || "下载中".equals(gt)) gc.dlBtn.setText("下载");
                        if (gc.status != null) {
                            gc.status.setTextColor(SUB);
                            gc.status.setText("已取消下载");
                        }
                    }
                }
                if (active.isEmpty()) {
                    ticking = false;
                } else {
                    ui.postDelayed(this, DlProgress.POLL_MS);
                }
            }
        });
    }

    void retryDownload(final RepoCard c, final int ch, final int attempt) {
        if (c.curAsset == null) return;
        pool.execute(new Runnable() {
            public void run() {
                long id = -1;
                String err = null;
                try {
                    id = Downloader.enqueue(MainActivity.this, c.full, c.curVersion, c.curAsset, ch);
                } catch (Exception e) {
                    err = e.getMessage();
                }
                final long fid = id;
                final String ferr = err;
                ui.post(new Runnable() {
                    public void run() {
                        if (ferr != null) {
                            c.status.setTextColor(ERR);
                            c.status.setText("重试失败：" + ferr);
                            return;
                        }
                        active.put(fid, c);
                        activeAsset.put(fid, c.curAsset.name);
                        activeTry.put(fid, attempt);
                        activeChan.put(fid, ch);
                        tickDownloads();
                    }
                });
            }
        });
    }

    String reasonText(int r) {
        switch (r) {
            case DownloadManager.ERROR_INSUFFICIENT_SPACE:
                return "空间不足";
            case DownloadManager.ERROR_HTTP_DATA_ERROR:
            case DownloadManager.ERROR_UNHANDLED_HTTP_CODE:
                return "网络中断或被拦截";
            case DownloadManager.ERROR_TOO_MANY_REDIRECTS:
                return "跳转过多";
            case DownloadManager.ERROR_CANNOT_RESUME:
                return "无法续传";
            case DownloadManager.ERROR_FILE_ALREADY_EXISTS:
                return "文件已存在";
            default:
                return "错误码 " + r;
        }
    }

    void install(File f) {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            toast("请允许安装未知来源应用");
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception ignore) {
                toast("请在系统设置里开启「安装未知应用」");
            }
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(Prefs.uriFor(this, f), "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            toast("无法打开安装器：" + e.getMessage());
        }
    }

    // --------------------------------------------------------- 搜索

    void doSearch() {
        String raw = search.getText().toString().trim();
        if (raw.isEmpty()) {
            toast("输入项目名、作者或 GitHub 链接");
            return;
        }
        hideIme();
        if ("人数统计jjm".equals(raw) || "后台测试jjm".equals(raw)) {
            search.setText("");
            Nav.enterForward = true;
            Nav.pendingEnterDir = 1;
            startActivity(new Intent(this, StatsActivity.class));
            overridePendingTransition(0, 0);
            return;
        }
        if ("测试更新弹窗jjm".equals(raw)) {
            search.setText("");
            UpdateChecker.showTestDialog(this);
            return;
        }
        String q = GithubLink.normalize(raw);
        if (Gh.containsBlockWord(q)) {
            toast("无结果");
            return;
        }
        if (!q.equals(raw)) {
            search.setText(q);
            search.setSelection(search.getText().length());
        }
        searchRaw = q;
        Prefs.addSearchHistory(this, q);
        paintHistory();
        Nav.enterForward = true;
        Nav.pendingEnterDir = 1;
        Intent i = new Intent(this, SearchActivity.class);
        i.putExtra("q", q);
        startActivity(i);
        overridePendingTransition(0, 0);
    }

    void onPullRefresh() {
        pullRefreshing = true;
        if (tab == TAB_REC) {
            Prefs.clearRankCache(this);
            tabStates.remove(TAB_REC);
            pendingRecRefresh = true;
            scroll.finishRefresh();
            return;
        } else if (tab == TAB_SEARCH) {
            if (searchQ == null || searchQ.isEmpty()) {
                scroll.finishRefresh();
                return;
            }
            resetList();
            loadPage();
        } else if (tab == TAB_RANK) {
            Prefs.clearRankCache(this);
            tabStates.remove(TAB_RANK);
            resetList();
            loadPage();
        }
        scroll.finishRefresh();
    }

    // ------------------------------------------------------------ misc

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    void hideIme() {
        try {
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
            android.view.inputmethod.InputMethodManager im =
                    (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null) im.hideSoftInputFromWindow(search.getWindowToken(), 0);
        } catch (Exception ignore) {
        }
    }

    void hideImeOnResume() {
        try {
            if (search != null && search.hasFocus()) {
                search.clearFocus();
                if (root != null) root.requestFocus();
            }
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                    | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
            getWindow().setAttributes(lp);
            android.view.inputmethod.InputMethodManager im =
                    (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null && root != null) im.hideSoftInputFromWindow(root.getWindowToken(), 0);
        } catch (Exception ignore) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!sig.equals(Palette.sig(this))) {
            recreate();
            return;
        }
        channel = Prefs.channel(this);
        Net.token = Prefs.token(this);
        hideImeOnResume();
        tickDownloads();
        startProgressSync();
        playEnter();
        long last = Prefs.lastRotate(this);
        if (System.currentTimeMillis() - last > 5 * 60 * 1000L) {
            recBatch = null;
            tabStates.remove(TAB_REC);
            if (tab == TAB_REC) showTab(TAB_REC);
        }
    }

    @Override
    public void onBackPressed() {
        if (tab == TAB_SEARCH || tab == TAB_RANK) {
            search.setText("");
            showTab(TAB_REC);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        pool.shutdownNow();
        ui.removeCallbacksAndMessages(null);
    }
}
