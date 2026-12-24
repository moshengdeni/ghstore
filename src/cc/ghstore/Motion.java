package cc.ghstore;

import android.app.Dialog;
import android.content.Context;
import android.provider.Settings;
import android.view.View;
import android.view.Window;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

/** 全局动效参数：所有组件统一使用这里的曲线、时长和缩放范围。 */
public final class Motion {
    private Motion() {}

    // cubic-bezier(0.22, 1, 0.36, 1)：移动、展开、页面切换
    public static final Interpolator STANDARD =
            new PathInterpolator(0.22f, 1f, 0.36f, 1f);
    // cubic-bezier(0.34, 1.56, 0.64, 1)：按压回弹、弹窗/卡片进入
    public static final Interpolator SPRING =
            new PathInterpolator(0.34f, 1.56f, 0.64f, 1f);
    // cubic-bezier(0.4, 0, 1, 1)：退出、关闭，略快于进入
    public static final Interpolator EXIT =
            new PathInterpolator(0.4f, 0f, 1f, 1f);

    public static final long PRESS_IN_MS = 160L;
    public static final long PRESS_OUT_MS = 190L;
    public static final long SMALL_MS = 200L;
    public static final long CARD_MS = 300L;
    public static final long PANEL_MS = 320L;
    public static final long PAGE_MS = 400L;
    public static final long DIALOG_IN_MS = 280L;
    public static final long DIALOG_OUT_MS = 200L;
    public static final long STAGGER_MS = 55L;

    public static final float PRESS_SCALE = 0.95f;
    public static final float REBOUND_SCALE = 1.03f;
    public static final float CARD_PRESS_SCALE = 0.97f;

    public static boolean reduced(Context c) {
        if (c == null) return false;
        try {
            float s = Settings.Global.getFloat(c.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            if (s == 0f) return true;
            int rm = Settings.Global.getInt(c.getContentResolver(), "reduce_motion", 0);
            return rm == 1;
        } catch (Exception ignore) {
            return false;
        }
    }

    public static long ms(Context c, long normal) {
        return reduced(c) ? 0L : normal;
    }

    public static int dp(Context c, int v) {
        return (int) (v * c.getResources().getDisplayMetrics().density);
    }

    public static void dialogIn(Dialog d, View content) {
        if (d == null || content == null) return;
        if (reduced(content.getContext())) return;
        content.setAlpha(0f);
        content.setScaleX(0.92f);
        content.setScaleY(0.92f);
        content.setTranslationY(dp(content.getContext(), 16));
        content.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                .setDuration(DIALOG_IN_MS).setInterpolator(SPRING).start();
    }

    /** 先播放退出动画，再真正 dismiss；调用方不要在外部重复 dismiss。 */
    public static void dialogOut(final Dialog d, View content, final Runnable after) {
        if (d == null || content == null || !d.isShowing()) {
            if (after != null) after.run();
            return;
        }
        if (reduced(content.getContext())) {
            d.dismiss();
            if (after != null) after.run();
            return;
        }
        content.animate().cancel();
        content.animate().alpha(0f).scaleX(0.94f).scaleY(0.94f)
                .translationY(dp(content.getContext(), 10))
                .setDuration(DIALOG_OUT_MS).setInterpolator(EXIT)
                .withEndAction(new Runnable() {
                    public void run() {
                        try { d.dismiss(); } catch (Exception ignore) {}
                        if (after != null) after.run();
                    }
                }).start();
    }

    public static void bindFocus(final View v) {
        if (v == null) return;
        v.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View view, boolean hasFocus) {
                if (reduced(view.getContext())) return;
                view.animate().cancel();
                view.animate().scaleX(hasFocus ? 1.012f : 1f)
                        .scaleY(hasFocus ? 1.012f : 1f)
                        .setDuration(SMALL_MS)
                        .setInterpolator(hasFocus ? SPRING : STANDARD).start();
            }
        });
    }
}
