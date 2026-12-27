package cc.ghstore;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.view.Window;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 隐藏控制台：低饱和玻璃界面，聚合设备编码、在线趋势和用户权限。 */
public class StatsActivity extends Activity {
    Palette p;
    int CARD, LINE, TXT, SUB, DIM, ACC, OK, ERR;
    final Handler ui = new Handler(Looper.getMainLooper());
    boolean loading;

    EditText urlEdit, tokenEdit, userSearch;
    JSONArray allUsers = new JSONArray();
    boolean usersExpanded = false;
    int usersTotal = 0;
    boolean usersHasMore = false;
    String usersQuery = "";
    int usersGen = 0;
    static final int USERS_FOLD = 8;
    static final int USERS_PAGE = 50;
    final Runnable userSearchTick = new Runnable() {
        public void run() { loadUsersPage(userSearch == null ? "" : userSearch.getText().toString().trim(), 0, true); }
    };
    TextView ownCode, ownMeta, statePill, privPill;
    TextView todayVal, weekVal, totalVal, daysVal;
    LinearLayout chartBox, usersBox, cfgBody;
    TextView cfgToggle, usersHint;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Backend.canEnterAdmin(this)) { finish(); return; }
        p = Palette.of(this);
        CARD = p.card; LINE = p.line; TXT = p.text; SUB = p.sub; DIM = p.dim;
        ACC = p.accent; OK = p.ok; ERR = p.err;
        buildUi();
        refreshAll();
    }

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(Math.max(9, sp));
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    TextView label(String s) {
        TextView t = tv(s, 10, DIM, true);
        t.setLetterSpacing(0.12f);
        return t;
    }

    TextView pill(String text, int color) {
        TextView t = tv(text, 10, color, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(9), dp(4), dp(9), dp(4));
        t.setBackground(Glass.make(this, (color & 0x00FFFFFF) | 0x1F000000,
                (color & 0x00FFFFFF) | 0x55000000, 999, false));
        return t;
    }

    TextView miniBtn(String text) {
        TextView t = tv(text, 11, SUB, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(9), dp(5), dp(9), dp(5));
        t.setBackground(Glass.make(this, CARD, LINE, 10, false));
        PressFx.attach(t);
        return t;
    }

    EditText input(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(DIM);
        e.setTextColor(TXT);
        e.setTextSize(12);
        e.setSingleLine(true);
        e.setPadding(dp(11), dp(9), dp(11), dp(9));
        e.setBackground(Glass.make(this, p.bg, LINE, 11, false));
        return e;
    }

    LinearLayout card(int radius) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(Glass.make(this, CARD, LINE, radius, true));
        return c;
    }

    LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        return lp;
    }

    void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(16), dp(18), dp(28));

        // 顶部：极简控制台标识，不使用高饱和色块
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = tv("‹", 25, TXT, false);
        back.setPadding(dp(2), 0, dp(8), 0);
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
        top.addView(back);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView kicker = label("GH / PRIVATE CONSOLE");
        kicker.setTextColor(ACC);
        titles.addView(kicker);
        titles.addView(tv("隐藏控制台", 21, TXT, true));
        top.addView(titles, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView refresh = miniBtn("刷新");
        refresh.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { refreshAll(); } });
        top.addView(refresh);
        root.addView(top);

        TextView intro = tv("设备身份、在线趋势和权限管理", 11, DIM, false);
        intro.setPadding(0, dp(4), 0, dp(10));
        root.addView(intro);

        // 设备卡：模块化编号、编码、状态和快捷操作
        LinearLayout hero = card(24);
        hero.addView(label("01 / DEVICE IDENTITY"));
        LinearLayout codeRow = new LinearLayout(this);
        codeRow.setOrientation(LinearLayout.HORIZONTAL);
        codeRow.setGravity(Gravity.CENTER_VERTICAL);
        ownCode = tv("—", 23, TXT, true);
        ownCode.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        ownCode.setLetterSpacing(0.05f);
        codeRow.addView(ownCode, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout badges = new LinearLayout(this);
        badges.setOrientation(LinearLayout.HORIZONTAL);
        statePill = pill("未连接", DIM);
        privPill = pill("普通", SUB);
        badges.addView(statePill);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = dp(6);
        badges.addView(privPill, blp);
        codeRow.addView(badges);
        LinearLayout.LayoutParams crlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        crlp.topMargin = dp(9);
        hero.addView(codeRow, crlp);
        ownMeta = tv("在线天数 —  ·  等待连接后台", 11, DIM, false);
        ownMeta.setPadding(0, dp(7), 0, dp(2));
        hero.addView(ownMeta);
        LinearLayout heroActions = new LinearLayout(this);
        heroActions.setOrientation(LinearLayout.HORIZONTAL);
        TextView copy = miniBtn("复制编码");
        copy.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String c = Prefs.userCode(StatsActivity.this);
                if (c.isEmpty()) return;
                android.content.ClipboardManager cm = (android.content.ClipboardManager)
                        getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("代码货架用户编码", c));
                toast("已复制 " + c);
            }
        });
        heroActions.addView(copy);
        TextView test = miniBtn("停用页预览");
        test.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new android.content.Intent(StatsActivity.this, BannedActivity.class)
                        .putExtra("preview", true));
                overridePendingTransition(0, 0);
            }
        });
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tl.leftMargin = dp(8);
        heroActions.addView(test, tl);
        LinearLayout.LayoutParams halp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        halp.topMargin = dp(13);
        hero.addView(heroActions, halp);
        root.addView(hero, cardLp());

        // 指标卡：2×2，数字优先、低对比标签
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        todayVal = metric(row1, "今日在线", "今天活跃设备");
        weekVal = metric(row1, "7 日在线", "去重设备");
        totalVal = metric(row2, "累计用户", "已注册设备");
        daysVal = metric(row2, "设备天数", "本机在线天数");
        root.addView(row1, cardLp());
        LinearLayout.LayoutParams r2lp = cardLp();
        r2lp.topMargin = dp(8);
        root.addView(row2, r2lp);

        // 7 日趋势
        LinearLayout chart = card(20);
        chart.addView(label("02 / ACTIVITY"));
        TextView chartTitle = tv("近 7 日在线趋势", 14, TXT, true);
        chartTitle.setPadding(0, dp(6), 0, dp(10));
        chart.addView(chartTitle);
        chartBox = new LinearLayout(this);
        chartBox.setOrientation(LinearLayout.VERTICAL);
        chart.addView(chartBox);
        root.addView(chart, cardLp());

        // 用户管理
        LinearLayout users = card(20);
        users.addView(label("03 / OPERATORS"));
        TextView usersTitle = tv("用户与权限", 14, TXT, true);
        usersTitle.setPadding(0, dp(6), 0, 0);
        users.addView(usersTitle);
        usersHint = tv("等待后台数据…", 11, DIM, false);
        usersHint.setPadding(0, dp(6), 0, dp(6));
        users.addView(usersHint);
        userSearch = input("搜索用户编码 / GitHub / 权限 / 备注");
        LinearLayout.LayoutParams uslp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        uslp.topMargin = dp(5);
        uslp.bottomMargin = dp(6);
        users.addView(userSearch, uslp);
        userSearch.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(android.text.Editable e) {
                usersExpanded = false;
                ui.removeCallbacks(userSearchTick);
                ui.postDelayed(userSearchTick, 350);
            }
        });
        usersBox = new LinearLayout(this);
        usersBox.setOrientation(LinearLayout.VERTICAL);
        users.addView(usersBox);
        root.addView(users, cardLp());

        // 连接设置：默认收起，未配置时自动展开
        LinearLayout cfg = card(20);
        LinearLayout cfgHead = new LinearLayout(this);
        cfgHead.setOrientation(LinearLayout.HORIZONTAL);
        cfgHead.setGravity(Gravity.CENTER_VERTICAL);
        cfgHead.addView(label("04 / CONNECTION"), new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        cfgToggle = tv("展开", 11, ACC, true);
        cfgHead.addView(cfgToggle);
        cfg.addView(cfgHead);
        cfgBody = new LinearLayout(this);
        cfgBody.setOrientation(LinearLayout.VERTICAL);
        cfgBody.setPadding(0, dp(8), 0, 0);
        urlEdit = input("CloudBase 地址（留空使用默认）");
        urlEdit.setText(Prefs.backendUrl(this));
        cfgBody.addView(urlEdit);
        tokenEdit = input("粘贴 cloudbase-admin-token.txt 全文（管理员 Key）");
        tokenEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        tokenEdit.setText(Prefs.adminToken(this));
        LinearLayout.LayoutParams tokenLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tokenLp.topMargin = dp(8);
        cfgBody.addView(tokenEdit, tokenLp);
        TextView save = miniBtn("保存连接");
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Prefs.setBackendUrl(StatsActivity.this, urlEdit.getText().toString());
                Prefs.setAdminToken(StatsActivity.this, tokenEdit.getText().toString());
                refreshAll();
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(10);
        cfgBody.addView(save, slp);
        TextView rebind = miniBtn("重新绑定此设备");
        rebind.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new Thread(new Runnable() {
                    public void run() {
                        String err = null;
                        try { Backend.adminRebind(StatsActivity.this, 3500); }
                        catch (Exception e) { err = e.getMessage() == null ? "重新绑定失败" : e.getMessage(); }
                        final String fe = err;
                        ui.post(new Runnable() {
                            public void run() {
                                toast(fe == null ? "当前设备已重新绑定" : "重新绑定失败：" + fe);
                                refreshAll();
                            }
                        });
                    }
                }).start();
            }
        });
        LinearLayout.LayoutParams rbl = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rbl.topMargin = dp(8);
        cfgBody.addView(rebind, rbl);
        cfg.addView(cfgBody);
        final boolean missing = Prefs.adminToken(this).isEmpty();
        cfgBody.setVisibility(missing ? View.VISIBLE : View.GONE);
        cfgToggle.setText(missing ? "收起" : "展开");
        cfgToggle.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean show = cfgBody.getVisibility() != View.VISIBLE;
                UiAnim.toggle(cfgBody, show);
                cfgToggle.setText(show ? "收起" : "展开");
            }
        });
        cfgHead.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { cfgToggle.performClick(); }
        });
        root.addView(cfg, cardLp());

        TextView foot = tv("代码货架 · PRIVATE BUILD · 仅用于测试与设备管理", 9, DIM, false);
        foot.setGravity(Gravity.CENTER);
        foot.setLetterSpacing(0.08f);
        foot.setPadding(0, dp(22), 0, 0);
        root.addView(foot);

        ScrollView sv = new NoScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setBackground(Glass.bg(this));
        sv.addView(root, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        setContentView(sv);
        Bars.full(this, sv);
    }

    TextView metric(LinearLayout row, String title, String hint) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(13), dp(14), dp(13));
        c.setBackground(Glass.make(this, CARD, LINE, 18, true));
        c.addView(label(title));
        TextView value = tv("—", 25, TXT, true);
        value.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        value.setPadding(0, dp(7), 0, dp(2));
        c.addView(value);
        TextView h = tv(hint, 10, DIM, false);
        c.addView(h);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(c, lp);
        if (row.getChildCount() == 1) {
            // second card gets left margin through the row's second layout pass
        }
        return value;
    }

    void styleMetricSpacing(LinearLayout row) {
        if (row.getChildCount() < 2) return;
        View v = row.getChildAt(0);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
        lp.rightMargin = dp(8);
        v.setLayoutParams(lp);
    }

    void toast(String s) { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show(); }

    int privRank(String priv) {
        if ("admin".equals(priv)) return 0;
        if ("vip".equals(priv)) return 1;
        return 2;
    }

    String privLabel(String priv) {
        if ("vip".equals(priv)) return "VIP";
        if ("admin".equals(priv)) return "管理";
        return "普通";
    }

    int privColor(String priv) {
        if ("admin".equals(priv)) return OK;
        if ("vip".equals(priv)) return ACC;
        return SUB;
    }

    void paintOwn(JSONObject beat) {
        String code = Prefs.userCode(this);
        ownCode.setText(code.isEmpty() ? "—" : code);
        int days = beat != null ? beat.optInt("days_online", Prefs.userDaysOnline(this))
                : Prefs.userDaysOnline(this);
        ownMeta.setText("在线 " + days + " 天  ·  "
                + (Backend.base(this).isEmpty() ? "等待连接后台" : "设备身份已同步"));
        boolean banned = Prefs.userBanned(this);
        statePill.setText(banned ? "已停用" : (Backend.base(this).isEmpty() ? "未连接" : "正常"));
        statePill.setTextColor(banned ? ERR : (Backend.base(this).isEmpty() ? DIM : OK));
        String priv = Prefs.userPrivilege(this);
        privPill.setText(privLabel(priv));
        privPill.setTextColor(privColor(priv));
    }

    void updateStats(JSONObject o) {
        if (o == null) return;
        if (o.has("today_online")) todayVal.setText(String.valueOf(o.optInt("today_online", 0)));
        if (o.has("total_users")) totalVal.setText(String.valueOf(o.optInt("total_users", 0)));
        if (o.has("online_7d_unique")) weekVal.setText(String.valueOf(o.optInt("online_7d_unique", 0)));
        daysVal.setText(String.valueOf(Prefs.userDaysOnline(this)));
        JSONArray days = o.optJSONArray("days");
        if (days != null) paintChart(days);
    }

    void paintChart(JSONArray days) {
        chartBox.removeAllViews();
        if (days == null || days.length() == 0) {
            chartBox.addView(tv("暂无 7 日在线数据", 12, DIM, false));
            return;
        }
        int max = 1;
        for (int i = 0; i < days.length(); i++) {
            JSONObject d = days.optJSONObject(i);
            if (d != null) max = Math.max(max, d.optInt("count", 0));
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.BOTTOM);
        row.setMinimumHeight(dp(118));
        for (int i = 0; i < days.length(); i++) {
            JSONObject d = days.optJSONObject(i);
            int count = d == null ? 0 : d.optInt("count", 0);
            String day = d == null ? "" : d.optString("day", "");
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            TextView value = tv(String.valueOf(count), 10, SUB, true);
            value.setGravity(Gravity.CENTER);
            col.addView(value);
            View bar = new View(this);
            int h = Math.max(dp(4), dp(6 + 62 * count / max));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(15), h);
            blp.topMargin = dp(5);
            bar.setBackground(Glass.make(this, (ACC & 0x00FFFFFF) | 0x99000000,
                    (ACC & 0x00FFFFFF) | 0xCC000000, 5, false));
            col.addView(bar, blp);
            TextView label = tv(day.length() > 5 ? day.substring(day.length() - 5) : day,
                    9, DIM, false);
            label.setGravity(Gravity.CENTER);
            label.setPadding(0, dp(6), 0, 0);
            col.addView(label);
            row.addView(col, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            if (!Motion.reduced(this)) {
                bar.setScaleY(0f);
                bar.setPivotY(h);
                bar.animate().scaleY(1f).setStartDelay(i * 35L)
                        .setDuration(Motion.CARD_MS).setInterpolator(Motion.STANDARD).start();
            }
        }
        chartBox.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    void paintUsers(JSONArray arr) {
        allUsers = arr == null ? new JSONArray() : arr;
        renderUsers();
    }

    void renderUsers() {
        usersBox.removeAllViews();
        String q = userSearch == null ? "" : userSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        java.util.List<JSONObject> rows = new java.util.ArrayList<JSONObject>();
        for (int i = 0; i < allUsers.length(); i++) {
            JSONObject u = allUsers.optJSONObject(i);
            if (u == null) continue;
            String hay = (u.optString("code", "") + " " + u.optString("github_login", "") + " "
                    + u.optString("privilege", "") + " " + privLabel(u.optString("privilege", "normal"))
                    + " " + u.optString("note", "")).toLowerCase(Locale.ROOT);
            if (q.isEmpty() || hay.contains(q)) rows.add(u);
        }
        java.util.Collections.sort(rows, new java.util.Comparator<JSONObject>() {
            public int compare(JSONObject a, JSONObject b) {
                int ra = privRank(a.optString("privilege", "normal"));
                int rb = privRank(b.optString("privilege", "normal"));
                if (ra != rb) return ra - rb;
                long ta = timeMs(a, "last_seen"), tb = timeMs(b, "last_seen");
                if (ta != tb) return ta > tb ? -1 : 1;
                return a.optString("code", "").compareTo(b.optString("code", ""));
            }
        });
        if (q.isEmpty()) usersHint.setText("已加载 " + allUsers.length() + " / " + usersTotal + " 个账号 · 按管理 / VIP / 普通排序");
        else usersHint.setText("找到 " + rows.size() + " 个匹配账号");
        if (rows.isEmpty()) {
            usersBox.addView(tv(q.isEmpty() ? "暂无用户，等待设备上报心跳" : "没有匹配的用户", 12, DIM, false));
            return;
        }
        int limit = usersExpanded ? rows.size() : Math.min(rows.size(), USERS_FOLD);
        for (int i = 0; i < limit; i++) addUserRow(rows.get(i));
        if (rows.size() > USERS_FOLD) {
            TextView more = miniBtn(usersExpanded ? "收起账号列表" : "展开其余 " + (rows.size() - USERS_FOLD) + " 个账号");
            more.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { usersExpanded = !usersExpanded; renderUsers(); }
            });
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            mlp.topMargin = dp(8);
            usersBox.addView(more, mlp);
        }
        if (usersHasMore && (q.isEmpty() || usersQuery.equalsIgnoreCase(q))) {
            TextView pageMore = miniBtn("从后台加载更多账号");
            final String fq = usersQuery;
            pageMore.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { loadUsersPage(fq, allUsers.length(), false); }
            });
            LinearLayout.LayoutParams pmlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            pmlp.topMargin = dp(8);
            usersBox.addView(pageMore, pmlp);
        }
    }

    void addUserRow(final JSONObject u) {
        final String code = u.optString("code", "");
        final String priv = u.optString("privilege", "normal");
        final boolean banned = bool(u, "banned");
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setBackground(Glass.make(this, p.bg, LINE, 13, false));
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView c = tv(code, 13, TXT, true);
        c.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        top.addView(c, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(pill(banned ? "已拉黑" : privLabel(priv), banned ? ERR : privColor(priv)));
        row.addView(top);
        String gh = u.optString("github_login", "");
        TextView meta = tv("在线 " + u.optInt("days_online", 0) + " 天  ·  "
                + timeText(timeMs(u, "last_seen")) + "  ·  " + u.optString("app_version", "—")
                + (gh.isEmpty() ? "" : "  ·  @" + gh), 10, DIM, false);
        meta.setPadding(0, dp(5), 0, dp(7));
        row.addView(meta);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        if (!"admin".equals(priv) || banned) {
            TextView ban = miniBtn(banned ? "解除" : "拉黑");
            ban.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    confirmBan(code, !banned);
                }
            });
            actions.addView(ban);
        } else {
            TextView protectedTag = pill("管理员不可拉黑", DIM);
            actions.addView(protectedTag);
        }
        if (!"admin".equals(priv)) {
            TextView privilege = miniBtn("特权");
            privilege.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    String next = "normal".equals(priv) ? "vip" : "normal";
                    updateUser(code, false, false, true, next, null);
                }
            });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            l.leftMargin = dp(6);
            actions.addView(privilege, l);
        }
        TextView codeBtn = miniBtn("改码");
        codeBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { promptCode(code); }
        });
        LinearLayout.LayoutParams codeLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        codeLp.leftMargin = dp(6);
        actions.addView(codeBtn, codeLp);
        TextView notifyBtn = miniBtn("发送通知");
        notifyBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showSendNotifyDialog(code); }
        });
        LinearLayout.LayoutParams notifyLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        notifyLp.leftMargin = dp(6);
        actions.addView(notifyBtn, notifyLp);
        TextView msgBtn = miniBtn("消息记录");
        msgBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showMessagesCodeDialog(code); }
        });
        LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        msgLp.leftMargin = dp(6);
        actions.addView(msgBtn, msgLp);
        row.addView(actions);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(7);
        usersBox.addView(row, rlp);
    }

    boolean bool(JSONObject o, String key) {
        if (o == null || !o.has(key) || o.isNull(key)) return false;
        Object v = o.opt(key);
        if (v instanceof Boolean) return (Boolean) v;
        String s = String.valueOf(v);
        return "true".equalsIgnoreCase(s) || "1".equals(s);
    }

    long timeMs(JSONObject o, String key) {
        if (o == null) return 0L;
        Object v = o.opt(key);
        if (v instanceof Number) return ((Number) v).longValue();
        if (v == null) return 0L;
        String s = String.valueOf(v).trim();
        try {
            if (s.length() >= 19) s = s.substring(0, 19).replace('T', ' ');
            Date d = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(s);
            return d == null ? 0L : d.getTime();
        } catch (Exception ignore) { return 0L; }
    }

    String timeText(long t) {
        if (t <= 0) return "—";
        return new SimpleDateFormat("MM-dd HH:mm", Locale.US).format(new Date(t));
    }

    void refreshAll() {
        if (loading) return;
        loading = true;
        styleMetricSpacing((LinearLayout) todayVal.getParent().getParent());
        styleMetricSpacing((LinearLayout) totalVal.getParent().getParent());
        final boolean hasBase = !Backend.base(this).isEmpty();
        final boolean canAdmin = Backend.canEnterAdmin(this);
        new Thread(new Runnable() {
            public void run() {
                JSONObject beat = null, stats = null, userPage = null;
                String err = null;
                try {
                    if (hasBase) beat = Backend.heartbeat(StatsActivity.this, 2500);
                } catch (Exception e) { err = e.getMessage() == null ? "后台未连接" : e.getMessage(); }
                try {
                    if (hasBase && canAdmin) {
                        stats = Backend.adminStats(StatsActivity.this, 3500);
                        userPage = Backend.adminUsersPage(StatsActivity.this, "", 0, USERS_PAGE, 3500);
                    }
                } catch (Exception e) { err = e.getMessage() == null ? "管理接口失败" : e.getMessage(); }
                final JSONObject fb = beat, fs = stats, fp = userPage; final String fe = err;
                ui.post(new Runnable() {
                    public void run() {
                        loading = false;
                        paintOwn(fb);
                        if (fb != null) updateStats(fb);
                        if (fs != null) updateStats(fs);
                        if (fs == null) {
                            todayVal.setText("—"); weekVal.setText("—");
                        }
                        if (fp != null) {
                            usersTotal = fp.optInt("total", 0);
                            usersHasMore = fp.optInt("offset", 0) + fp.optInt("limit", 0) < usersTotal;
                            usersQuery = "";
                            paintUsers(fp.optJSONArray("users") == null ? new JSONArray() : fp.optJSONArray("users"));
                        }
                        if (!hasBase) usersHint.setText("CloudBase 地址为空，请检查连接设置。");
                        else if (!canAdmin) usersHint.setText("需要主管理员 GitHub 登录才能加载用户列表。");
                        else if (fe != null) usersHint.setText("加载失败：" + fe);
                    }
                });
            }
        }).start();
    }

    void loadUsersPage(final String q, final int offset, final boolean reset) {
        final int gen = ++usersGen;
        new Thread(new Runnable() {
            public void run() {
                String err = null; JSONObject page = null;
                try { page = Backend.adminUsersPage(StatsActivity.this, q, offset, USERS_PAGE, 3500); }
                catch (Exception e) { err = e.getMessage() == null ? "加载失败" : e.getMessage(); }
                final JSONObject fp = page; final String fe = err;
                ui.post(new Runnable() {
                    public void run() {
                        if (isFinishing() || isDestroyed() || gen != usersGen) return;
                        if (fe != null) { usersHint.setText("加载失败：" + fe); return; }
                        if (reset) allUsers = new JSONArray();
                        JSONArray got = fp == null ? null : fp.optJSONArray("users");
                        java.util.HashMap<String, JSONObject> map = new java.util.LinkedHashMap<String, JSONObject>();
                        for (int i = 0; i < allUsers.length(); i++) {
                            JSONObject o = allUsers.optJSONObject(i);
                            if (o != null) map.put(o.optString("code", ""), o);
                        }
                        if (got != null) for (int i = 0; i < got.length(); i++) {
                            JSONObject o = got.optJSONObject(i);
                            if (o != null) map.put(o.optString("code", ""), o);
                        }
                        allUsers = new JSONArray(map.values());
                        usersTotal = fp == null ? allUsers.length() : fp.optInt("total", allUsers.length());
                        usersHasMore = allUsers.length() < usersTotal;
                        usersQuery = q;
                        paintUsers(allUsers);
                    }
                });
            }
        }).start();
    }

    void showMessagesCodeDialog() { showMessagesCodeDialog(""); }

    void showMessagesCodeDialog(String presetCode) {
        final String code = presetCode == null ? "" : presetCode.trim();
        if (code.isEmpty()) {
            final Dialog d = new Dialog(this);
            d.requestWindowFeature(Window.FEATURE_NO_TITLE);
            LinearLayout panel = new LinearLayout(this);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setPadding(dp(18), dp(16), dp(18), dp(12));
            panel.setBackground(Glass.make(this, CARD, LINE, 22, true));
            panel.addView(tv("消息记录", 17, TXT, true));
            final EditText input = input("用户编码");
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            ilp.topMargin = dp(12); panel.addView(input, ilp);
            TextView query = tv("查询", 13, p.onAccent, true); query.setGravity(Gravity.CENTER);
            query.setPadding(dp(14), dp(10), dp(14), dp(10));
            query.setBackground(Glass.make(this, ACC, 0, 14, false));
            query.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    String c = input.getText().toString().trim();
                    if (c.isEmpty()) { toast("输入用户编码"); return; }
                    d.dismiss(); showMessageLog(c);
                }
            });
            LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            qlp.topMargin = dp(12); panel.addView(query, qlp);
            d.setContentView(panel); d.show();
            Window w = d.getWindow();
            if (w != null) { w.setBackgroundDrawable(new ColorDrawable(0)); w.setLayout((int)(getResources().getDisplayMetrics().widthPixels*0.9f), LinearLayout.LayoutParams.WRAP_CONTENT); }
            return;
        }
        startActivity(new android.content.Intent(StatsActivity.this, AdminChatActivity.class).putExtra("code", code));
        overridePendingTransition(0, 0);
    }

    void showMessageLog(final String code) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(16), dp(18), dp(12));
        panel.setBackground(Glass.make(this, CARD, LINE, 22, true));
        panel.addView(tv("消息记录 · " + code, 17, TXT, true));
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        final ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(list, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(340));
        slp.topMargin = dp(12);
        panel.addView(sv, slp);
        TextView close = tv("关闭", 13, p.onAccent, true); close.setGravity(Gravity.CENTER);
        close.setPadding(dp(14), dp(10), dp(14), dp(10));
        close.setBackground(Glass.make(this, ACC, 0, 14, false));
        close.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(12); panel.addView(close, clp);
        d.setContentView(panel); d.show();
        Window w = d.getWindow();
        if (w != null) { w.setBackgroundDrawable(new ColorDrawable(0)); w.setLayout((int)(getResources().getDisplayMetrics().widthPixels*0.9f), LinearLayout.LayoutParams.WRAP_CONTENT); }
        list.addView(tv("加载中…", 13, DIM, false));
        new Thread(new Runnable() {
            public void run() {
                JSONArray a = null; String err = null;
                try { a = Backend.adminMessages(StatsActivity.this, code, 4000); }
                catch (Exception e) { err = e.getMessage() == null ? "查询失败" : e.getMessage(); }
                final JSONArray fa = a; final String fe = err;
                ui.post(new Runnable() { public void run() {
                    if (isFinishing()) return;
                    list.removeAllViews();
                    if (fe != null) { list.addView(tv("加载失败：" + fe, 13, ERR, false)); return; }
                    if (fa == null || fa.length() == 0) { list.addView(tv("暂无消息", 13, DIM, false)); return; }
                    for (int i = 0; i < fa.length(); i++) {
                        JSONObject m = fa.optJSONObject(i); if (m == null) continue;
                        boolean admin = "admin".equals(m.optString("sender", ""));
                        LinearLayout c = new LinearLayout(StatsActivity.this);
                        c.setOrientation(LinearLayout.VERTICAL);
                        c.setPadding(dp(12), dp(9), dp(12), dp(9));
                        c.setBackground(Glass.make(StatsActivity.this, admin ? CARD : p.bg, LINE, 12, false));
                        String when = m.optString("created_at", "");
                        if (when.length() >= 16) when = when.substring(5, 16).replace('T', ' ');
                        c.addView(tv((admin ? "管理员" : "用户") + (when.isEmpty() ? "" : "  ·  " + when),
                                10, admin ? ACC : DIM, true));
                        TextView b = tv(m.optString("body", ""), 13, TXT, false);
                        b.setPadding(0, dp(4), 0, 0); c.addView(b);
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                        lp.topMargin = dp(7); list.addView(c, lp);
                    }
                }});
            }
        }).start();
    }

    void showSendNotifyDialog() { showSendNotifyDialog(""); }

    void showSendNotifyDialog(String presetCode) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(16), dp(18), dp(12));
        panel.setBackground(Glass.make(this, CARD, LINE, 22, true));
        panel.addView(tv("发送通知", 17, TXT, true));
        final EditText code = input("用户编码");
        if (presetCode != null) code.setText(presetCode);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(12); panel.addView(code, clp);
        final EditText msg = new EditText(this);
        msg.setHint("通知内容"); msg.setHintTextColor(DIM); msg.setTextColor(TXT); msg.setTextSize(13);
        msg.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        msg.setMinLines(4); msg.setPadding(dp(11), dp(9), dp(11), dp(9));
        msg.setBackground(Glass.make(this, p.bg, LINE, 11, false));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = dp(10); panel.addView(msg, mlp);
        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.END);
        TextView cancel = tv("取消", 12, SUB, false);
        cancel.setPadding(dp(12), dp(9), dp(12), dp(9));
        cancel.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } });
        TextView send = tv("发送", 13, p.onAccent, true);
        send.setGravity(Gravity.CENTER);
        send.setPadding(dp(18), dp(10), dp(18), dp(10));
        send.setBackground(Glass.make(this, ACC, 0, 14, false));
        send.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String c = code.getText().toString().trim();
                final String m = msg.getText().toString().trim();
                if (c.isEmpty() || m.isEmpty()) { toast("填写用户编码和通知内容"); return; }
                send.setEnabled(false);
                new Thread(new Runnable() {
                    public void run() {
                        String err = null;
                        try { Backend.adminSendMessage(StatsActivity.this, c, m, 4000); }
                        catch (Exception e) { err = e.getMessage() == null ? "发送失败" : e.getMessage(); }
                        final String fe = err;
                        ui.post(new Runnable() { public void run() {
                            send.setEnabled(true);
                            if (fe != null) { toast("发送失败：" + fe); return; }
                            d.dismiss(); toast("通知已发送");
                        }});
                    }
                }).start();
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = dp(8); actions.addView(send, slp);
        actions.addView(cancel, 0);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dp(14); panel.addView(actions, alp);
        d.setContentView(panel); d.show();
        Window w = d.getWindow();
        if (w != null) { w.setBackgroundDrawable(new ColorDrawable(0)); w.setLayout((int)(getResources().getDisplayMetrics().widthPixels*0.9f), LinearLayout.LayoutParams.WRAP_CONTENT); }
        Motion.dialogIn(d, panel);
    }

    void confirmBan(final String code, final boolean ban) {
        toast("正在检查关联账号…");
        new Thread(new Runnable() {
            public void run() {
                int count = 1; String err = null;
                try {
                    JSONObject o = Backend.adminImpact(StatsActivity.this, code, 3500);
                    count = o.optInt("count", 1);
                } catch (Exception e) { err = e.getMessage() == null ? "检查失败" : e.getMessage(); }
                final int fc = count; final String fe = err;
                ui.post(new Runnable() {
                    public void run() {
                        if (fe != null) toast("检查关联账号失败：" + fe);
                        else showBanDialog(code, ban, fc);
                    }
                });
            }
        }).start();
    }

    void showBanDialog(final String code, final boolean ban, final int impactCount) {
        final android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        android.widget.FrameLayout wrap = new android.widget.FrameLayout(this);
        wrap.setPadding(dp(18), dp(18), dp(18), dp(18));
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(22), dp(20), dp(22), dp(18));
        panel.setBackground(Glass.make(this, CARD, LINE, 26, true));
        wrap.addView(panel, new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView icon = tv("!", 20, ERR, true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(Glass.make(this, 0x22E5484D, 0x44E5484D, 999, false));
        head.addView(icon, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setPadding(dp(12), 0, 0, 0);
        titleBox.addView(tv(ban ? "拉黑账号" : "解除拉黑", 17, TXT, true));
        titleBox.addView(tv(ban ? "限制设备使用代码货架" : "恢复设备使用", 11, DIM, false));
        head.addView(titleBox, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = tv("✕", 15, SUB, false);
        close.setPadding(dp(8), dp(4), dp(2), dp(4));
        head.addView(close);
        panel.addView(head);

        TextView msg = tv("将影响 " + impactCount + " 个关联账号", 14, TXT, true);
        msg.setPadding(0, dp(18), 0, 0);
        panel.addView(msg);
        LinearLayout codeBox = new LinearLayout(this);
        codeBox.setOrientation(LinearLayout.VERTICAL);
        codeBox.setPadding(dp(14), dp(11), dp(14), dp(11));
        codeBox.setBackground(Glass.make(this, p.bg, LINE, 14, false));
        codeBox.addView(tv("设备编码", 10, DIM, false));
        TextView codeTv = tv(code, 17, TXT, true);
        codeTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        codeTv.setPadding(0, dp(4), 0, 0);
        codeBox.addView(codeTv);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(12);
        panel.addView(codeBox, clp);
        TextView warn = tv(ban ? "拉黑后关联设备下次打开软件会直接进入停用页面，无法继续使用。" : "解除后这些关联设备会恢复正常使用。", 12, SUB, false);
        warn.setLineSpacing(0, 1.35f);
        warn.setPadding(0, dp(12), 0, dp(18));
        panel.addView(warn);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancel = miniBtn("取消");
        actions.addView(cancel, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView ok = tv(ban ? "确认拉黑" : "确认解除", 12, 0xFFFFFFFF, true);
        ok.setGravity(Gravity.CENTER);
        ok.setPadding(dp(14), dp(9), dp(14), dp(9));
        ok.setBackground(Glass.make(this, 0xFFC83C3C, 0, 14, false));
        PressFx.attach(ok);
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        olp.leftMargin = dp(10);
        actions.addView(ok, olp);
        panel.addView(actions);

        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { Motion.dialogOut(d, panel, null); }
        });
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { Motion.dialogOut(d, panel, null); }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Motion.dialogOut(d, panel, new Runnable() {
                    public void run() { updateUser(code, true, ban, false, null, null); }
                });
            }
        });
        d.setContentView(wrap);
        d.show();
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.90f),
                    LinearLayout.LayoutParams.WRAP_CONTENT);
        }
        Motion.dialogIn(d, panel);
    }

    void updateUser(final String code, final boolean hasBanned, final boolean banned,
                    final boolean hasPriv, final String priv, final String newCode) {
        new Thread(new Runnable() {
            public void run() {
                String err = null;
                try {
                    Backend.adminUpdate(StatsActivity.this, code, hasBanned, banned,
                            hasPriv, priv, newCode, 3500);
                } catch (Exception e) { err = e.getMessage() == null ? "修改失败" : e.getMessage(); }
                final String fe = err;
                ui.post(new Runnable() {
                    public void run() {
                        if (fe != null) toast("cannot_ban_admin".equals(fe) ? "管理员账号不可拉黑" : "修改失败：" + fe);
                        refreshAll();
                    }
                });
            }
        }).start();
    }

    void promptCode(final String old) {
        final EditText e = input("新的用户编码，例如 GH-XXXXXX");
        e.setText(old);
        new AlertDialog.Builder(this)
                .setTitle("修改用户编码")
                .setView(e)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        String nc = e.getText().toString().trim();
                        if (!nc.isEmpty()) updateUser(old, false, false, false, null, nc);
                    }
                }).show();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        ui.removeCallbacksAndMessages(null);
    }
}
