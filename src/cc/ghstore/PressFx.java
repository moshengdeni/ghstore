package cc.ghstore;

import android.view.MotionEvent;
import android.view.View;

/** 全局按压反馈：按下缩小下沉，松开回弹到原尺寸；不做超过边界的放大，避免被父容器裁切。 */
public class PressFx {
    public static void attach(final View v) {
        if (v == null) return;
        v.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(final View view, MotionEvent e) {
                if (!view.isEnabled() || Motion.reduced(view.getContext())) return false;
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    view.animate().cancel();
                    view.animate().scaleX(Motion.PRESS_SCALE).scaleY(Motion.PRESS_SCALE)
                            .translationY(Motion.dp(view.getContext(), 1))
                            .setDuration(Motion.PRESS_IN_MS)
                            .setInterpolator(Motion.STANDARD).start();
                } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    view.animate().cancel();
                    view.animate().scaleX(Motion.REBOUND_SCALE).scaleY(Motion.REBOUND_SCALE)
                            .translationY(0f)
                            .setDuration(80)
                            .setInterpolator(Motion.SPRING)
                            .withEndAction(new Runnable() {
                                public void run() {
                                    view.animate().scaleX(1f).scaleY(1f)
                                            .setDuration(150)
                                            .setInterpolator(Motion.SPRING).start();
                                }
                            }).start();
                }
                return false;
            }
        });
        v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            public void onViewAttachedToWindow(View view) {}
            public void onViewDetachedFromWindow(View view) {
                view.animate().cancel();
                view.setScaleX(1f);
                view.setScaleY(1f);
                view.setTranslationY(0f);
            }
        });
    }

    /** 卡片专用按压：只做一次下压缩放，松开平滑回到 1，不做放大回弹。 */
    public static void attachPlain(final View v) {
        if (v == null) return;
        v.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(final View view, MotionEvent e) {
                if (!view.isEnabled() || Motion.reduced(view.getContext())) return false;
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    view.animate().cancel();
                    view.animate().scaleX(Motion.CARD_PRESS_SCALE)
                            .scaleY(Motion.CARD_PRESS_SCALE)
                            .setDuration(140)
                            .setInterpolator(Motion.STANDARD).start();
                } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    view.animate().cancel();
                    view.animate().scaleX(1f).scaleY(1f)
                            .setDuration(160)
                            .setInterpolator(Motion.STANDARD).start();
                }
                return false;
            }
        });
        v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            public void onViewAttachedToWindow(View view) {}
            public void onViewDetachedFromWindow(View view) {
                view.animate().cancel();
                view.setScaleX(1f);
                view.setScaleY(1f);
            }
        });
    }
}
