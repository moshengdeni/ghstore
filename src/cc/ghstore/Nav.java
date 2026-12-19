package cc.ghstore;

import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** 页面切换方向与统一的平移动画参数。 */
public class Nav {
    /** true：前进（目标序号大于当前）；false：后退。 */
    public static boolean enterForward = true;
    /** +1：内容从右侧进入；-1：从左侧进入；0：不做进入动画。 */
    public static int pendingEnterDir = 0;
    /** dock 切换时目标页面使用整页滑入。 */
    public static boolean pendingFullSlide = false;

    public static final long ENTER_MS = 260;
    public static final long EXIT_MS = 220;
    static final android.view.animation.PathInterpolator EASE =
            new android.view.animation.PathInterpolator(0.2f, 0.8f, 0.2f, 1f);

    /** 轻量页面入场：只做位移动画 + 硬件层，避免整屏 alpha 重绘。 */
    public static void enter(final View v, final float offset) {
        if (v == null) return;
        v.animate().cancel();
        v.setAlpha(1f);
        v.setTranslationX(offset);
        v.animate().translationX(0f).setDuration(ENTER_MS)
                .setInterpolator(EASE).start();
    }

    /** 轻量页面退出：短时平移，结束后执行回调。 */
    public static void exit(View v, float offset, Runnable end) {
        if (v == null) {
            if (end != null) end.run();
            return;
        }
        v.animate().cancel();
        v.animate().translationX(offset).setDuration(EXIT_MS)
                .setInterpolator(EASE).withEndAction(end).start();
    }
}
