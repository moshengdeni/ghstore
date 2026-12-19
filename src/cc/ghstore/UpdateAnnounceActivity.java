package cc.ghstore;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 更新公告：软件更新后第一次进入时展示，突出本次更新重点。 */
public class UpdateAnnounceActivity extends Activity {

    boolean intro = false;
    Palette p;
    int BG, CARD, LINE, TXT, SUB, DIM, ACC, ONACC, ERR;

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    TextView tv(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, android.graphics.Typeface.BOLD);
        return t;
    }

    String versionName() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return pi.versionName == null ? "" : pi.versionName;
        } catch (Exception e) {
            return "";
        }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        intro = true;
        // 公告展示后当前版本视为已查看，下次启动不再弹出
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            int vc = android.os.Build.VERSION.SDK_INT >= 28
                    ? (int) pi.getLongVersionCode() : pi.versionCode;
            if (vc > 0) Prefs.setSeenUpdateVersion(this, vc);
        } catch (Exception ignore) {
        }
        p = Palette.of(this);
        BG = p.bg; CARD = p.card; LINE = p.line; TXT = p.text; SUB = p.sub;
        DIM = p.dim; ACC = p.accent; ONACC = p.onAccent; ERR = p.err;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Glass.bg(this));

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(22), dp(22), dp(20));
        sv.addView(content, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        TextView badge = tv("版本更新  ·  v" + versionName(), 12, ACC, true);
        badge.setGravity(Gravity.CENTER);
        badge.setPadding(dp(14), dp(6), dp(14), dp(6));
        badge.setBackground(Glass.make(this, Glass.wash(ACC), 0, 999, false));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.CENTER_HORIZONTAL;
        content.addView(badge, blp);

        TextView title = tv("更新公告", 26, TXT, true);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(16);
        content.addView(title, tlp);

        // 重要更新警示，放在最显眼的位置
        TextView warn = tv("！！！\n修复重要漏洞\n！！！", 21, 0xFFFFFFFF, true);
        warn.setGravity(Gravity.CENTER);
        warn.setLineSpacing(0, 1.12f);
        warn.setPadding(dp(16), dp(12), dp(16), dp(12));
        warn.setBackground(Glass.make(this, ERR, 0, 18, true));
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wlp.topMargin = dp(12);
        wlp.bottomMargin = dp(18);
        content.addView(warn, wlp);

        // 重点功能大卡片
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(20), dp(18), dp(20), dp(18));
        hero.setBackground(Glass.make(this, ACC, 0, 22, true));
        TextView heroTag = tv("重点功能", 12, ONACC, true);
        hero.addView(heroTag);
        TextView heroTitle = tv("AI 筛选", 24, ONACC, true);
        LinearLayout.LayoutParams htlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        htlp.topMargin = dp(6);
        hero.addView(heroTitle, htlp);
        TextView heroBody = tv("用自然语言描述需求，自动搜索 GitHub 和网页信息，给出评分和推荐理由；支持多轮追问、历史记录与「新对话」。", 14, ONACC, false);
        heroBody.setLineSpacing(0, 1.12f);
        LinearLayout.LayoutParams hblp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hblp.topMargin = dp(8);
        hero.addView(heroBody, hblp);
        content.addView(hero, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        content.addView(feature("页面切换更顺手",
                "主页、下载、收藏、我的在同一页面平面中切换；推荐和星榜独立成页；切页时停止滚动惯性。"));
        content.addView(feature("下载后可保存到任意位置",
                "主页、搜索、详情和下载页都能保存，通过系统文件夹选择器自选目录；非 APK 下载只显示「下载中」。"));
        content.addView(feature("界面与毛玻璃重做",
                "毛玻璃重新设计，dock 背景更厚实；顶部 20dp 透明渐隐，透明按钮保留清晰描边。"));

        root.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView start = tv("开始体验", 16, ONACC, true);
        start.setGravity(Gravity.CENTER);
        start.setPadding(dp(16), dp(15), dp(16), dp(15));
        start.setBackground(Glass.make(this, ACC, 0, 999, false));
        PressFx.attach(start);
        start.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                enterApp();
            }
        });
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stlp.setMargins(dp(22), dp(10), dp(22), dp(16));
        root.addView(start, stlp);

        setContentView(root);
        Bars.full(this, root);
    }

    LinearLayout feature(String title, String body) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(Glass.make(this, CARD, LINE, 18, true));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(12);
        card.setLayoutParams(clp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView dot = tv("●", 12, ACC, false);
        dot.setPadding(0, 0, dp(8), 0);
        row.addView(dot);
        row.addView(tv(title, 16, TXT, true));
        card.addView(row);

        TextView b = tv(body, 13, SUB, false);
        b.setLineSpacing(0, 1.1f);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(7);
        card.addView(b, blp);
        return card;
    }

    void enterApp() {
        Intent i = new Intent(this, DockHostActivity.class);
        // 开始体验后播放入场加载动画，与开屏后进入主页的动画一致
        i.putExtra("intro", true);
        startActivity(i);
        overridePendingTransition(0, 0);
        finish();
    }

    @Override
    public void onBackPressed() {
        enterApp();
    }
}
