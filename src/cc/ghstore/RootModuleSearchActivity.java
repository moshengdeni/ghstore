package cc.ghstore;

import android.app.Activity;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Root 模块搜索结果页：结构与项目 SearchActivity 对齐。 */
public class RootModuleSearchActivity extends Activity {
    static final int PAGE_SIZE = 24;
    Palette p;
    int BG, CARD, LINE, TXT, SUB, DIM, ACC, ONACC, ERR, GOLD, OK;
    LinearLayout root, listBox, content;
    PullScrollView scroll;
    TopFadeLayout contentWrap;
    EditText search;
    TextView searchBtn, filterToggle, sortBtn, foot;
    String query = "";
    String initialQuery = "";
    int source = 0, sortMode = 0, typeFilter = 0, page = 0;
    boolean loading = false, hasMore = false, refreshing = false;
    List<RootModule> all = new ArrayList<RootModule>();
    List<RootModule> shown = new ArrayList<RootModule>();
    final Handler ui = new Handler(Looper.getMainLooper());

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    Drawable round(int fill, int stroke, float r) { return Glass.make(this, fill, stroke, r, false); }
    Drawable pill(int fill, int stroke) { return Glass.make(this, fill, stroke, 999, false); }
    Drawable outline(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x00000000); g.setCornerRadius(dp(999));
        g.setStroke(Math.max(1, dp(1)), color); return g;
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
        if (getIntent() != null) {
            initialQuery = getIntent().getStringExtra("query");
            query = getIntent().getStringExtra("query");
            source = getIntent().getIntExtra("source", 0);
        }
        if (initialQuery == null) initialQuery = "";
        if (query == null) query = "";
        p = Palette.of(this);
        BG = p.bg; CARD = p.card; LINE = p.line; TXT = p.text; SUB = p.sub;
        DIM = p.dim; ACC = p.accent; ONACC = p.onAccent; ERR = p.err; GOLD = p.gold; OK = p.ok;
        buildUi();
        load();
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
            public void onClick(View v) { finish(); }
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
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setPadding(dp(16), dp(8), dp(16), dp(4));
        search = new EditText(this);
        search.setHint("搜索模块名 / 作者，或粘贴模块 ID");
        search.setHintTextColor(SUB);
        search.setTextColor(TXT);
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        search.setSingleLine(true);
        search.setText(query);
        search.setPadding(dp(16), dp(10), dp(16), dp(10));
        search.setBackground(outline(LINE));
        Motion.bindFocus(search);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        search.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int actionId, KeyEvent e) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH) { doSearch(); return true; }
                return false;
            }
        });
        searchRow.addView(search, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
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
            public void onClick(View v) { doSearch(); }
        });
        root.addView(searchRow);

        LinearLayout filterBar = new LinearLayout(this);
        filterBar.setOrientation(LinearLayout.HORIZONTAL);
        filterBar.setGravity(Gravity.CENTER_VERTICAL);
        filterBar.setPadding(dp(16), dp(2), dp(16), dp(2));
        TextView downBtn = tv("下载", 12, SUB, false);
        downBtn.setGravity(Gravity.CENTER);
        downBtn.setSingleLine(true);
        downBtn.setBackground(pill(CARD, LINE));
        PressFx.attach(downBtn);
        downBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Nav.enterForward = true; Nav.pendingEnterDir = 1;
                android.content.Intent di = new android.content.Intent(RootModuleSearchActivity.this, DownloadActivity.class);
                di.addFlags(android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                startActivity(di); overridePendingTransition(0, 0);
            }
        });
        filterBar.addView(downBtn, new LinearLayout.LayoutParams(dp(66), dp(32)));
        filterBar.addView(new View(this), new LinearLayout.LayoutParams(0, dp(1), 1f));
        sortBtn = tv("排序 ▾", 12, SUB, false);
        sortBtn.setGravity(Gravity.CENTER);
        sortBtn.setSingleLine(true);
        sortBtn.setBackground(pill(CARD, LINE));
        PressFx.attach(sortBtn);
        sortBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { cycleSort(); }
        });
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(dp(66), dp(32));
        sblp.rightMargin = dp(8);
        filterBar.addView(sortBtn, sblp);
        updateSortBtn();
        filterToggle = tv("筛选 ▾", 12, SUB, false);
        filterToggle.setGravity(Gravity.CENTER);
        filterToggle.setSingleLine(true);
        filterToggle.setBackground(outline(LINE));
        PressFx.attach(filterToggle);
        filterToggle.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showFilterDialog(); }
        });
        filterBar.addView(filterToggle, new LinearLayout.LayoutParams(dp(66), dp(32)));
        root.addView(filterBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        scroll = new PullScrollView(this);
        scroll.setOnRefreshListener(new PullScrollView.OnRefresh() {
            public void onRefresh() {
                if (loading) { scroll.finishRefresh(); return; }
                refreshing = true; load();
            }
        });
        listBox = scroll.getContent();
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(16), dp(4), dp(16), dp(24));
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
        Bars.full(this, root);
        Bars.applyIconFlags(this);
    }

    void doSearch() {
        String raw = search.getText().toString().trim();
        if (raw.isEmpty()) { toast("输入模块名、作者或模块 ID"); return; }
        try {
            android.view.inputmethod.InputMethodManager im =
                    (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (im != null) im.hideSoftInputFromWindow(search.getWindowToken(), 0);
        } catch (Exception ignore) {}
        Prefs.addSearchHistory(this, "module", raw);
        query = raw;
        applyFilter();
    }

    void cycleSort() {
        sortMode = (sortMode + 1) % 4;
        updateSortBtn();
        applyFilter();
    }

    void updateSortBtn() {
        if (sortBtn == null) return;
        String[] names = {"排序 ▾", "Star ▾", "更新 ▾", "名称 ▾"};
        sortBtn.setText(names[sortMode]);
    }

    void load() {
        if (loading) return;
        final int s = source;
        if (!refreshing) {
            List<RootModule> shared = RootModuleActivity.sharedFor(s);
            if (shared != null && !shared.isEmpty()) {
                all = shared;
                loading = false;
                applyFilter();
                return;
            }
        }
        loading = true;
        if (!refreshing) {
            listBox.removeAllViews();
            setFoot("加载中…", false);
        }
        new Thread(new Runnable() {
            public void run() {
                try {
                    String raw = RootModuleActivity.fetchSource(s, refreshing);
                    final List<RootModule> list = s == 0
                            ? RootModule.parseLsposed(raw) : RootModule.parseShizu(raw);
                    ui.post(new Runnable() {
                        public void run() {
                            if (isFinishing() || isDestroyed()) return;
                            loading = false;
                            all = list;
                            if (refreshing) {
                                java.util.Collections.shuffle(all);
                                sortMode = 0;
                                updateSortBtn();
                            }
                            applyFilter();
                            if (refreshing) { refreshing = false; scroll.finishRefresh(); }
                        }
                    });
                } catch (final Exception e) {
                    ui.post(new Runnable() {
                        public void run() {
                            if (isFinishing() || isDestroyed()) return;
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
        page = 0;
        shown = new ArrayList<RootModule>();
        String q = query == null ? "" : query.toLowerCase(Locale.ROOT).trim();
        for (RootModule m : all) {
            boolean qok = q.isEmpty() || (m.name + " " + m.summary + " " + m.author + " " + m.id)
                    .toLowerCase(Locale.ROOT).contains(q);
            boolean tok = typeFilter == 0
                    || (typeFilter == 1 && m.metamodule)
                    || (typeFilter == 2 && m.zygisk)
                    || (typeFilter == 3 && m.verified);
            if (qok && tok) shown.add(m);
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
            setFoot(loading ? "加载中…" : "没有结果", false);
            hasMore = false;
            return;
        }
        appendPage();
    }

    void appendPage() {
        int from = page * PAGE_SIZE;
        if (from >= shown.size()) { hasMore = false; return; }
        int to = Math.min(shown.size(), from + PAGE_SIZE);
        for (int i = from; i < to; i++) listBox.addView(card(shown.get(i)));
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
            public void onClick(View v) { load(); }
        });
        listBox.addView(foot);
    }

    LinearLayout card(final RootModule m) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        card.setBackground(round(CARD, LINE, 16));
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
        View icon = RootModuleIcon.make(this, m, 32);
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
        TextView idLine = tv(m.id + "  ·  " + (m.version == null || m.version.isEmpty() ? "版本未知" : m.version),
                11, DIM, false);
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
        TextView dl = tv(isApk ? "下载 APK" : "下载 ZIP", 14, ACC, true);
        dl.setGravity(Gravity.CENTER);
        dl.setSingleLine(true);
        dl.setPadding(dp(10), dp(11), dp(10), dp(11));
        dl.setBackground(round(Glass.wash(ACC), 0, 16));
        PressFx.attach(dl);
        dl.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                RootModule.download(RootModuleSearchActivity.this, m.downloadUrl,
                        m.id + "-" + m.version + ("LSPosed".equals(m.source) ? ".apk" : ".zip"), m.name);
            }
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(12);
        card.addView(dl, dlp);
        return card;
    }

    void showFilterDialog() {
        final String[] types = {"全部", "元模块", "Zygisk", "已验证"};
        new android.app.AlertDialog.Builder(this)
                .setTitle("筛选")
                .setSingleChoiceItems(types, typeFilter, new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        typeFilter = which;
                        d.dismiss();
                        showFilterDialog();
                    }
                })
                .setNegativeButton("确定", null)
                .show();
    }

    void openDetail(RootModule m) {
        android.content.Intent i = new android.content.Intent(this, RootModuleDetailActivity.class);
        i.putExtra("source", m.source); i.putExtra("id", m.id); i.putExtra("name", m.name);
        i.putExtra("summary", m.summary); i.putExtra("author", m.author);
        i.putExtra("version", m.version); i.putExtra("downloadUrl", m.downloadUrl);
        i.putExtra("sourceUrl", m.sourceUrl); i.putExtra("readmeUrl", m.readmeUrl);
        i.putExtra("detailUrl", m.detailUrl); i.putExtra("license", m.license);
        i.putExtra("metamodule", m.metamodule); i.putExtra("zygisk", m.zygisk);
        i.putExtra("verified", m.verified); i.putExtra("stars", m.stars);
        startActivity(i);
    }

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        SearchDismiss.onTouch(this, search, ev);
        return super.dispatchTouchEvent(ev);
    }
}
