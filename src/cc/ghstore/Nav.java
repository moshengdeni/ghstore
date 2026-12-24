package cc.ghstore;

import android.view.View;

/** 页面转场：旧页轻轻缩小淡出，新页从对应方向进入并回弹稳定；跟随系统减少动态效果。 */
public class Nav {
    /** true：前进（目标序号大于当前）；false：后退。 */
    public static boolean enterForward = true;
    /** +1：内容从右侧进入；-1：从左侧进入；0：不做进入动画。 */
    public static int pendingEnterDir = 0;
    /** dock 切换时目标页面使用整页滑入。 */
    public static boolean pendingFullSlide = false;

    public static final long ENTER_MS = 400;
    public static final long EXIT_MS = 320;
    static final android.view.animation.Interpolator EASE = Motion.STANDARD;

    public static void enter(final View v, final float offset) {
        if (v == null) return;
        v.animate().cancel();
        if (Motion.reduced(v.getContext())) {
            v.setAlpha(1f);
            v.setTranslationX(0f);
            v.setScaleX(1f);
            v.setScaleY(1f);
            return;
        }
        v.setAlpha(0f);
        v.setTranslationX(offset * 0.55f);
        v.setScaleX(0.97f);
        v.setScaleY(0.97f);
        v.animate().alpha(1f).translationX(0f).scaleX(1f).scaleY(1f)
                .setDuration(ENTER_MS).setInterpolator(EASE).start();
    }

    /** 旧页轻微缩小、淡出并向反方向退出；结束后回调。 */
    public static void exit(View v, float offset, final Runnable end) {
        if (v == null) {
            if (end != null) end.run();
            return;
        }
        v.animate().cancel();
        if (Motion.reduced(v.getContext())) {
            v.setAlpha(1f);
            v.setTranslationX(0f);
            v.setScaleX(1f);
            v.setScaleY(1f);
            if (end != null) end.run();
            return;
        }
        v.animate().alpha(0f).translationX(offset * 0.65f)
                .scaleX(0.97f).scaleY(0.97f)
                .setDuration(EXIT_MS).setInterpolator(Motion.EXIT)
                .withEndAction(new Runnable() {
                    public void run() {
                        v.setAlpha(1f);
                        v.setTranslationX(0f);
                        v.setScaleX(1f);
                        v.setScaleY(1f);
                        if (end != null) end.run();
                    }
                }).start();
    }
}
