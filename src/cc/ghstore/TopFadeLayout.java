package cc.ghstore;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.widget.FrameLayout;

/** 只让容器顶部一小条区域逐渐透明，底层可以透出真实页面背景（含毛玻璃色斑）。 */
public class TopFadeLayout extends FrameLayout {
    private final Paint mask = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int fadeHeight = 0;
    private boolean active = false;

    public TopFadeLayout(Context c) {
        super(c);
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
    }

    public void setFadeHeight(int px) {
        fadeHeight = Math.max(0, px);
        invalidate();
    }

    public void setFadeActive(boolean on) {
        if (active == on) return;
        active = on;
        invalidate();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (!active || fadeHeight <= 0 || w <= 0 || h <= 0) {
            super.dispatchDraw(canvas);
            return;
        }
        int fh = Math.min(fadeHeight, h);
        int save = canvas.saveLayer(0, 0, w, h, null, Canvas.ALL_SAVE_FLAG);
        super.dispatchDraw(canvas);
        mask.setShader(new LinearGradient(0, 0, 0, fh,
                0x00000000, 0xFF000000, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, fh, mask);
        canvas.restoreToCount(save);
    }
}
