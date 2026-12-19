package cc.ghstore;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 开屏动画：Logo 弹出 → 停留 → 渐隐，总时长约 2 秒；可在“我的”页关闭。 */
public class SplashActivity extends Activity {
    boolean going = false;
    final Handler ui = new Handler(Looper.getMainLooper());

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Prefs.splashOn(this)) {
            goMain();
            return;
        }
        // 开屏背景/文字跟随 App 内当前亮色或暗色主题；窗口底铺成同样颜色，避免先闪一下
        Palette p = Palette.of(this);
        final int splashBg = p.bg;
        getWindow().setBackgroundDrawable(new ColorDrawable(splashBg));
        final FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(splashBg);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);

        final ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int size = dp(104);
        box.addView(logo, new LinearLayout.LayoutParams(size, size));

        final TextView title = new TextView(this);
        title.setText("代码货架");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setTextColor(p.text);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(18);
        box.addView(title, tlp);

        final TextView sub = new TextView(this);
        sub.setText("发现 · 浏览 · 了解开源项目");
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setTextColor(p.dim);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(8);
        box.addView(sub, slp);

        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.CENTER;
        root.addView(box, blp);
        box.setTranslationY(-dp(28));
        setContentView(root);
        Bars.full(this, root);
        Bars.applyIconFlags(this);

        // 弹出：首帧就显示 Logo（不再从透明开始，避免整屏空白闪一下），缩放到回弹放大
        logo.setScaleX(0.72f);
        logo.setScaleY(0.72f);
        logo.setAlpha(1f);
        logo.animate().scaleX(1f).scaleY(1f)
                .setDuration(520).setInterpolator(new OvershootInterpolator(1.5f)).start();
        title.setTranslationY(dp(8));
        title.animate().translationY(0).setStartDelay(80)
                .setDuration(420).setInterpolator(new DecelerateInterpolator()).start();
        sub.setAlpha(1f);

        // 停留后整体渐隐，渐隐结束进入主页（总时长约 2 秒）
        ui.postDelayed(new Runnable() {
            public void run() {
                root.animate().alpha(0f).setDuration(500)
                        .setInterpolator(new DecelerateInterpolator())
                        .withEndAction(new Runnable() {
                            public void run() {
                                goMain();
                            }
                        }).start();
            }
        }, 1500);
        // 兜底：动画未正常结束时也在 2.2 秒内进入主页
        ui.postDelayed(new Runnable() {
            public void run() {
                goMain();
            }
        }, 2200);
    }

    void goMain() {
        if (going || isFinishing()) return;
        going = true;
        ui.removeCallbacksAndMessages(null);
        if (!Prefs.onboarded(this)) {
            startActivity(new Intent(this, OnboardingActivity.class));
            overridePendingTransition(0, 0);
            finish();
            return;
        }
        int vc = 0;
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            vc = android.os.Build.VERSION.SDK_INT >= 28
                    ? (int) pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception ignore) {
        }
        Intent i;
        if (vc > 0 && Prefs.seenUpdateVersion(this) != vc) {
            // 开屏动画结束后先显示更新公告
            i = new Intent(this, UpdateAnnounceActivity.class);
        } else {
            i = new Intent(this, DockHostActivity.class);
        }
        i.putExtra("intro", true);
        startActivity(i);
        overridePendingTransition(0, 0);
        finish();
    }
}
