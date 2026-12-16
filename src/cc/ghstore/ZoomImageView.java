package cc.ghstore;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.GestureDetector;
import android.widget.ImageView;

/** 支持双指缩放、拖动、双击放大/还原的图片视图。 */
public class ZoomImageView extends ImageView {

    private ScaleGestureDetector sgd;
    private GestureDetector gd;
    private float scale = 1f;
    private float dx = 0, dy = 0;

    public ZoomImageView(Context c) {
        super(c);
        setScaleType(ScaleType.FIT_CENTER);
        sgd = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                float ns = scale * d.getScaleFactor();
                if (ns < 1f) ns = 1f;
                if (ns > 5f) ns = 5f;
                scale = ns;
                if (scale <= 1f) { dx = 0; dy = 0; }
                apply();
                return true;
            }
        });
        gd = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onScroll(MotionEvent e1, MotionEvent e2, float distX, float distY) {
                if (scale > 1f) {
                    dx -= distX;
                    dy -= distY;
                    apply();
                }
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                scale = scale > 1.5f ? 1f : 2.5f;
                if (scale == 1f) { dx = 0; dy = 0; }
                apply();
                return true;
            }
        });
    }

    private void apply() {
        setScaleX(scale);
        setScaleY(scale);
        setTranslationX(dx);
        setTranslationY(dy);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        sgd.onTouchEvent(e);
        gd.onTouchEvent(e);
        return true;
    }
}
