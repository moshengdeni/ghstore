package cc.ghstore;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 开屏动画：图标弹性入场、光晕脉冲、名称逐字弹入、强调线展开，再整体渐隐进入主页。 */
public class SplashActivity extends Activity {
    boolean going = false;
    final Handler ui = new Handler(Looper.getMainLooper());

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Palette p = Palette.of(this);
        final int splashBg = p.bg;
        // 即使关闭开屏动画，也先铺上应用背景，避免透明 SplashTheme 露出桌面/白色闪屏。
        getWindow().setBackgroundDrawable(new ColorDrawable(splashBg));
        if (!Prefs.splashOn(this)) {
            FrameLayout quiet = new FrameLayout(this);
            quiet.setBackgroundColor(splashBg);
            setContentView(quiet);
            Bars.full(this, quiet);
            Bars.applyIconFlags(this);
            goMain();
            return;
        }
        final FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(splashBg);

        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);

        // 图标舞台：图标居中，背后是强调色光晕
        final FrameLayout stage = new FrameLayout(this);
        int stageSize = dp(196);
        final View halo = new View(this);
        GradientDrawable hd = new GradientDrawable();
        hd.setShape(GradientDrawable.OVAL);
        hd.setColor((p.accent & 0x00FFFFFF) | 0x26000000);
        halo.setBackground(hd);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(dp(132), dp(132));
        hlp.gravity = Gravity.CENTER;
        stage.addView(halo, hlp);

        final ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(dp(112), dp(112));
        llp.gravity = Gravity.CENTER;
        stage.addView(logo, llp);
        box.addView(stage, new LinearLayout.LayoutParams(stageSize, stageSize));

        // 名称逐字弹入
        final LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER);
        String[] chars = {"代", "码", "货", "架"};
        final TextView[] nameViews = new TextView[chars.length];
        for (int i = 0; i < chars.length; i++) {
            TextView ch = new TextView(this);
            ch.setText(chars[i]);
            ch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 32);
            ch.setTextColor(p.text);
            ch.setTypeface(null, android.graphics.Typeface.BOLD);
            ch.setGravity(Gravity.CENTER);
            ch.setPadding(dp(1), 0, dp(1), 0);
            ch.setAlpha(0f);
            ch.setTranslationY(dp(18));
            ch.setScaleX(0.72f);
            ch.setScaleY(0.72f);
            nameRow.addView(ch);
            nameViews[i] = ch;
        }
        LinearLayout.LayoutParams nrlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nrlp.topMargin = dp(6);
        box.addView(nameRow, nrlp);

        // 名称下方的强调色短线
        final View line = new View(this);
        line.setBackgroundColor(p.accent);
        LinearLayout.LayoutParams lineLp = new LinearLayout.LayoutParams(dp(42), dp(3));
        lineLp.topMargin = dp(10);
        box.addView(line, lineLp);

        final TextView sub = new TextView(this);
        sub.setText("发现 · 浏览 · 了解开源项目");
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setTextColor(p.dim);
        sub.setGravity(Gravity.CENTER);
        sub.setAlpha(0f);
        sub.setTranslationY(dp(10));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(12);
        box.addView(sub, slp);

        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.CENTER;
        root.addView(box, blp);
        box.setTranslationY(-dp(20));
        setContentView(root);
        Bars.full(this, root);
        Bars.applyIconFlags(this);

        // 图标弹性放大 + 轻微回正旋转
        logo.setAlpha(0f);
        logo.setScaleX(0.52f);
        logo.setScaleY(0.52f);
        logo.setRotation(-10f);
        logo.setTranslationY(dp(20));
        logo.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .rotation(0f).translationY(0f)
                .setDuration(680).setInterpolator(new OvershootInterpolator(1.25f)).start();

        // 图标光晕扩散两次
        halo.setScaleX(0.55f);
        halo.setScaleY(0.55f);
        halo.setAlpha(0.55f);
        halo.animate().scaleX(1.5f).scaleY(1.5f).alpha(0f)
                .setDuration(900).setInterpolator(new DecelerateInterpolator()).start();
        ui.postDelayed(new Runnable() {
            public void run() {
                if (going || isFinishing()) return;
                halo.animate().cancel();
                halo.setScaleX(0.66f);
                halo.setScaleY(0.66f);
                halo.setAlpha(0.40f);
                halo.animate().scaleX(1.6f).scaleY(1.6f).alpha(0f)
                        .setDuration(880).setInterpolator(new DecelerateInterpolator()).start();
            }
        }, 540);

        // 名称逐字弹入
        for (int i = 0; i < nameViews.length; i++) {
            nameViews[i].animate().alpha(1f).translationY(0f)
                    .scaleX(1f).scaleY(1f)
                    .setStartDelay(110 + i * 70L)
                    .setDuration(430).setInterpolator(new OvershootInterpolator(1.1f)).start();
        }

        // 强调线从中间展开
        line.setScaleX(0f);
        line.setAlpha(0.9f);
        line.animate().scaleX(1f).alpha(1f)
                .setStartDelay(340).setDuration(380)
                .setInterpolator(new DecelerateInterpolator()).start();

        // 副标题随后浮入
        sub.animate().alpha(1f).translationY(0f)
                .setStartDelay(400).setDuration(400)
                .setInterpolator(new DecelerateInterpolator()).start();

        // 停留期间图标轻轻悬浮（等入场动画完成后再启动，避免同一属性动画互相覆盖）
        ui.postDelayed(new Runnable() {
            public void run() {
                if (going || isFinishing()) return;
                logo.animate().translationY(-dp(5))
                        .setDuration(560)
                        .setInterpolator(new AccelerateDecelerateInterpolator())
                        .withEndAction(new Runnable() {
                            public void run() {
                                if (going || isFinishing()) return;
                                logo.animate().translationY(0f).setDuration(560)
                                        .setInterpolator(new AccelerateDecelerateInterpolator()).start();
                            }
                        }).start();
            }
        }, 760);

        // 整体上浮淡出后进入主页
        ui.postDelayed(new Runnable() {
            public void run() {
                if (going || isFinishing()) return;
                box.animate().alpha(0f).translationY(-dp(18))
                        .scaleX(1.015f).scaleY(1.015f)
                        .setDuration(420).setInterpolator(new DecelerateInterpolator())
                        .withEndAction(new Runnable() {
                            public void run() {
                                goMain();
                            }
                        }).start();
            }
        }, 1680);
        // 兜底进入
        ui.postDelayed(new Runnable() {
            public void run() {
                goMain();
            }
        }, 2400);
    }

    void goMain() {
        if (going || isFinishing()) return;
        going = true;
        ui.removeCallbacksAndMessages(null);
        new Thread(new Runnable() {
            public void run() {
                final boolean banned = Backend.heartbeatSync(SplashActivity.this, 1800);
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        if (banned) {
                            startActivity(new Intent(SplashActivity.this, BannedActivity.class));
                            overridePendingTransition(0, 0);
                            finish();
                        } else enterAfterCheck();
                    }
                });
            }
        }).start();
    }

    void enterAfterCheck() {
        if (!Prefs.onboarded(this)) {
            startActivity(new Intent(this, OnboardingActivity.class));
            overridePendingTransition(0, 0);
            finish();
            return;
        }
        Intent i = new Intent(this, DockHostActivity.class);
        i.putExtra("intro", true);
        startActivity(i);
        overridePendingTransition(0, 0);
        finish();
    }
}
