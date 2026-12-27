package cc.ghstore;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Bitmap;
import android.view.View;
import android.view.ViewParent;
import android.view.ViewTreeObserver;

/** 圆角背景工厂：亮/暗平面色；开启毛玻璃时只对卡片/底栏/弹窗应用磨砂材质，不模糊页面背景。 */
public class Glass {

    public static GradientDrawable flat(int fill, int stroke, float radiusDp, float density) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(Design.radius(radiusDp) * density);
        if (stroke != 0) g.setStroke(Math.max(1, Math.round(density * 0.5f)), stroke);
        return g;
    }

    /** 强调色的浅底（14% 透明度），用于选中标签、次级主按钮等。 */
    public static int wash(int color) {
        return (color & 0x00FFFFFF) | 0x26000000;
    }

    public static Drawable make(Context c, int fill, int stroke, float radiusDp, boolean big) {
        Palette p = Palette.of(c);
        float d = c.getResources().getDisplayMetrics().density;
        radiusDp = Design.radius(radiusDp);
        if (fill == p.card) {
            if (p.glass || (Bg.hasCustom(c) && Prefs.cardBlur(c) > 0))
                return new FrostCard(c, radiusDp * d, d, stroke != 0, p.light);
            if (big) return new SolidCard(radiusDp * d, d, fill, stroke, p.light);
        }
        // 毛玻璃模式下，其它颜色的按钮（强调色实心按钮、浅底按钮、透明描边按钮、星标等）
        // 也套上一层玻璃质感：保留原填充色，叠加顶部高光与半透明白描边。
        if (p.glass && !big) {
            return new GlassButton(radiusDp * d, d, fill, stroke, p.light);
        }
        if (p.glass && (fill == p.accent || fill == wash(p.accent)
                || (fill & 0x00FFFFFF) == 0xE3B341 || fill == 0)) {
            return new GlassButton(radiusDp * d, d, fill, stroke, p.light);
        }
        return flat(fill, stroke, radiusDp, d);
    }

    /** 弹窗专用背景：毛玻璃下比普通卡片更厚实，保证文字可读。 */
    public static Drawable popupBg(Context c) {
        Palette p = Palette.of(c);
        float d = c.getResources().getDisplayMetrics().density;
        if (p.glass) return new FrostCard(c, Design.radius(22) * d, d, true, p.light, true, true);
        return make(c, p.card, p.line, 22, true);
    }

    /** 底部 dock 专用玻璃背景：比普通卡片更厚实，避免滚动内容透出导致文字看不清。 */
    public static Drawable dockBg(Context c) {
        Palette p = Palette.of(c);
        float d = c.getResources().getDisplayMetrics().density;
        if (p.glass) return new FrostCard(c, Design.radius(999) * d, d, true, p.light, true);
        return make(c, p.card, p.line, 999, true);
    }

    /** 主容器整屏背景：主页背景只画在宿主上，页面内容保持透明，状态栏不再出现分层。 */
    public static Drawable hostBg(Context c, String pageKey) {
        Drawable custom = Bg.customForKey(c, pageKey);
        if (custom != null) return custom;
        Palette p = Palette.of(c);
        if (p.glass) return new FrostBackdrop(p);
        return new ColorDrawable(p.bg);
    }

    /** 页面背景：所有主题都与亮/暗普通模式一致（毛玻璃只改卡片材质，不改背景）。 */
    public static Drawable bg(Context c) {
        Drawable custom = Bg.custom(c);
        if (custom != null) return custom;
        Palette p = Palette.of(c);
        if (p.glass) return new FrostBackdrop(p);
        return new ColorDrawable(p.bg);
    }

    /** 毛玻璃背景：底色上叠加柔和的强调色/冷色色斑，让半透明玻璃卡片有可透出的层次。 */
    static class FrostBackdrop extends Drawable {
        final Palette p;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        FrostBackdrop(Palette p) { this.p = p; }
        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            int w = b.width(), h = b.height();
            if (w <= 0 || h <= 0) return;
            paint.setShader(null);
            paint.setColor(p.bg);
            c.drawRect(b, paint);
            blob(c, b, b.left + w * 0.16f, b.top + h * 0.10f, w * 0.60f,
                    p.light ? 0x26FFFFFF & 0x00FFFFFF | (p.accent & 0x00FFFFFF) | 0x2A000000
                            : (p.accent & 0x00FFFFFF) | 0x33000000);
            blob(c, b, b.left + w * 0.90f, b.top + h * 0.30f, w * 0.56f,
                    p.light ? 0x1A5B8DEF : 0x261E40AF);
            blob(c, b, b.left + w * 0.30f, b.top + h * 0.86f, w * 0.58f,
                    p.light ? 0x18BF7AF0 : 0x221A7F8E);
        }
        void blob(Canvas c, Rect b, float cx, float cy, float r, int color) {
            int core = color;
            paint.setShader(new RadialGradient(cx, cy, Math.max(1, r),
                    new int[]{core, color & 0x00FFFFFF, 0x00000000},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, paint);
        }
        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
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

    /** 液态玻璃背景：分层渐变 + 流动感色团 + 细网格线，静态绘制保证性能。 */
    static class LiquidBackdrop extends Drawable {
        final Palette p;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        LiquidBackdrop(Palette p) { this.p = p; }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            int w = b.width(), h = b.height();
            if (w <= 0 || h <= 0) return;
            int[] cols = p.light
                    ? new int[]{0xFFDCEBFF, 0xFFF7E3FF, 0xFFE2FBFF}
                    : new int[]{0xFF08111F, 0xFF1A1030, 0xFF0A1F2C};
            paint.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom, cols, null, Shader.TileMode.CLAMP));
            c.drawRect(b, paint);
            blob(c, b, b.left + w * 0.22f, b.top + h * 0.16f, w * 0.55f, p.light ? 0xCC8FD3FF : 0x992F6BFF);
            blob(c, b, b.left + w * 0.84f, b.top + h * 0.38f, w * 0.52f, p.light ? 0xCCFFB3E6 : 0x889B5CF6);
            blob(c, b, b.left + w * 0.36f, b.top + h * 0.82f, w * 0.48f, p.light ? 0xCC9BF2C9 : 0x8822D3EE);
            blob(c, b, b.left + w * 0.92f, b.top + h * 0.9f, w * 0.42f, p.light ? 0xCCFFE3A3 : 0x770EA5E9);
            Paint ln = new Paint(Paint.ANTI_ALIAS_FLAG);
            ln.setStyle(Paint.Style.STROKE);
            ln.setStrokeWidth(Math.max(1f, 1.2f));
            ln.setColor(p.light ? 0x24152A44 : 0x26FFFFFF);
            for (int i = 0; i < 9; i++) {
                float y = b.top + h * (0.08f + i * 0.11f);
                c.drawLine(b.left, y, b.right, y + h * 0.05f, ln);
            }
            for (int i = 0; i < 6; i++) {
                float x = b.left + w * (0.08f + i * 0.17f);
                c.drawLine(x, b.top, x - w * 0.12f, b.bottom, ln);
            }
        }

        void blob(Canvas c, Rect b, float cx, float cy, float r, int color) {
            Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);
            int core = (color & 0x00FFFFFF) | 0xCC000000;
            bp.setShader(new RadialGradient(cx, cy, Math.max(1, r),
                    new int[]{core, color & 0x00FFFFFF, 0x00000000},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, bp);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** 液态玻璃卡片：半透明渐变底 + 顶部反射 + 渐变高光描边（无粗黑边）。 */
    static class LiquidCard extends Drawable {
        final float radius, density;
        final boolean light;
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF();

        LiquidCard(float radius, float density, boolean light) {
            this.radius = radius; this.density = density; this.light = light;
            edge.setStyle(Paint.Style.STROKE);
        }

        @Override
        protected void onBoundsChange(Rect b) {
            super.onBoundsChange(b);
            r.set(b);
            fill.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                    light ? new int[]{0xC4FFFFFF, 0x86FFFFFF} : new int[]{0xAA1B2433, 0x7A141C28},
                    null, Shader.TileMode.CLAMP));
            sheen.setShader(new LinearGradient(b.left, b.top, b.right, b.top + b.height() * 0.55f,
                    light ? 0x77FFFFFF : 0x22FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            edge.setStrokeWidth(Math.max(1.2f * density, 1.2f));
        }

        @Override
        public void draw(Canvas c) {
            if (r.isEmpty()) return;
            c.drawRoundRect(r, radius, radius, fill);
            c.drawRoundRect(r, radius, radius, sheen);
            edge.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                    new int[]{0xE6FFFFFF, 0x33FFFFFF, 0x00FFFFFF, 0x77FFFFFF},
                    new float[]{0f, 0.35f, 0.72f, 1f}, Shader.TileMode.CLAMP));
            float inset = Math.max(1f, density * 0.8f);
            RectF inner = new RectF(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset);
            float rad = Math.max(0f, radius - inset);
            c.drawRoundRect(inner, rad, rad, edge);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** 磨砂卡片：亮色为白色通透渐变，暗色为深色通透渐变；带顶部柔光与细描边。 */
    /** 毛玻璃背景：柔和的分层渐变与预模糊色团，作为半透明卡片透出的底图。 */
    static class FrostBackground extends Drawable {
        final Palette p;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        FrostBackground(Palette p) { this.p = p; }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            int w = b.width(), h = b.height();
            if (w <= 0 || h <= 0) return;
            int[] cols = p.light
                    ? new int[]{0xFFE6F0FF, 0xFFF4EEFF, 0xFFEAF8FF}
                    : new int[]{0xFF0A101C, 0xFF121126, 0xFF0A1A24};
            paint.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom, cols, null, Shader.TileMode.CLAMP));
            c.drawRect(b, paint);
            // 大约 20px 模糊半径对应的柔和径向色团
            soft(c, b, b.left + w * 0.22f, b.top + h * 0.18f, w * 0.62f, p.light ? 0x667FB9FF : 0x662F6BFF);
            soft(c, b, b.left + w * 0.86f, b.top + h * 0.36f, w * 0.58f, p.light ? 0x66FFB4E4 : 0x669B5CF6);
            soft(c, b, b.left + w * 0.34f, b.top + h * 0.84f, w * 0.55f, p.light ? 0x6690EFD0 : 0x6622D3EE);
        }

        void soft(Canvas c, Rect b, float cx, float cy, float r, int color) {
            Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);
            bp.setShader(new RadialGradient(cx, cy, Math.max(1f, r),
                    new int[]{color, (color & 0x00FFFFFF) | 0x22000000, 0x00000000},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, bp);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** 提升颜色饱和度（保持色相、明度），让毛玻璃按钮颜色更鲜明。 */
    static int boostSat(int color, float factor) {
        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(color, hsv);
        hsv[1] = Math.min(1f, hsv[1] * factor);
        hsv[2] = Math.min(1f, hsv[2] * 1.03f);
        int vivid = android.graphics.Color.HSVToColor(hsv);
        return vivid & 0x00FFFFFF;
    }

    /** 毛玻璃按钮：保留按钮原色，叠加顶部高光、柔和投影与半透明白描边。 */
    static class GlassButton extends Drawable {
        final float radius, density;
        final int fillColor, strokeColor;
        final boolean light;
        final RectF r = new RectF();
        final Path clipPath = new Path();
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);

        GlassButton(float radius, float density, int fill, int stroke, boolean light) {
            this.radius = radius; this.density = density;
            this.fillColor = fill; this.strokeColor = stroke; this.light = light;
            edge.setStyle(Paint.Style.STROKE);
        }

        @Override
        protected void onBoundsChange(Rect b) {
            super.onBoundsChange(b);
            r.set(b);
            if (fillColor != 0) {
                // 高饱和按钮色 + 适度半透明：实心强调色约 70%，浅底按钮保持约 15%，更醒目
                int a = (fillColor >>> 24);
                int na = a == 255 ? 0xB3 : Math.max(0x26, a);
                fill.setColor(boostSat(fillColor, 2.0f) | (na << 24));
            }
            sheen.setShader(new LinearGradient(b.left, b.top, b.right, b.top + b.height() * 0.62f,
                    light ? 0x38FFFFFF : 0x22FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            glow.setShader(new RadialGradient(b.left + b.width() * 0.25f, b.top + b.height() * 0.12f,
                    Math.max(1f, b.width() * 0.8f),
                    new int[]{light ? 0x40FFFFFF : 0x26FFFFFF, 0x00000000},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            // 按钮白色描边更细，减少毛玻璃下的亮边存在感
            edge.setStrokeWidth(Math.max(0.5f, density * 0.5f));
            edge.setColor(light ? 0x33202428 : 0x73FFFFFF);
        }

        @Override
        public void draw(Canvas c) {
            if (r.isEmpty()) return;
            clipPath.reset();
            clipPath.addRoundRect(r, radius, radius, Path.Direction.CW);
            c.save();
            c.clipPath(clipPath);
            if (fillColor == 0) {
                fill.setColor(light ? 0x12FFFFFF : 0x0EFFFFFF);
            }
            c.drawRoundRect(r, radius, radius, fill);
            c.drawRoundRect(r, radius, radius, sheen);
            c.drawRoundRect(r, radius, radius, glow);
            c.restore();
            if (strokeColor != 0 || fillColor == 0 || true) {
                float inset = edge.getStrokeWidth() / 2f;
                RectF er = new RectF(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset);
                c.drawRoundRect(er, Math.max(0f, radius - inset), Math.max(0f, radius - inset), edge);
            }
            // 底部内侧轻微阴影
            Paint sh = new Paint(Paint.ANTI_ALIAS_FLAG);
            sh.setShader(new LinearGradient(0, r.bottom - Math.min(r.height() * 0.25f, 6f * density),
                    0, r.bottom, 0x00000000, light ? 0x0F000000 : 0x1F000000, Shader.TileMode.CLAMP));
            c.save();
            c.clipPath(clipPath);
            c.drawRoundRect(r, radius, radius, sh);
            c.restore();
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /**
     * 普通模式卡片：平面底色上增加极轻的顶部提亮、底部内侧阴影和上亮下暗细描边，
     * 让列表卡片有轻微立体感，不改变颜色体系。
     */
    static class SolidCard extends Drawable {
        final float radius, density;
        final int fillColor, strokeColor;
        final boolean light;
        final RectF r = new RectF();
        final Path clipPath = new Path();
        final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint lightP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint darkP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);

        SolidCard(float radius, float density, int fill, int stroke, boolean light) {
            this.radius = radius; this.density = density;
            this.fillColor = fill; this.strokeColor = stroke; this.light = light;
            edge.setStyle(Paint.Style.STROKE);
        }

        @Override
        protected void onBoundsChange(Rect b) {
            super.onBoundsChange(b);
            r.set(b);
            base.setColor(fillColor);
            lightP.setShader(new LinearGradient(b.left, b.top, b.left + b.width() * 0.3f,
                    b.top + b.height() * 0.6f,
                    light ? 0x1EFFFFFF : 0x14FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            darkP.setShader(new LinearGradient(0, b.bottom - Math.min(b.height() * 0.22f, 9f * density),
                    0, b.bottom,
                    0x00000000, light ? 0x00000000 : 0x1C000000, Shader.TileMode.CLAMP));
            edge.setStrokeWidth(Math.max(1f, density * 0.5f));
            edge.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                    light ? new int[]{0xFFE3E8EE, 0xFFD0D7DE, 0xFFC3CBD5}
                            : new int[]{0xFF3D454E, 0xFF30363D, 0xFF242A31},
                    null, Shader.TileMode.CLAMP));
        }

        @Override
        public void draw(Canvas c) {
            if (r.isEmpty()) return;
            c.drawRoundRect(r, radius, radius, base);
            clipPath.reset();
            clipPath.addRoundRect(r, radius, radius, Path.Direction.CW);
            c.save();
            c.clipPath(clipPath);
            c.drawRoundRect(r, radius, radius, lightP);
            c.drawRoundRect(r, radius, radius, darkP);
            c.restore();
            if (strokeColor != 0) {
                float inset = edge.getStrokeWidth() / 2f;
                RectF er = new RectF(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset);
                c.drawRoundRect(er, Math.max(0f, radius - inset), Math.max(0f, radius - inset), edge);
            }
        }

        @Override
        public void getOutline(Outline o) {
            if (!r.isEmpty()) o.setRoundRect((int) r.left, (int) r.top, (int) r.right, (int) r.bottom, radius);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /**
     * 毛玻璃卡片（纯 Framework 下的视觉近似）：
     * 柔和背景采样（自定义背景时仅在卡片范围内模糊）+ 半透明填充 +
     * 1.5dp 半透明白描边 + 圆角继承卡片半径（16~30dp）+ 底部柔和投影。
     */
    static class FrostCard extends Drawable {
        final android.content.Context ctx;
        final float radius, density;
        final boolean stroke, light, strong, popup;
        final RectF r = new RectF();
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint fallbackFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path clipPath = new Path();
        View watched;
        int watchedRelX = Integer.MIN_VALUE, watchedRelY = Integer.MIN_VALUE;

        View findBackdropAncestor(View view) {
            ViewParent p = view.getParent();
            while (p instanceof View) {
                View pv = (View) p;
                if (pv.getBackground() instanceof Bg.PageBg) return pv;
                p = pv.getParent();
            }
            return null;
        }

        /** 滚动/切页时卡片位置变化，必须重新采样背后背景；否则背景会停在首帧。 */
        void watchPosition(final View view) {
            if (watched == view) return;
            watched = view;
            final ViewTreeObserver vto = view.getViewTreeObserver();
            vto.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                public boolean onPreDraw() {
                    if (!view.isAttachedToWindow()) return true;
                    try {
                        View bgView = findBackdropAncestor(view);
                        if (bgView != null) {
                            int[] vl = new int[2], bl = new int[2];
                            view.getLocationInWindow(vl); bgView.getLocationInWindow(bl);
                            int rx = vl[0] - bl[0], ry = vl[1] - bl[1];
                            if (rx != watchedRelX || ry != watchedRelY) {
                                watchedRelX = rx; watchedRelY = ry;
                                view.invalidate();
                            }
                        }
                    } catch (Exception ignore) {}
                    return true;
                }
            });
        }

        FrostCard(android.content.Context c, float radius, float density, boolean stroke, boolean light) {
            this(c, radius, density, stroke, light, false, false);
        }

        FrostCard(android.content.Context c, float radius, float density, boolean stroke, boolean light, boolean strong) {
            this(c, radius, density, stroke, light, strong, false);
        }

        FrostCard(android.content.Context c, float radius, float density, boolean stroke, boolean light,
                  boolean strong, boolean popup) {
            this.ctx = c;
            this.radius = radius;
            this.density = density;
            this.stroke = stroke;
            this.light = light;
            this.strong = strong;
            this.popup = popup;
            edge.setStyle(Paint.Style.STROKE);
        }

        @Override
        protected void onBoundsChange(Rect b) {
            r.set(b);
            if (light) {
                if (popup) {
                    // 弹窗：更少的透明度，接近不透明但仍带一层柔和玻璃质感
                    fill.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                            0xE6FFFFFF, 0xD9FFFFFF, Shader.TileMode.CLAMP));
                    sheen.setShader(new LinearGradient(b.left, b.top, b.right, b.top + b.height() * 0.55f,
                            0x14FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                    edge.setColor(0x99FFFFFF);
                } else if (strong) {
                    // dock：更高的不透明度，保证覆盖滚动内容时文字清楚
                    fill.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                            0xD9FFFFFF, 0xB8FFFFFF, Shader.TileMode.CLAMP));
                    sheen.setShader(new LinearGradient(b.left, b.top, b.right, b.top + b.height() * 0.55f,
                            0x18FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                    edge.setColor(0x8CFFFFFF);
                } else {
                    fill.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                            0x9EFFFFFF, 0xB8FFFFFF, Shader.TileMode.CLAMP));
                    sheen.setShader(new LinearGradient(b.left, b.top, b.right, b.top + b.height() * 0.55f,
                            0x12FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                    edge.setColor(0x66FFFFFF);
                }
            } else {
                if (popup) {
                    fill.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                            0xD91B212B, 0xC0151A22, Shader.TileMode.CLAMP));
                    sheen.setShader(new LinearGradient(b.left, b.top, b.right, b.top + b.height() * 0.55f,
                            0x14FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                    edge.setColor(0x80FFFFFF);
                } else if (strong) {
                    fill.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                            0xAD1B212B, 0x99151A22, Shader.TileMode.CLAMP));
                    sheen.setShader(new LinearGradient(b.left, b.top, b.right, b.top + b.height() * 0.55f,
                            0x12FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                    edge.setColor(0x66FFFFFF);
                } else {
                    fill.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                            0x73141A22, 0x99141A22, Shader.TileMode.CLAMP));
                    sheen.setShader(new LinearGradient(b.left, b.top, b.right, b.top + b.height() * 0.55f,
                            0x0AFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                    edge.setColor(0x3DFFFFFF);
                }
            }
            fallbackFill.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                    light ? new int[]{0xE6FFFFFF, 0xD9FFFFFF}
                            : new int[]{0xE61B212B, 0xD9151A22},
                    null, Shader.TileMode.CLAMP));
            int ca = ctx == null ? 255 : 255 * (100 - Prefs.cardTransparency(ctx)) / 100;
            fill.setAlpha(ca);
            fallbackFill.setAlpha(ca);
            // 顶部左上方柔光，制造上亮下暗的立体层次
            glow.setShader(new RadialGradient(b.left + b.width() * 0.22f, b.top + b.height() * 0.12f,
                    Math.max(1f, b.width() * 0.75f),
                    new int[]{light ? 0x14FFFFFF : 0x0FFFFFFF, 0x00000000},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            if (popup) {
                edge.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                        light ? new int[]{0x33202328, 0x241F2328, 0x141F2328}
                                : new int[]{0x80FFFFFF, 0x50FFFFFF, 0x28FFFFFF},
                        null, Shader.TileMode.CLAMP));
            } else if (strong) {
                edge.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                        light ? new int[]{0x2E202428, 0x1F202428, 0x12202428}
                                : new int[]{0x66FFFFFF, 0x34FFFFFF, 0x18FFFFFF},
                        null, Shader.TileMode.CLAMP));
            } else {
                edge.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                        light ? new int[]{0x33202428, 0x221F2328, 0x131F2328}
                                : new int[]{0x73FFFFFF, 0x4DFFFFFF, 0x26FFFFFF},
                        null, Shader.TileMode.CLAMP));
            }
            edge.setStrokeWidth(Math.max(1f, density * 0.8f)); // 更细的白边（约 0.8dp）
        }

        boolean drawBackdrop(Canvas c) {
            if (ctx == null) return false;
            android.graphics.drawable.Drawable.Callback cb = getCallback();
            if (!(cb instanceof View)) return false;
            View view = (View) cb;
            watchPosition(view);
            View bgView = findBackdropAncestor(view);
            if (bgView == null) return false;
            String key = Bg.keyFor(ctx);
            String uri = Prefs.bgUri(ctx, key);
            if (uri == null || uri.isEmpty()) return false;
            Bitmap bmp = Bg.load(ctx, uri, Prefs.cardBlur(ctx));
            if (bmp == null || bmp.isRecycled()) return false;
            int[] vl = new int[2], bl = new int[2];
            view.getLocationInWindow(vl); bgView.getLocationInWindow(bl);
            float relX = vl[0] - bl[0], relY = vl[1] - bl[1];
            float bw = bgView.getWidth(), bh = bgView.getHeight();
            if (bw <= 0 || bh <= 0) return false;
            float scale = Math.max(bw / bmp.getWidth(), bh / bmp.getHeight());
            float dw = bmp.getWidth() * scale, dh = bmp.getHeight() * scale;
            float left = (bw - dw) / 2f, top = (bh - dh) / 2f;
            Bg.PageBg pageBg = (Bg.PageBg) bgView.getBackground();
            Paint baseP = new Paint(); baseP.setColor(pageBg.baseColor);
            Paint imgP = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            imgP.setAlpha(255 * (100 - pageBg.transparency) / 100);
            clipPath.reset(); clipPath.addRoundRect(r, radius, radius, Path.Direction.CW);
            c.save();
            c.clipPath(clipPath);
            c.drawRect(r, baseP);
            c.translate(-relX, -relY);
            c.drawBitmap(bmp, null, new RectF(left, top, left + dw, top + dh), imgP);
            c.restore();
            return true;
        }

        @Override
        public void draw(Canvas c) {
            if (r.isEmpty()) return;
            boolean backdrop = drawBackdrop(c);
            boolean custom = false;
            if (ctx != null) {
                String bk = Bg.keyFor(ctx);
                custom = !bk.isEmpty() && !Prefs.bgUri(ctx, bk).isEmpty();
            }
            Paint body = (custom && !backdrop) ? fallbackFill : fill;
            c.drawRoundRect(r, radius, radius, body);
            c.drawRoundRect(r, radius, radius, sheen);
            // 柔和投影与顶部柔光严格裁切到圆角内，避免亮色模式下方露直角
            clipPath.reset();
            clipPath.addRoundRect(r, radius, radius, Path.Direction.CW);
            c.save();
            c.clipPath(clipPath);
            c.drawRoundRect(r, radius, radius, glow);
            if (!light) {
                float shH = Math.min(r.height() * 0.20f, 9f * density);
                shadow.setShader(new LinearGradient(0, r.bottom - shH, 0, r.bottom,
                        0x00000000, 0x10000000, Shader.TileMode.CLAMP));
                c.drawRect(r.left, r.bottom - shH, r.right, r.bottom, shadow);
            }
            c.restore();
            if (stroke) {
                float inset = edge.getStrokeWidth() / 2f;
                RectF er = new RectF(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset);
                c.drawRoundRect(er, Math.max(0f, radius - inset), Math.max(0f, radius - inset), edge);
            }
        }

        @Override
        public void getOutline(Outline outline) {
            if (!r.isEmpty()) outline.setRoundRect((int) r.left, (int) r.top,
                    (int) r.right, (int) r.bottom, radius);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }
}
