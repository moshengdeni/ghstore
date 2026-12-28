package cc.ghstore;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;

/** 折叠区域展开/收起：高度与透明度平滑过渡，减少动态效果时直接切换。 */
public final class UiAnim {
    private UiAnim() {}

    public static void toggle(final View v, final boolean open) {
        if (v == null) return;
        if (Motion.reduced(v.getContext())) {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp != null) { lp.height = ViewGroup.LayoutParams.WRAP_CONTENT; v.setLayoutParams(lp); }
            v.setAlpha(1f);
            v.setVisibility(open ? View.VISIBLE : View.GONE);
            return;
        }
        final ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp == null) { v.setVisibility(open ? View.VISIBLE : View.GONE); return; }
        v.animate().cancel();
        if (open) {
            if (v.getVisibility() == View.VISIBLE && lp.height == ViewGroup.LayoutParams.WRAP_CONTENT) return;
            int width = v.getWidth();
            View parent = v.getParent() instanceof View ? (View) v.getParent() : null;
            if (width <= 0 && parent != null) width = parent.getWidth();
            if (width <= 0) width = v.getResources().getDisplayMetrics().widthPixels;
            v.setVisibility(View.VISIBLE);
            v.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            final int target = Math.max(1, v.getMeasuredHeight());
            lp.height = 0;
            v.setLayoutParams(lp);
            v.setAlpha(0f);
            v.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            final int startH = (v.getVisibility() == View.VISIBLE && lp.height > 0 && lp.height != ViewGroup.LayoutParams.WRAP_CONTENT)
                    ? Math.min(lp.height, target) : 0;
            ValueAnimator va = ValueAnimator.ofInt(startH, target);
            va.setDuration(Motion.PANEL_MS);
            va.setInterpolator(Motion.STANDARD);
            va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator a) {
                    int h = (Integer) a.getAnimatedValue();
                    ViewGroup.LayoutParams p = v.getLayoutParams();
                    if (p == null) return;
                    p.height = h;
                    v.setLayoutParams(p);
                    v.setAlpha(Math.min(1f, h / (float) target));
                }
            });
            va.addListener(new AnimatorListenerAdapter() {
                public void onAnimationEnd(Animator a) {
                    ViewGroup.LayoutParams p = v.getLayoutParams();
                    if (p != null) { p.height = ViewGroup.LayoutParams.WRAP_CONTENT; v.setLayoutParams(p); }
                    v.setAlpha(1f);
                    v.setLayerType(View.LAYER_TYPE_NONE, null);
                }
            });
            va.start();
        } else {
            if (v.getVisibility() != View.VISIBLE) return;
            final int start = v.getHeight();
            if (start <= 0) { v.setVisibility(View.GONE); return; }
            v.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            ValueAnimator va = ValueAnimator.ofInt(start, 0);
            va.setDuration(240L);
            va.setInterpolator(Motion.EXIT);
            va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator a) {
                    ViewGroup.LayoutParams p = v.getLayoutParams();
                    if (p == null) return;
                    int h = (Integer) a.getAnimatedValue();
                    p.height = h;
                    v.setLayoutParams(p);
                    v.setAlpha(Math.max(0f, h / (float) start));
                }
            });
            va.addListener(new AnimatorListenerAdapter() {
                public void onAnimationEnd(Animator a) {
                    ViewGroup.LayoutParams p = v.getLayoutParams();
                    if (p != null) { p.height = ViewGroup.LayoutParams.WRAP_CONTENT; v.setLayoutParams(p); }
                    v.setVisibility(View.GONE);
                    v.setAlpha(1f);
                    v.setLayerType(View.LAYER_TYPE_NONE, null);
                }
            });
            va.start();
        }
    }
}
