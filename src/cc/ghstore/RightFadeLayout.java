package cc.ghstore;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.widget.FrameLayout;

/** 横向列表右端渐隐：擦除内容的 alpha，露出真实背景，而不是叠一块背景色。 */
public class RightFadeLayout extends FrameLayout {
    private final Paint mask = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int fadeWidth = 0;

    public RightFadeLayout(Context c) {
        super(c);
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
    }

    public void setFadeWidth(int px) {
        fadeWidth = Math.max(0, px);
        invalidate();
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (fadeWidth <= 0 || w <= 0 || h <= 0) {
            super.dispatchDraw(canvas);
            return;
        }
        int fw = Math.min(fadeWidth, w);
        int save = canvas.saveLayer(0, 0, w, h, null, Canvas.ALL_SAVE_FLAG);
        super.dispatchDraw(canvas);
        mask.setShader(new LinearGradient(w - fw, 0, w, 0,
                0xFF000000, 0x00000000, Shader.TileMode.CLAMP));
        canvas.drawRect(w - fw, 0, w, h, mask);
        canvas.restoreToCount(save);
    }
}
