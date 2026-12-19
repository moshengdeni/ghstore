package cc.ghstore;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 首次启动引导页。 */
public class OnboardingActivity extends Activity {
    Palette p;
    int BG, CARD, LINE, TXT, SUB, DIM, ACC;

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
        BG = p.bg; CARD = p.card; LINE = p.line; TXT = p.text; SUB = p.sub; DIM = p.dim; ACC = p.accent;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Glass.bg(this));
        ScrollView sv = new ScrollView(this);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(60), dp(24), dp(30));
        sv.addView(box, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView logo = tv("代码货架", 28, ACC, true);
        box.addView(logo);
        TextView sub = tv("发现、下载和更新开源 Android 项目", 14, SUB, false);
        sub.setPadding(0, dp(8), 0, dp(28));
        box.addView(sub);

        addItem(box, "发现项目", "搜索 GitHub 开源项目，查看 README、图片和社区讨论。");
        addItem(box, "下载安装", "选择需要的版本和安装包，下载后安装到手机。");
        addItem(box, "检测更新（测试版）", "识别手机里已安装应用对应的 GitHub 项目，检测有没有新版本。");
        addItem(box, "后台检查", "允许通知后，后台定时检查更新并提醒。");

        TextView start = tv("开始使用", 15, p.onAccent, true);
        start.setGravity(Gravity.CENTER);
        start.setPadding(dp(16), dp(14), dp(16), dp(14));
        start.setBackground(Glass.make(this, ACC, 0, 18, true));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(24);
        box.addView(start, slp);
        PressFx.attach(start);
        start.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Prefs.setOnboarded(OnboardingActivity.this, true);
                if (Build.VERSION.SDK_INT >= 33
                        && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 9102);
                }
                startActivity(new Intent(OnboardingActivity.this, DockHostActivity.class));
                overridePendingTransition(0, 0);
                finish();
            }
        });
        root.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);
        Bars.full(this, root);
        Bars.applyIconFlags(this);
    }

    void addItem(LinearLayout parent, String title, String desc) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        card.setBackground(Glass.make(this, CARD, LINE, 18, true));
        card.addView(tv(title, 14, TXT, true));
        TextView d = tv(desc, 12, SUB, false);
        d.setPadding(0, dp(4), 0, 0);
        card.addView(d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        parent.addView(card, lp);
    }
}
