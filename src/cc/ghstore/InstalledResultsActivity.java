package cc.ghstore;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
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

import java.util.ArrayList;
import java.util.List;

/** 已安装项目识别结果二级页面：自动识别或手动选择后进入，显示识别进度和可更新项目。 */
public class InstalledResultsActivity extends Activity {

    Palette p;
    int BG, CARD, LINE, TXT, SUB, DIM, ACC, OK;
    LinearLayout listBox;
    TextView statusView;
    final Handler ui = new Handler(Looper.getMainLooper());
    boolean manual = false;
    List<String> manualPkgs = new ArrayList<String>();
    int gen = 0;
    boolean scanning = false;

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
        DIM = p.dim; ACC = p.accent; OK = p.ok;
        manual = getIntent() != null && getIntent().getBooleanExtra("manual", false);
        if (getIntent() != null) {
            ArrayList<String> list = getIntent().getStringArrayListExtra("pkgs");
            if (list != null) manualPkgs = list;
        }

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
        top.addView(tv("检测项目更新（测试版）", 18, TXT, true), new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView refresh = tv("重新识别", 13, ACC, true);
        refresh.setPadding(dp(10), dp(6), dp(6), dp(6));
        refresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { startScan(); }
        });
        PressFx.attach(refresh);
        top.addView(refresh);
        root.addView(top);

        statusView = tv("正在识别… 0%", 12, DIM, false);
        statusView.setPadding(dp(16), 0, dp(16), dp(8));
        root.addView(statusView);

        ScrollView sv = new ScrollView(this);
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
        startScan();
    }

    void startScan() {
        if (scanning) return;
        scanning = true;
        final int myGen = ++gen;
        listBox.removeAllViews();
        statusView.setText("正在识别… 0%");
        InstalledProjects.Cb cb = new InstalledProjects.Cb() {
            public void progress(final int done, final int total) {
                statusView.post(new Runnable() {
                    public void run() {
                        if (isFinishing() || myGen != gen) return;
                        int pct = total > 0 ? Math.min(100, done * 100 / total) : 0;
                        statusView.setText("正在识别… " + pct + "%");
                    }
                });
            }
            public void done(final List<InstalledProjects.App> list, final int scanned, final int candidates) {
                ui.post(new Runnable() {
                    public void run() {
                        scanning = false;
                        if (isFinishing() || myGen != gen) return;
                        render(list, scanned, candidates);
                    }
                });
            }
        };
        if (manual) InstalledProjects.scanSelected(this, manualPkgs, cb);
        else InstalledProjects.scan(this, cb);
    }

    void render(List<InstalledProjects.App> list, int scanned, int candidates) {
        int upd = 0;
        for (InstalledProjects.App a : list) if (a.hasUpdate) upd++;
        statusView.setText("共 " + list.size() + " 个结果，发现 " + upd + " 个可更新项目");
        listBox.removeAllViews();
        if (list.isEmpty()) {
            TextView none = tv(manual ? "所选应用都没有识别到对应的 GitHub 项目" : "暂未识别到对应的 GitHub 项目", 13, SUB, false);
            none.setGravity(Gravity.CENTER);
            none.setPadding(0, dp(60), 0, dp(20));
            listBox.addView(none);
            return;
        }
        PackageManager pm = getPackageManager();
        for (final InstalledProjects.App a : list) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(16), dp(12), dp(16), dp(12));
            card.setBackground(Glass.make(this, CARD, LINE, 18, true));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.bottomMargin = dp(12);
            listBox.addView(card, clp);

            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            ImageView icon = new ImageView(this);
            try {
                PackageInfo pi = pm.getPackageInfo(a.pkg, 0);
                if (pi != null && pi.applicationInfo != null) icon.setImageDrawable(pi.applicationInfo.loadIcon(pm));
            } catch (Exception ignore) {
            }
            head.addView(icon, new LinearLayout.LayoutParams(dp(Design.SIZE_40), dp(Design.SIZE_40)));
            TextView name = tv(a.label + "   v" + (a.installed == null || a.installed.isEmpty() ? "?" : a.installed),
                    15, TXT, true);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            nlp.leftMargin = dp(10);
            head.addView(name, nlp);
            String st;
            int col;
            if (a.hasUpdate) { st = "有更新！"; col = ACC; }
            else { st = "无更新"; col = DIM; }
            head.addView(tv(st, 12, col, a.hasUpdate));
            card.addView(head);

            TextView meta = tv(a.pkg + (a.repo != null ? "  ·  " + a.repo : ""), 12, DIM, false);
            meta.setPadding(0, dp(5), 0, 0);
            meta.setSingleLine(true);
            meta.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(meta);

            if (a.repo != null && a.repo.indexOf('/') > 0) {
                card.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        Nav.enterForward = true;
                        Nav.pendingEnterDir = 1;
                        Intent i = new Intent(InstalledResultsActivity.this, DetailActivity.class);
                        i.putExtra("repo", a.repo);
                        startActivity(i);
                        overridePendingTransition(0, 0);
                    }
                });
                PressFx.attach(card);
            }
        }
    }
}
