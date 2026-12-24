package cc.ghstore;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 搜索结果独立页：平常不显示，只在发起搜索时进入。 */
public class SearchActivity extends Activity {

    Palette p;
    int BG, CARD, LINE, TXT, SUB, ACC, OK, WARN, ERR, GOLD, DIM, ONACC;

    String query = "";
    LinearLayout root, listBox, foot;
    PullScrollView scroll;
    EditText search;
    TextView searchBtn;
    DownloadManager dm;
    final Handler ui = new Handler(Looper.getMainLooper());
    final ExecutorService pool = Executors.newFixedThreadPool(6);
    final Map<Long, RepoCard> active = new HashMap<Long, RepoCard>();
    final Map<Long, String> activeAsset = new HashMap<Long, String>();
    final Map<Long, Integer> activeTry = new HashMap<Long, Integer>();
    final Map<Long, Integer> activeChan = new HashMap<Long, Integer>();

    List<Gh.Repo> items = new ArrayList<Gh.Repo>();
    List<RepoCard> cardList = new ArrayList<RepoCard>();
    int cardAnim = 0;
    boolean uiReady = false, pendingCardAnim = false;
    boolean progTicking = false;
    int page = 0;
    boolean hasMore = true, loadingPage = false, ticking = false;

    int fStars = 0, fDays = 0, emptyPages = 0, listGen = 0;
    int fSortIdx = 0, fOrderIdx = 0;
    String fLang = "", fPlatform = "";
    boolean filterOpen = false;
    TextView filterToggle, sortBtn;
    LinearLayout filterPanel, sortPanel, groupParent;
    boolean sortOpen = false;
    String sig = "";
    String footMsg = "";
    int footState = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        query = getIntent() == null ? "" : (getIntent().getStringExtra("q") == null ? "" : getIntent().getStringExtra("q"));
        query = GithubLink.normalize(query);
        if (query.trim().isEmpty()) {
            finish();
            return;
        }
        Net.token = Prefs.token(this);
        dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
        loadPalette();
        buildUi();
        loadPage();
        enterAnim();
    }

    void loadPalette() {
        p = Palette.of(this);
        BG = p.bg; CARD = p.card; LINE = p.line; TXT = p.text; SUB = p.sub;
        ACC = p.accent; OK = p.ok; WARN = p.warn; ERR = p.err; GOLD = p.gold; DIM = p.dim;
        ONACC = p.onAccent;
        sig = Palette.sig(this);
    }

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    Drawable round(int fill, int stroke, float r) {
        return Glass.make(this, fill, stroke, r, true);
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

    TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp < 12 ? 12 : sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Glass.bg(this));
        root.setFitsSystemWindows(false);

        FrameLayout top = new FrameLayout(this);
        top.setBackgroundColor(0x00000000);
        top.setPadding(dp(14), dp(12), dp(14), dp(2));
        TextView back = tv("‹ 返回", 15, TXT, false);
        back.setPadding(dp(4), dp(6), dp(12), dp(6));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        });
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        top.addView(back, blp);
        TextView title = tv("搜索结果", 19, TXT, true);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        tlp.gravity = Gravity.CENTER;
        top.addView(title, tlp);
        root.addView(top);

        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setBackgroundColor(0x00000000);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setPadding(dp(16), dp(8), dp(16), dp(4));
        search = new EditText(this);
        search.setHint("搜索项目名 / 作者，或粘贴 GitHub 链接");
        search.setHintTextColor(SUB);
        search.setTextColor(TXT);
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        search.setSingleLine(true);
        search.setText(query);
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
        PressFx.attach(searchBtn);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = dp(8);
        searchRow.addView(searchBtn, slp);
        searchBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                doSearch();
            }
        });
        root.addView(searchRow);

        // ---- 筛选（默认折叠，点击展开/收起带动画） ----
        LinearLayout filterBar = new LinearLayout(this);
        filterBar.setBackgroundColor(0x00000000);
        filterBar.setOrientation(LinearLayout.HORIZONTAL);
        filterBar.setGravity(Gravity.CENTER_VERTICAL);
        filterBar.setPadding(dp(16), dp(2), dp(16), dp(2));
        TextView downBtn = tv("下载", 12, SUB, false);
        downBtn.setGravity(Gravity.CENTER);
        downBtn.setSingleLine(true);
        downBtn.setPadding(0, 0, 0, 0);
        downBtn.setBackground(pill(CARD, LINE));
        PressFx.attach(downBtn);
        downBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Nav.enterForward = true;
                Nav.pendingEnterDir = 1;
                Intent di = new Intent(SearchActivity.this, DownloadActivity.class);
                di.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                startActivity(di);
                overridePendingTransition(0, 0);
            }
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(66), dp(32));
        filterBar.addView(downBtn, dlp);
        View fspace = new View(this);
        filterBar.addView(fspace, new LinearLayout.LayoutParams(0, dp(1), 1f));
        sortBtn = tv("排序 ▾", 12, SUB, false);
        sortBtn.setGravity(Gravity.CENTER);
        sortBtn.setSingleLine(true);
        sortBtn.setPadding(0, 0, 0, 0);
        sortBtn.setBackground(pill(CARD, LINE));
        PressFx.attach(sortBtn);
        sortBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { toggleSort(); }
        });
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(dp(66), dp(32));
        sblp.rightMargin = dp(8);
        filterBar.addView(sortBtn, sblp);
        updateSortBtn();
        filterToggle = tv("筛选 ▾", 12, SUB, false);
        filterToggle.setGravity(Gravity.CENTER);
        filterToggle.setSingleLine(true);
        filterToggle.setPadding(0, 0, 0, 0);
        filterToggle.setBackground(outline(LINE));
        PressFx.attach(filterToggle);
        filterToggle.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                toggleFilter();
            }
        });
        filterBar.addView(filterToggle, new LinearLayout.LayoutParams(dp(66), dp(32)));
        root.addView(filterBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        filterPanel = new LinearLayout(this);
        filterPanel.setOrientation(LinearLayout.VERTICAL);
        filterPanel.setVisibility(View.GONE);
        root.addView(filterPanel, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0));
        buildFilterPanel();

        sortPanel = new LinearLayout(this);
        sortPanel.setOrientation(LinearLayout.VERTICAL);
        sortPanel.setVisibility(View.GONE);
        root.addView(sortPanel, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0));
        buildSortPanel();

        scroll = new PullScrollView(this);
        scroll.setTipVisible(false);
        scroll.setOnRefreshListener(new PullScrollView.OnRefresh() {
            public void onRefresh() {
                resetList();
                loadPage();
            }
        });
        listBox = scroll.getContent();
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(Design.SPACE_16), dp(Design.SPACE_4),
                dp(Design.SPACE_16), dp(Design.SPACE_24));
        final TopFadeLayout listWrap = new TopFadeLayout(this);
        listWrap.setFadeHeight(dp(20));
        listWrap.addView(scroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        root.addView(listWrap, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        scroll.setOnScrollListener(new PullScrollView.OnScroll() {
            public void onScrollChanged(int l, int sy, int oldl, int oldy) {
                listWrap.setFadeActive(sy > 0);
                checkBottom();
            }
        });

        FrameLayout shell = new FrameLayout(this);
        shell.setBackgroundColor(0x00000000);
        shell.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(shell);
        Bars.full(this, root);
        ui.postDelayed(new Runnable() {
            public void run() {
                uiReady = true;
                if (pendingCardAnim && !cardList.isEmpty()) {
                    pendingCardAnim = false;
                    for (int i = 0; i < cardList.size(); i++) animateCard(cardList.get(i).wrap, i);
                }
            }
        }, 500);
    }

    void enterAnim() {
        int d = Nav.pendingEnterDir;
        if (d == 0) d = 1;
        else Nav.pendingEnterDir = 0;
        float w = getResources().getDisplayMetrics().widthPixels;
        Nav.enter(root, d * w);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && !uiReady) {
            uiReady = true;
            if (pendingCardAnim && !cardList.isEmpty()) {
                pendingCardAnim = false;
                for (int i = 0; i < cardList.size(); i++) animateCard(cardList.get(i).wrap, i);
            }
        }
    }

    float cardFactor(int idx) {
        float f = Math.min(1f, idx / 8f);
        return f * f * (3f - 2f * f);
    }

    void animateCard(View wrap, int idx) {
        float f = cardFactor(idx);
        if (f <= 0.02f) {
            wrap.setTranslationY(0);
            wrap.setScaleX(1f);
            wrap.setScaleY(1f);
            return;
        }
        long delay = Math.min(idx, 10) * 80L;
        Springs.y(wrap, dp(34) * f, 0, delay, 260f, 22f, null);
        Springs.scale(wrap, 1f - 0.06f * f, 1f, delay, 240f, 22f, null);
    }

    void preCard(View wrap, int idx) {
        float f = cardFactor(idx);
        wrap.setTranslationY(dp(34) * f);
        wrap.setScaleX(1f - 0.06f * f);
        wrap.setScaleY(1f - 0.06f * f);
    }

    // ---------------- 筛选（折叠面板带动画） ----------------

    void toggleFilter() {
        if (filterPanel == null) return;
        if (!filterOpen && sortOpen) toggleSort();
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

    void buildSortPanel() {
        if (sortPanel == null) return;
        sortPanel.removeAllViews();
        sortPanel.setPadding(dp(16), dp(2), dp(16), dp(8));
        groupParent = sortPanel;
        filterGroup("排序方式",
                new String[]{"最佳匹配", "最多星标", "最多 Fork", "最近更新", "最近发布"},
                null, 4);
        if (fSortIdx > 0) {
            filterGroup("顺序", new String[]{"降序", "升序"}, new int[]{0, 1}, 5);
        }
        groupParent = null;
    }

    void toggleSort() {
        if (sortPanel == null) return;
        if (!sortOpen && filterOpen) toggleFilter();
        int w = sortPanel.getWidth();
        if (w <= 0) w = getResources().getDisplayMetrics().widthPixels;
        if (!sortOpen) {
            sortOpen = true;
            sortPanel.setVisibility(View.VISIBLE);
            sortPanel.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            final int target = sortPanel.getMeasuredHeight();
            sortPanel.getLayoutParams().height = 0;
            sortPanel.requestLayout();
            ValueAnimator va = ValueAnimator.ofInt(0, target);
            va.setDuration(Motion.PANEL_MS);
            va.setInterpolator(Motion.STANDARD);
            va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator a) {
                    sortPanel.getLayoutParams().height = (Integer) a.getAnimatedValue();
                    sortPanel.requestLayout();
                }
            });
            va.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator a) {
                    sortPanel.getLayoutParams().height = LinearLayout.LayoutParams.WRAP_CONTENT;
                    sortPanel.requestLayout();
                }
            });
            va.start();
        } else {
            sortOpen = false;
            final int start = sortPanel.getHeight();
            ValueAnimator va = ValueAnimator.ofInt(start, 0);
            va.setDuration(240);
            va.setInterpolator(Motion.EXIT);
            va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator a) {
                    sortPanel.getLayoutParams().height = (Integer) a.getAnimatedValue();
                    sortPanel.requestLayout();
                }
            });
            va.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator a) {
                    sortPanel.getLayoutParams().height = 0;
                    sortPanel.setVisibility(View.GONE);
                    sortPanel.requestLayout();
                }
            });
            va.start();
        }
        updateSortBtn();
    }

    String sortKey() {
        if (fSortIdx == 1) return "stars";
        if (fSortIdx == 2) return "forks";
        if (fSortIdx >= 3) return "updated";
        return "";
    }

    String orderKey() { return fOrderIdx == 1 ? "asc" : "desc"; }

    void filterGroup(String label, String[] labels, final int[] values, final int kind) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(6);
        (groupParent != null ? groupParent : filterPanel).addView(col, clp);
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
            else if (kind == 4) on = fSortIdx == i;
            else if (kind == 5) on = fOrderIdx == i;
            else on = (i == 0 ? fPlatform.isEmpty() : fPlatform.equals(labels[i]));
            TextView chip = tv(labels[i], 12, on ? ACC : SUB, on);
            chip.setPadding(dp(12), dp(6), dp(12), dp(6));
            chip.setBackground(on ? pill(Glass.wash(ACC), 0) : pill(CARD, LINE));
            PressFx.attach(chip);
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (kind == 0) fStars = values[idx];
                    else if (kind == 1) fLang = idx == 0 ? "" : labels[idx];
                    else if (kind == 2) fDays = values[idx];
                    else if (kind == 4) fSortIdx = idx;
                    else if (kind == 5) fOrderIdx = idx;
                    else fPlatform = idx == 0 ? "" : labels[idx];
                    if (kind == 4 || kind == 5) buildSortPanel();
                    else buildFilterPanel();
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
        return fStars > 0 || !fLang.isEmpty() || !fPlatform.isEmpty() || fDays > 0
                || fSortIdx > 0 || fOrderIdx > 0;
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
        updateSortBtn();
        resetList();
        loadPage();
    }

    void updateSortBtn() {
        if (sortBtn == null) return;
        sortBtn.setText(sortOpen ? "排序 ▴" : "排序 ▾");
    }

    void doSearch() {
        String raw = search.getText().toString().trim();
        String q = GithubLink.normalize(raw);
        if (q.isEmpty()) {
            toast("输入仓库或项目名称");
            return;
        }
        if (!q.equals(raw)) {
            search.setText(q);
            search.setSelection(search.getText().length());
        }
        hideIme();
        if ("人数统计jjm".equals(q) || "后台测试jjm".equals(q)) {
            Nav.enterForward = true;
            Nav.pendingEnterDir = 1;
            startActivity(new Intent(this, StatsActivity.class));
            overridePendingTransition(0, 0);
            return;
        }
        Prefs.addSearchHistory(this, q);
        query = q;
        resetList();
        loadPage();
    }

    void hideIme() {
        try {
            android.view.inputmethod.InputMethodManager im =
                    (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null) im.hideSoftInputFromWindow(search.getWindowToken(), 0);
        } catch (Exception ignore) {
        }
    }

    void resetList() {
        listGen++;
        emptyPages = 0;
        page = 0;
        hasMore = true;
        loadingPage = false;
        cardAnim = 0;
        items.clear();
        cardList.clear();
        listBox.removeAllViews();
        foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, dp(14), 0, dp(20));
        foot.setVisibility(View.GONE);
        listBox.addView(foot);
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
        if (foot == null) return;
        foot.setVisibility(View.VISIBLE);
        foot.removeAllViews();
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, 0, 0, 0);
        if (state == 0) {
            boolean empty = items.isEmpty();
            ProgressBar pb = new ProgressBar(this);
            pb.setIndeterminate(true);
            try {
                pb.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(empty ? ACC : SUB));
            } catch (Exception ignore) {
            }
            if (empty) {
                // 列表为空时在内容区居中显示较大的加载动画，等待过程更明显
                foot.setOrientation(LinearLayout.VERTICAL);
                foot.setPadding(0, dp(40), 0, dp(40));
                foot.addView(pb, new LinearLayout.LayoutParams(dp(34), dp(34)));
                TextView tvMsg = tv(msg, 13, SUB, false);
                LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                mlp.topMargin = dp(12);
                foot.addView(tvMsg, mlp);
            } else {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(20), dp(20));
                lp.rightMargin = dp(8);
                foot.addView(pb, lp);
                foot.addView(tv(msg, 12, SUB, false));
            }
        } else if (state == 1) {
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

    void loadPage() {
        if (Gh.containsBlockWord(query)) {
            loadingPage = false;
            hasMore = false;
            items.clear();
            cardList.clear();
            listBox.removeAllViews();
            setFoot(1, "无结果");
            scroll.finishRefresh();
            return;
        }
        if (loadingPage || !hasMore) return;
        loadingPage = true;
        setFoot(0, "加载中…");
        final int next = page + 1;
        final String q = query;
        final int gen = listGen;

        // 缓存优先：先把上次的搜索结果立即显示出来（不等待网络）
        if (!q.matches("^[\\w.-]+/[\\w.-]+$")) {
            List<Gh.Repo> cached = Gh.cachedSearch(this, q, next, 20,
                    sortKey(), orderKey(), fLang, fStars, fDays);
            if (cached != null) {
                cached = SafetyFilter.applyCached(this, cached);
                for (Gh.Repo r : cached) {
                    if (!passFilter(r)) continue;
                    if (containsFull(r.full)) continue;
                    items.add(r);
                    addCard(r, 0);
                }
                if (!items.isEmpty()) {
                    setFoot(0, "上滑加载更多");
                    warmCache();
                }
            }
        }

        final java.util.concurrent.atomic.AtomicBoolean fullDone =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        final boolean exactRepo = q.matches("^[\\w.-]+/[\\w.-]+$");
        // 3 秒内没有加载出结果时，先用 10 条小请求把前 10 个结果尽快给用户；满结果返回后继续补齐
        final Runnable fallback = new Runnable() {
            public void run() {
                if (gen != listGen || fullDone.get() || !loadingPage || !items.isEmpty()) return;
                pool.execute(new Runnable() {
                    public void run() {
                        List<Gh.Repo> first = null;
                        try {
                            first = Gh.search(SearchActivity.this, q, 1, 10,
                                    sortKey(), orderKey(), fLang, fStars, fDays);
                        } catch (Exception ignore) {
                        }
                        if (first != null) first = SafetyFilter.reviewBlocking(SearchActivity.this, first);
                        final List<Gh.Repo> ff = first;
                        ui.post(new Runnable() {
                            public void run() {
                                if (gen != listGen || ff == null || ff.isEmpty()) return;
                                // 完整结果可能已经先到，避免重复追加
                                int before = items.size();
                                cardAnim = 0;
                                for (Gh.Repo r : ff) {
                                    if (!passFilter(r)) continue;
                                    if (containsFull(r.full)) continue;
                                    items.add(r);
                                    addCard(r, 0);
                                }
                                if (items.size() > before) setFoot(0, "正在继续加载更多…");
                            }
                        });
                    }
                });
            }
        };
        if (next == 1 && !exactRepo) ui.postDelayed(fallback, 3000);

        pool.execute(new Runnable() {
            public void run() {
                List<Gh.Repo> list = null;
                String err = null;
                int rawCount = 0;
                try {
                    if (exactRepo) {
                        List<Gh.Repo> one = new ArrayList<Gh.Repo>();
                        Gh.Repo live = null;
                        try {
                            live = Gh.repoInfo(q);
                        } catch (Exception ignore) {
                        }
                        if (live != null) {
                            one.add(live);
                        } else {
                            Gh.Repo r = new Gh.Repo();
                            r.full = q;
                            r.desc = Preset.descOf(q);
                            long st = Prefs.starGet(SearchActivity.this, q);
                            if (st < 0) st = Preset.stars(q);
                            r.stars = st;
                            String owner = q.contains("/") ? q.substring(0, q.indexOf('/')) : "";
                            if (!owner.isEmpty()) r.avatar = "https://avatars.githubusercontent.com/" + owner + "?s=96";
                            one.add(r);
                        }
                        list = one;
                    } else {
                        // 直接请求完整一页（20 条）：如果能在 3 秒内返回就一次性全部显示，不再分段等待
                        list = Gh.search(SearchActivity.this, q, next, 20,
                                sortKey(), orderKey(), fLang, fStars, fDays);
                        rawCount = Gh.lastRawCount();
                    }
                } catch (Exception e) {
                    err = e.getMessage() == null ? "搜索失败" : e.getMessage();
                }
                if (list != null) list = SafetyFilter.reviewBlocking(SearchActivity.this, list);
                fullDone.set(true);
                final List<Gh.Repo> out = list;
                final String e2 = err;
                final int rawSize = rawCount;
                ui.post(new Runnable() {
                    public void run() {
                        if (next == 1 && !exactRepo) ui.removeCallbacks(fallback);
                        if (gen != listGen) return;
                        loadingPage = false;
                        if (e2 != null) {
                            setFoot(2, e2);
                            scroll.finishRefresh();
                            return;
                        }
                        page = next;
                        int added = 0;
                        cardAnim = 0;
                        if (out != null) {
                            for (Gh.Repo r : out) {
                                if (!passFilter(r)) continue;
                                if (containsFull(r.full)) continue;
                                items.add(r);
                                addCard(r, 0);
                                added++;
                            }
                            hasMore = rawSize >= 20;
                        } else {
                            hasMore = false;
                        }
                        if (hasMore && added == 0) {
                            if (emptyPages < 6) {
                                emptyPages++;
                                setFoot(0, "加载中…");
                                scroll.finishRefresh();
                                loadPage();
                                return;
                            }
                            hasMore = false;
                        }
                        if (added > 0) emptyPages = 0;
                        if (items.isEmpty()) {
                            setFoot(1, hasActiveFilter() ? "没有符合条件的项目" : "没有找到相关项目");
                        } else if (!hasMore) {
                            setFoot(1, hasActiveFilter() && added == 0
                                    ? "— 没有更多符合条件的项目 —" : "— 到底了 —");
                        } else {
                            setFoot(0, "上滑加载更多");
                        }
                        scroll.finishRefresh();
                        if (added > 0) {
                            warmCache();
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

    void startProgressSync() {
        if (progTicking) return;
        progTicking = true;
        ui.post(new Runnable() {
            public void run() {
                if (!progTicking) return;
                java.util.Map<String, DlProgress.Row> latest = DlProgress.latestByRepo(SearchActivity.this);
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
                        c.extActive = true;
                        boolean isApkFile = r.title != null
                                && r.title.toLowerCase(java.util.Locale.ROOT).endsWith(".apk");
                        c.dlBtn.setText(isApkFile ? r.pct() + "%" : "下载中");
                        if (c.status != null) {
                            c.status.setVisibility(View.VISIBLE);
                            c.status.setTextColor(SUB);
                            c.status.setText(isApkFile
                                    ? "下载中：" + r.title + "  " + r.pct() + "%"
                                    : "下载中：" + r.title);
                        }
                    } else if (r != null && r.status == android.app.DownloadManager.STATUS_SUCCESSFUL) {
                        File f = Prefs.apkFile(SearchActivity.this, r.title);
                        if (f.exists() && f.length() > 0) {
                            Gh.Asset a = new Gh.Asset();
                            a.name = r.title;
                            String ln = r.title == null ? "" : r.title.toLowerCase();
                            int kind = 3;
                            if (ln.endsWith(".apk")) kind = 1;
                            else if (ln.endsWith(".zip")) kind = 2;
                            a.kind = kind;
                            c.curAsset = a;
                            c.doneFile = f;
                            if (c.saveBtn != null) c.saveBtn.setVisibility(View.VISIBLE);
                            c.dlBtn.setText(kind == 2 ? "解压" : (kind == 1 ? "安装" : "打开"));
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

    boolean containsFull(String full) {
        for (Gh.Repo r : items) {
            if (r.full != null && r.full.equals(full)) return true;
        }
        return false;
    }

    void warmCache() {
        List<String> fs = new ArrayList<String>();
        for (int i = 0; i < cardList.size() && i < 60; i++) fs.add(cardList.get(i).full);
        CacheWarmer.warm(getApplicationContext(), fs);
    }


    void checkBottom() {
        View child = scroll.getChildAt(0);
        if (child == null) return;
        int remain = child.getBottom() - (scroll.getHeight() + scroll.getScrollY());
        if (remain < dp(320) && !loadingPage && hasMore && !cardList.isEmpty()) loadPage();
    }

    // ------------------------- 卡片 -------------------------
    class RepoCard {
        String full;
        LinearLayout box, wrap;
        TextView title, desc, status, dlBtn, saveBtn;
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
        c.box.setBackground(round(CARD, LINE, 18));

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
        c.title = tv(shortName, 15, TXT, true);
        c.title.setSingleLine(true);
        c.title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        head.addView(c.title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView star = tv(stars >= 0 ? ("★ " + Gh.starText(stars)) : "★ …", 11, GOLD, false);
        star.setPadding(dp(4), dp(3), 0, dp(3));
        star.setVisibility(View.VISIBLE);
        head.addView(star);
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
        c.dlBtn.setPadding(dp(10), dp(11), dp(10), dp(11));
        c.dlBtn.setBackground(round(Glass.wash(ACC), 0, 16));
        c.saveBtn = tv("保存", 14, ACC, true);
        c.saveBtn.setGravity(Gravity.CENTER);
        c.saveBtn.setPadding(dp(10), dp(11), dp(10), dp(11));
        c.saveBtn.setBackground(round(0, LINE, 16));
        c.saveBtn.setVisibility(View.GONE);
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.addView(c.dlBtn, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        sblp.leftMargin = dp(8);
        btnRow.addView(c.saveBtn, sblp);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(11);
        c.box.addView(btnRow, dlp);
        PressFx.attach(c.saveBtn);
        c.saveBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (c.doneFile != null && c.doneFile.exists()) startSaveFile(c.doneFile);
            }
        });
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
        PressFx.attach(c.dlBtn);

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
    }

    static final int REQ_SAVE = 7793;
    File pendingSaveFile;

    void startSaveFile(File f) {
        try {
            pendingSaveFile = f;
            FolderSave.pick(this, f, REQ_SAVE);
        } catch (Exception e) {
            toast("打开保存位置失败：" + e.getMessage());
        }
    }

    @Override
    public void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_SAVE) return;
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
        if (c.curAsset != null) {
            File f = Prefs.apkFile(this, c.curAsset.name);
            if (f.exists() && f.length() > 0) {
                c.doneFile = f;
                if (c.saveBtn != null) c.saveBtn.setVisibility(View.VISIBLE);
                if (c.curAsset.isZip()) openZip(c, f);
                else if (c.curAsset.isApk()) install(f);
                else FileOpen.openOrShare(this, f);
                return;
            }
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
        if (c.saveBtn != null) c.saveBtn.setVisibility(View.GONE);
        c.status.setVisibility(View.VISIBLE);
        c.status.setTextColor(SUB);
        c.status.setText("检测最快通道…");
        c.dlBtn.setText("准备中");
        c.dlBtn.setEnabled(false);
        Downloader.start(this, c.full, version, a, new Downloader.StartCb() {
            public void onStart(long id, int ch) {
                active.put(id, c);
                activeAsset.put(id, a.name);
                activeTry.put(id, 0);
                activeChan.put(id, ch);
                c.dlBtn.setEnabled(true);
                c.status.setTextColor(SUB);
                c.status.setText("通道 " + Net.DL_NAMES[ch] + "  下载中 " + a.name);
                c.dlBtn.setText(a.isApk() ? "0%" : "下载中");
                tickDownloads();
            }

            public void onErr(String msg) {
                c.dlBtn.setEnabled(true);
                if ("已取消".equals(msg)) {
                    c.status.setTextColor(SUB);
                    c.status.setText("已取消下载");
                } else {
                    c.status.setTextColor(ERR);
                    c.status.setText("下载失败：" + msg);
                }
                c.dlBtn.setText("下载");
            }
        });
    }

    void openZip(RepoCard c, File zip) {
        File dir = Unzip.targetDir(this, zip.getName());
        File apk = Unzip.findApk(dir, 0);
        if (apk != null && apk.exists()) {
            install(apk);
            return;
        }
        if (Unzip.isUnzipped(this, zip.getName())) {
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
                                boolean z = c.curAsset != null && c.curAsset.isZip();
                                boolean apk = c.curAsset != null && c.curAsset.isApk();
                                c.dlBtn.setText(z ? "解压" : (apk ? "安装" : "打开"));
                                c.status.setTextColor(OK);
                                c.status.setText("已下载 " + assetName);
                                toast("下载完成：" + assetName);
                            } else if (st == DownloadManager.STATUS_FAILED) {
                                int att = activeTry.containsKey(id) ? activeTry.get(id) : 0;
                                int ch = activeChan.containsKey(id) ? activeChan.get(id) : 0;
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
                                c.dlBtn.setText("下载");
                                c.status.setTextColor(ERR);
                                c.status.setText("下载失败，再点一次重试");
                            } else {
                                boolean apkFile = c.curAsset != null && c.curAsset.isApk();
                                if (!apkFile) {
                                    c.dlBtn.setText("下载中");
                                } else {
                                    long useTotal = total > 0 ? total
                                            : (c.curAsset != null ? c.curAsset.size : 0);
                                    c.dlBtn.setText(useTotal > 0
                                            ? Math.min(99, done * 100 / useTotal) + "%" : "下载中");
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
                    id = Downloader.enqueue(SearchActivity.this, c.full, c.curVersion, c.curAsset, ch);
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

    void install(File f) {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            toast("请允许安装未知来源应用");
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception ignore) {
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

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    boolean leaving = false;

    @Override
    public void finish() {
        if (leaving || root == null || root.getWidth() == 0) {
            doFinish();
            return;
        }
        leaving = true;
        float w = getResources().getDisplayMetrics().widthPixels;
        root.animate().translationX(w).setDuration(Nav.EXIT_MS)
                .setInterpolator(Nav.EASE).withEndAction(new Runnable() {
            public void run() {
                doFinish();
            }
        }).start();
    }

    void doFinish() {
        super.finish();
        overridePendingTransition(0, 0);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!sig.equals(Palette.sig(this))) {
            recreate();
            return;
        }
        tickDownloads();
        startProgressSync();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        pool.shutdownNow();
        ui.removeCallbacksAndMessages(null);
    }
}
