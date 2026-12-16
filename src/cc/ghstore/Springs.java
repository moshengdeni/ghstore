package cc.ghstore;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;

import java.util.WeakHashMap;

/** 物理弹簧动画（阻尼谐振子），用于页面抽屉过渡、卡片交错入场、按钮回弹。 */
public class Springs {

    public interface Setter {
        void set(float v);
    }

    private static final WeakHashMap<View, Object> txTok = new WeakHashMap<View, Object>();
    private static final WeakHashMap<View, Object> tyTok = new WeakHashMap<View, Object>();
    private static final WeakHashMap<View, Object> scTok = new WeakHashMap<View, Object>();
    private static final Handler H = new Handler(Looper.getMainLooper());

    public static void animate(final Setter setter, float from, final float to, float velocity,
                               final float stiffness, final float damping, long delayMs,
                               final Runnable end) {
        setter.set(from);
        H.postDelayed(new Runnable() {
            final float[] x = {from};
            final float[] v = {velocity};
            long last = 0;
            long t0 = SystemClock.uptimeMillis();

            public void run() {
                long now = System.nanoTime();
                if (last == 0) last = now;
                float dt = Math.min(0.033f, (now - last) / 1000000000f);
                last = now;
                int steps = Math.max(1, Math.round(dt / 0.004f));
                float sdt = dt / steps;
                for (int i = 0; i < steps; i++) {
                    float a = -stiffness * (x[0] - to) - damping * v[0];
                    v[0] += a * sdt;
                    x[0] += v[0] * sdt;
                }
                setter.set(x[0]);
                if ((Math.abs(x[0] - to) < 0.6f && Math.abs(v[0]) < 2f)
                        || SystemClock.uptimeMillis() - t0 > 2500) {
                    setter.set(to);
                    if (end != null) end.run();
                    return;
                }
                H.postDelayed(this, 16);
            }
        }, Math.max(0, delayMs));
    }

    public static void x(final View v, float from, final float to, long delay, final Runnable end) {
        final Object tok = new Object();
        synchronized (txTok) {
            txTok.put(v, tok);
        }
        animate(new Setter() {
            public void set(float val) {
                if (txTok.get(v) == tok) v.setTranslationX(val);
            }
        }, from, to, 0, 400f, 26f, delay, new Runnable() {
            public void run() {
                if (txTok.get(v) == tok && end != null) end.run();
            }
        });
    }

    public static void y(final View v, float from, final float to, long delay, final Runnable end) {
        y(v, from, to, delay, 520f, 27f, end);
    }

    public static void y(final View v, float from, final float to, long delay, final float stiffness, final float damping, final Runnable end) {
        final Object tok = new Object();
        synchronized (tyTok) {
            tyTok.put(v, tok);
        }
        animate(new Setter() {
            public void set(float val) {
                if (tyTok.get(v) == tok) v.setTranslationY(val);
            }
        }, from, to, 0, stiffness, damping, delay, new Runnable() {
            public void run() {
                if (tyTok.get(v) == tok && end != null) end.run();
            }
        });
    }

    public static void scale(final View v, float from, final float to, long delay, final Runnable end) {
        scale(v, from, to, delay, 560f, 28f, end);
    }

    public static void scale(final View v, float from, final float to, long delay, final float stiffness, final float damping, final Runnable end) {
        final Object tok = new Object();
        synchronized (scTok) {
            scTok.put(v, tok);
        }
        animate(new Setter() {
            public void set(float val) {
                if (scTok.get(v) == tok) {
                    v.setScaleX(val);
                    v.setScaleY(val);
                }
            }
        }, from, to, 0, stiffness, damping, delay, new Runnable() {
            public void run() {
                if (scTok.get(v) == tok && end != null) end.run();
            }
        });
    }
}
