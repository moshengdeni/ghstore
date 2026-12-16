package cc.ghstore;

import android.view.MotionEvent;
import android.view.View;

/** 按钮按压：轻微缩小，松手用弹簧回弹（阻尼弹性微缩反馈）。 */
public class PressFx {
    public static void attach(final View v) {
        if (v == null) return;
        v.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View view, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    view.animate().cancel();
                    view.animate().scaleX(0.93f).scaleY(0.93f).setDuration(70).start();
                } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    view.animate().cancel();
                    Springs.scale(view, Math.min(view.getScaleX(), 0.999f), 1f, 0, null);
                }
                return false;
            }
        });
    }
}
