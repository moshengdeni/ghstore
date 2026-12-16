package cc.ghstore;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;

/** 圆角背景工厂：亮/暗平面色；毛玻璃开关开启后为磨砂卡片 + 柔色斑底板（随亮/暗适配）。 */
public class Glass {

    public static GradientDrawable flat(int fill, int stroke, float radiusDp, float density) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radiusDp * density);
        if (stroke != 0) g.setStroke(Math.max(1, Math.round(density * 0.5f)), stroke);
        return g;
    }

    public static Drawable make(Context c, int fill, int stroke, float radiusDp, boolean big) {
        Palette p = Palette.of(c);
        float d = c.getResources().getDisplayMetrics().density;
        if (p.glass && fill == p.card) {
            return new FrostCard(radiusDp * d, d, stroke != 0, p.light);
        }
        return flat(fill, stroke, radiusDp, d);
    }

    /** 页面背景：所有主题都与亮/暗普通模式一致（毛玻璃只改卡片材质，不改背景）。 */
    public static Drawable bg(Context c) {
        return new ColorDrawable(Palette.of(c).bg);
    }

    /** 顶部导航栏统一底色：所有主题都与页面背景同色。 */
    public static int navColor(Context c) {
        return Palette.of(c).bg;
    }

    /** 顶部渐隐遮罩：从遮罩色渐隐到透明。 */
    public static Drawable topFade(int color) {
        int top = color | 0xFF000000;
        int bottom = color & 0x00FFFFFF;
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, bottom});
    }

    /** 磨砂卡片：亮色为白色通透渐变，暗色为深色通透渐变；带顶部柔光与细描边。 */
    static class FrostCard extends Drawable {
        final float radius, density;
        final boolean stroke, light;
        final RectF r = new RectF();
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);

        FrostCard(float radius, float density, boolean stroke, boolean light) {
            this.radius = radius;
            this.density = density;
            this.stroke = stroke;
            this.light = light;
        }

        @Override
        protected void onBoundsChange(Rect b) {
            r.set(b);
            if (light) {
                fill.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                        0xE8FFFFFF, 0x9EFFFFFF, Shader.TileMode.CLAMP));
                sheen.setShader(new LinearGradient(b.left, b.top, b.right, b.top + b.height() / 2f,
                        0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                edge.setColor(0xE6FFFFFF);
            } else {
                fill.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                        0xCC1B212B, 0x99151A22, Shader.TileMode.CLAMP));
                sheen.setShader(new LinearGradient(b.left, b.top, b.right, b.top + b.height() / 2f,
                        0x1AFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                edge.setColor(0x33FFFFFF);
            }
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(Math.max(1f, density * 0.8f));
        }

        @Override
        public void draw(Canvas c) {
            if (r.isEmpty()) return;
            c.drawRoundRect(r, radius, radius, fill);
            c.drawRoundRect(r, radius, radius, sheen);
            if (stroke) c.drawRoundRect(r, radius, radius, edge);
        }

        @Override
        public void getOutline(Outline outline) {
            if (!r.isEmpty()) outline.setRoundRect((int) r.left, (int) r.top,
                    (int) r.right, (int) r.bottom, radius);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }
}
