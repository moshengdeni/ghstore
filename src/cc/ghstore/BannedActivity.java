package cc.ghstore;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 设备被后台拉黑后的停用页：与主应用一致的玻璃面板、限制状态和重新检查入口。 */
public class BannedActivity extends Activity {
    boolean preview = false;
    boolean checking = false;
    final Handler ui = new Handler(Looper.getMainLooper());
    Palette p;
    TextView checkBtn, codeView;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        preview = getIntent() != null && getIntent().getBooleanExtra("preview", false);
        if (!preview && !Backend.isBanned(this)) { finish(); return; }
        p = Palette.of(this);
        buildUi();
    }

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    TextView button(String text, boolean primary) {
        TextView b = tv(text, 14, primary ? p.onAccent : p.text, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(18), dp(12), dp(18), dp(12));
        b.setBackground(primary
                ? Glass.make(this, p.accent, 0, 18, true)
                : Glass.make(this, p.card, p.line, 18, false));
        PressFx.attach(b);
        return b;
    }

    void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(Glass.bg(this));
        // 轻微红色氛围层，保留深色背景而不是整屏硬红。
        View wash = new View(this);
        wash.setBackgroundColor(0x16E5484D);
        root.addView(wash, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(24), dp(30), dp(24), dp(24));
        card.setBackground(Glass.make(this, p.card, p.line, 26, true));

        // 限制图标
        FrameLayout iconWrap = new FrameLayout(this);
        TextView icon = tv("!", 34, p.err, true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(Glass.make(this, 0x22E5484D, 0x44E5484D, 999, false));
        iconWrap.addView(icon, new FrameLayout.LayoutParams(dp(76), dp(76)));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(76), dp(76));
        ilp.bottomMargin = dp(18);
        card.addView(iconWrap, ilp);

        TextView title = tv(preview ? "访问已受限" : "此设备已停用", 22, p.text, true);
        title.setGravity(Gravity.CENTER);
        card.addView(title);

        TextView sub = tv(preview
                ? "这是封禁后的页面预览，可返回测试后台。"
                : "该设备已被管理员限制使用\n暂时无法进入代码货架", 14, p.sub, false);
        sub.setGravity(Gravity.CENTER);
        sub.setLineSpacing(0, 1.45f);
        sub.setPadding(0, dp(10), 0, 0);
        card.addView(sub);

        String code = Prefs.userCode(this);
        if (!code.isEmpty()) {
            LinearLayout codeBox = new LinearLayout(this);
            codeBox.setOrientation(LinearLayout.VERTICAL);
            codeBox.setGravity(Gravity.CENTER_HORIZONTAL);
            codeBox.setPadding(dp(18), dp(12), dp(18), dp(12));
            codeBox.setBackground(Glass.make(this, p.bg, p.line, 14, false));
            codeBox.addView(tv("设备编码", 11, p.dim, false));
            codeView = tv(code, 15, p.text, true);
            codeView.setPadding(0, dp(4), 0, 0);
            codeBox.addView(codeView);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.topMargin = dp(18);
            card.addView(codeBox, clp);
        }

        TextView tip = tv("如需恢复使用，请联系管理员并提供设备编码。", 12, p.dim, false);
        tip.setGravity(Gravity.CENTER);
        tip.setPadding(0, dp(18), 0, dp(20));
        card.addView(tip);

        if (preview) {
            TextView back = button("返回测试后台", true);
            back.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { finish(); }
            });
            card.addView(back, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        } else {
            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            TextView again = button("重新检查", false);
            again.setLayoutParams(new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            again.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (checking) return;
                    checking = true;
                    again.setEnabled(false);
                    again.setAlpha(0.55f);
                    Backend.heartbeatAsync(BannedActivity.this, new Runnable() {
                        public void run() {
                            checking = false;
                            if (isFinishing() || isDestroyed()) return;
                            if (!Backend.isBanned(BannedActivity.this)) {
                                startActivity(new android.content.Intent(BannedActivity.this, DockHostActivity.class));
                                finish();
                            } else {
                                again.setEnabled(true);
                                again.setAlpha(1f);
                                android.widget.Toast.makeText(BannedActivity.this,
                                        "仍未解除，请联系管理员", android.widget.Toast.LENGTH_SHORT).show();
                            }
                        }
                    });
                }
            });
            actions.addView(again);
            TextView quit = button("退出应用", true);
            LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            qlp.leftMargin = dp(10);
            actions.addView(quit, qlp);
            quit.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { finishAffinity(); }
            });
            card.addView(actions, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        clp.gravity = Gravity.CENTER;
        clp.leftMargin = dp(20); clp.rightMargin = dp(20);
        root.addView(card, clp);
        setContentView(root);
        Bars.full(this, root);
        Bars.applyIconFlags(this);

        // 入场动效；减少动态效果时直接显示最终状态。
        if (!Motion.reduced(this)) {
            card.setAlpha(0f);
            card.setTranslationY(dp(22));
            card.setScaleX(0.96f);
            card.setScaleY(0.96f);
            card.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                    .setDuration(Motion.PAGE_MS).setInterpolator(Motion.STANDARD).start();
        }
    }

    @Override
    public void onBackPressed() {
        if (preview) finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ui.removeCallbacksAndMessages(null);
    }
}
