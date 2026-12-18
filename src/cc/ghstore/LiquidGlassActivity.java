package cc.ghstore;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 液态玻璃效果：通透背景、边缘折射、动态高光、按压反馈与两个液滴的融合。 */
public class LiquidGlassActivity extends Activity {

    Palette p;
    boolean light;
    int TXT;
    float phase = 0f;
    Backdrop backdrop;
    LiquidGlassView glass;
    LiquidBlobView blobs;
    ValueAnimator anim;

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = Palette.of(this);
        light = p.light;
        TXT = light ? 0xFF112033 : 0xFFF0F6FC;

        FrameLayout root = new FrameLayout(this);
        backdrop = new Backdrop(this, light);
        root.addView(backdrop, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // 顶栏
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(12), dp(4), dp(12), dp(4));
        TextView back = new TextView(this);
        back.setText("‹");
        back.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        back.setTextColor(TXT);
        back.setPadding(dp(6), 0, dp(8), dp(2));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        top.addView(back);
        TextView title = new TextView(this);
        title.setText("液态玻璃");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(TXT);
        top.addView(title);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(50));
        tlp.gravity = Gravity.TOP;
        root.addView(top, tlp);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(22), 0, dp(22), 0);

        glass = new LiquidGlassView(this, backdrop, light);
        glass.setTitle("通透 · 折射 · 光影");
        glass.setSubtitle("拖动卡片：跟手倾斜、松手弹性回弹");
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(200));
        glp.bottomMargin = dp(16);
        content.addView(glass, glp);

        TextView cap = new TextView(this);
        cap.setText("拖动下方两个玻璃液滴靠近或分开，边缘会像液滴一样拉伸融合，再平滑恢复");
        cap.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        cap.setTextColor(light ? 0xAA112033 : 0xAAFFFFFF);
        cap.setGravity(Gravity.CENTER);
        cap.setPadding(dp(8), 0, dp(8), dp(8));
        content.addView(cap);

        blobs = new LiquidBlobView(this, backdrop, light);
        content.addView(blobs, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(190)));

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        clp.gravity = Gravity.CENTER;
        clp.topMargin = dp(30);
        root.addView(content, clp);

        setContentView(root);
        Bars.full(this, root);
        Bars.applyIconFlags(this);

        // 动态光源：高光随“光源”缓慢移动
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(5200);
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.setRepeatMode(ValueAnimator.REVERSE);
        anim.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator va) {
                phase = (Float) va.getAnimatedValue();
                backdrop.setPhase(phase);
                glass.setLight(phase);
                blobs.setLight(phase);
            }
        });
        anim.start();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (anim != null) anim.cancel();
    }

    // ============================================================ 分层动态背景
    static class Backdrop extends View {
        final boolean light;
        float phase;
        Bitmap frame;
        final float scale = 0.5f;
        final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);

        Backdrop(Context c, boolean light) {
            super(c);
            this.light = light;
        }

        void setPhase(float ph) {
            phase = ph;
            invalidate();
        }

        Bitmap frame() {
            return frame;
        }

        float scale() {
            return scale;
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            frame = null;
        }

        void render() {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            int bw = Math.max(1, (int) (w * scale)), bh = Math.max(1, (int) (h * scale));
            if (frame == null || frame.getWidth() != bw || frame.getHeight() != bh) {
                frame = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            }
            Canvas c = new Canvas(frame);
            Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
            int[] cols = light
                    ? new int[]{0xFFDCEBFF, 0xFFF7E3FF, 0xFFE2FBFF}
                    : new int[]{0xFF08111F, 0xFF1A1030, 0xFF0A1F2C};
            pt.setShader(new LinearGradient(0, 0, bw, bh, cols, null, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, bw, bh, pt);

            // 流动的彩色光团
            float s = (float) Math.sin(phase * Math.PI * 2f);
            float c2 = (float) Math.cos(phase * Math.PI * 2f);
            blob(c, bw * (0.22f + 0.08f * s), bh * 0.20f, bw * 0.55f,
                    light ? 0xCC8FD3FF : 0xCC2F6BFF);
            blob(c, bw * (0.82f - 0.07f * c2), bh * 0.42f, bw * 0.52f,
                    light ? 0xCCFFB3E6 : 0xCC9B5CF6);
            blob(c, bw * (0.38f + 0.06f * c2), bh * 0.80f, bw * 0.48f,
                    light ? 0xCC9BF2C9 : 0xCC22D3EE);
            blob(c, bw * (0.90f + 0.04f * s), bh * 0.86f, bw * 0.42f,
                    light ? 0xCCFFE3A3 : 0xCC0EA5E9);

            // 细线条网格 + 斜线：通过玻璃时会被边缘折射弯曲
            Paint ln = new Paint(Paint.ANTI_ALIAS_FLAG);
            ln.setStyle(Paint.Style.STROKE);
            ln.setStrokeWidth(Math.max(1f, 1.2f));
            ln.setColor(light ? 0x40152A44 : 0x40FFFFFF);
            for (int i = 0; i < 9; i++) {
                float y = bh * (0.08f + i * 0.11f) + (float) Math.sin(phase * 6.28f + i) * bh * 0.018f;
                c.drawLine(0, y, bw, y + bh * 0.05f, ln);
            }
            for (int i = 0; i < 6; i++) {
                float x = bw * (0.08f + i * 0.17f);
                c.drawLine(x, 0, x - bw * 0.12f, bh, ln);
            }
            Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
            dot.setColor(light ? 0x551A3A5C : 0x55FFFFFF);
            for (int i = 0; i < 16; i++) {
                float x = bw * (((i * 37) % 100) / 100f);
                float y = bh * (((i * 53 + 17) % 100) / 100f);
                c.drawCircle(x, y, Math.max(1.5f, bw * 0.004f), dot);
            }
        }

        void blob(Canvas c, float cx, float cy, float r, int color) {
            Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);
            int core = (color & 0x00FFFFFF) | 0xCC000000;
            int edge = color & 0x00FFFFFF;
            bp.setShader(new RadialGradient(cx, cy, Math.max(1, r),
                    new int[]{core, edge, 0x00000000}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, bp);
        }

        @Override
        protected void onDraw(Canvas c) {
            render();
            if (frame != null) {
                c.drawBitmap(frame, null, new RectF(0, 0, getWidth(), getHeight()), bmpPaint);
            }
        }
    }

    // ============================================================ 玻璃卡片
    static class LiquidGlassView extends View {
        final Backdrop backdrop;
        final boolean light;
        final float density, radius;
        float lightPhase = 0f;
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint sharp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        final Paint blurPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path clipPath = new Path();
        final RectF rr = new RectF();
        final Rect src = new Rect();
        final RectF dst = new RectF();
        String title = "液态玻璃";
        String sub = "";
        float downX, downY;
        boolean dragging;

        LiquidGlassView(Context c, Backdrop backdrop, boolean light) {
            super(c);
            this.backdrop = backdrop;
            this.light = light;
            density = c.getResources().getDisplayMetrics().density;
            radius = 26f * density;
            setElevation(7f * density);
            setOutlineProvider(new ViewOutlineProvider() {
                public void getOutline(View v, Outline o) {
                    o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
                }
            });
            // 说明：Android Framework 的 Paint 不支持直接给画布加 RenderEffect 模糊，
            // 这里用半透明染层 + 降采样位图模拟“磨砂通透”，折射条带单独清晰绘制。
            sharp.setAlpha(235);
        }

        void setTitle(String t) { title = t; invalidate(); }
        void setSubtitle(String s) { sub = s; invalidate(); }
        void setLight(float ph) { lightPhase = ph; invalidate(); }

        float d(float v) { return v * density; }

        void glassBackdrop(Canvas c) {
            Bitmap bm = backdrop.frame();
            if (bm == null) return;
            float sc = backdrop.scale();
            int[] loc = new int[2], bloc = new int[2];
            getLocationInWindow(loc);
            backdrop.getLocationInWindow(bloc);
            float bx = (loc[0] - bloc[0]) * sc;
            float by = (loc[1] - bloc[1]) * sc;
            float bw = getWidth() * sc, bh = getHeight() * sc;
            // 1) 模糊的底
            src.set((int) bx, (int) by, (int) (bx + bw), (int) (by + bh));
            dst.set(0, 0, getWidth(), getHeight());
            c.drawBitmap(bm, src, dst, blurPaint);
            // 2) 边缘折射：把靠近边缘的背景像素按弧线偏移后分条绘制
            float edge = Math.min(d(26), getHeight() * 0.30f);
            float step = Math.max(2f, d(2));
            float maxOff = d(11);
            for (float x = 0; x < edge; x += step) {
                float t = x / edge;
                float off = (1 - t) * (1 - t) * maxOff;
                int sl = (int) Math.max(0, bx + (x - off) * sc);
                int sr = (int) Math.min(bm.getWidth(), bx + (x + step - off) * sc);
                if (sr - sl >= 1) {
                    src.set(sl, (int) Math.max(0, by), sr, (int) Math.min(bm.getHeight(), by + bh));
                    dst.set(x, 0, x + step, getHeight());
                    c.drawBitmap(bm, src, dst, sharp);
                }
                float xr = getWidth() - x - step;
                float off2 = off;
                int sl2 = (int) Math.max(0, bx + (xr + off2) * sc);
                int sr2 = (int) Math.min(bm.getWidth(), bx + (xr + step + off2) * sc);
                if (sr2 - sl2 >= 1) {
                    src.set(sl2, (int) Math.max(0, by), sr2, (int) Math.min(bm.getHeight(), by + bh));
                    dst.set(xr, 0, xr + step, getHeight());
                    c.drawBitmap(bm, src, dst, sharp);
                }
            }
            // 上下边缘轻度折射
            for (float y = 0; y < edge * 0.7f; y += step) {
                float t = y / (edge * 0.7f);
                float off = (1 - t) * (1 - t) * d(7);
                int st = (int) Math.max(0, by + (y - off) * sc);
                int sb = (int) Math.min(bm.getHeight(), by + (y + step - off) * sc);
                if (sb - st >= 1) {
                    src.set((int) Math.max(0, bx), st, (int) Math.min(bm.getWidth(), bx + bw), sb);
                    dst.set(0, y, getWidth(), y + step);
                    c.drawBitmap(bm, src, dst, sharp);
                }
            }
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            rr.set(0, 0, w, h);
            clipPath.reset();
            clipPath.addRoundRect(rr, radius, radius, Path.Direction.CW);
            c.save();
            c.clipPath(clipPath);
            glassBackdrop(c);
            // 半透明染色，降低亮度并保证文字清晰
            fill.setColor(light ? 0x52FFFFFF : 0x55202B3D);
            c.drawRoundRect(rr, radius, radius, fill);
            // 高光随光源移动：斜向渐变描边
            float lx = w * (0.2f + 0.6f * lightPhase);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(Math.max(1.5f, d(1.4f)));
            stroke.setShader(new LinearGradient(lx - w * 0.35f, -h * 0.1f, lx + w * 0.45f, h,
                    new int[]{0xE6FFFFFF, 0x33FFFFFF, 0x00FFFFFF, 0x66FFFFFF},
                    new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP));
            RectF edgeRect = new RectF(d(1), d(1), w - d(1), h - d(1));
            c.drawRoundRect(edgeRect, radius, radius, stroke);
            // 内侧顶部反射
            stroke.setStrokeWidth(Math.max(1f, d(1)));
            stroke.setShader(new LinearGradient(0, 0, w * 0.8f, h * 0.35f,
                    new int[]{0x88FFFFFF, 0x11FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
            RectF inner = new RectF(d(3), d(3), w - d(3), h - d(3));
            c.drawRoundRect(inner, radius - d(2), radius - d(2), stroke);
            c.restore();

            // 内部文字清晰绘制在最上层
            textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            textPaint.setTextSize(21 * density);
            textPaint.setColor(light ? 0xFF10243A : 0xFFFFFFFF);
            c.drawText(title, d(22), d(54), textPaint);
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(12.5f * density);
            textPaint.setColor(light ? 0xCC173352 : 0xCCEAF4FF);
            c.drawText(sub, d(22), d(78), textPaint);
            // 小图标：圆环箭头
            Paint ip = new Paint(Paint.ANTI_ALIAS_FLAG);
            ip.setStyle(Paint.Style.STROKE);
            ip.setStrokeWidth(d(2));
            ip.setColor(light ? 0xCC173352 : 0xCCFFFFFF);
            float ix = w - d(42), iy = d(48), ir = d(12);
            c.drawCircle(ix, iy, ir, ip);
            c.drawLine(ix, iy - ir * 0.55f, ix, iy + ir * 0.25f, ip);
            c.drawLine(ix - ir * 0.38f, iy - ir * 0.05f, ix, iy + ir * 0.32f, ip);
            c.drawLine(ix + ir * 0.38f, iy - ir * 0.05f, ix, iy + ir * 0.32f, ip);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragging = true;
                    downX = e.getRawX(); downY = e.getRawY();
                    animate().cancel();
                    animate().scaleX(0.97f).scaleY(0.97f).setDuration(110).start();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!dragging) return true;
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    float w = Math.max(1, getWidth());
                    float stretch = Math.min(0.055f, Math.abs(dx) / w * 0.22f);
                    setTranslationX(dx * 0.55f);
                    setTranslationY(dy * 0.55f);
                    setScaleX(0.97f + stretch);
                    setScaleY(0.97f - stretch * 0.5f);
                    setRotation(dx / w * 4.5f);
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    animate().translationX(0).translationY(0).rotation(0)
                            .scaleX(1f).scaleY(1f).setDuration(440)
                            .setInterpolator(new OvershootInterpolator(1.5f)).start();
                    return true;
            }
            return super.onTouchEvent(e);
        }
    }

    // ============================================================ 液滴融合
    static class LiquidBlobView extends View {
        final Backdrop backdrop;
        final boolean light;
        final float density, radius;
        float lightPhase;
        float x1, y1, x2, y2;
        int drag = -1;
        float offX, offY;
        float pressScale1 = 1f, pressScale2 = 1f;
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint high = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint sharp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        final Paint blurPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path = new Path();
        final Path bridge = new Path();
        final RectF bounds = new RectF();
        final Rect src = new Rect();
        final RectF dst = new RectF();

        LiquidBlobView(Context c, Backdrop backdrop, boolean light) {
            super(c);
            this.backdrop = backdrop;
            this.light = light;
            density = c.getResources().getDisplayMetrics().density;
            radius = 37f * density;
            // 说明：Android Framework 的 Paint 不支持直接给画布加 RenderEffect 模糊，
            // 这里用半透明染层 + 降采样位图模拟“磨砂通透”，折射条带单独清晰绘制。
            sharp.setAlpha(238);
        }

        void setLight(float ph) { lightPhase = ph; invalidate(); }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            if (x1 == 0 && w > 0) {
                x1 = w * 0.30f; y1 = h * 0.52f;
                x2 = w * 0.70f; y2 = h * 0.52f;
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    float ex = e.getX(), ey = e.getY();
                    float d1 = (float) Math.hypot(ex - x1, ey - y1);
                    float d2 = (float) Math.hypot(ex - x2, ey - y2);
                    if (d1 <= radius * 1.25f && d1 <= d2) {
                        drag = 0; offX = x1 - ex; offY = y1 - ey; pressScale1 = 0.92f;
                        invalidate();
                        return true;
                    } else if (d2 <= radius * 1.25f) {
                        drag = 1; offX = x2 - ex; offY = y2 - ey; pressScale2 = 0.92f;
                        invalidate();
                        return true;
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (drag >= 0) {
                        float nx = e.getX() + offX, ny = e.getY() + offY;
                        float pad = radius * 0.9f;
                        nx = Math.max(pad, Math.min(getWidth() - pad, nx));
                        ny = Math.max(pad, Math.min(getHeight() - pad, ny));
                        if (drag == 0) { x1 = nx; y1 = ny; } else { x2 = nx; y2 = ny; }
                        invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (drag == 0) pressScale1 = 1f; else if (drag == 1) pressScale2 = 1f;
                    drag = -1;
                    invalidate();
                    return true;
            }
            return true;
        }

        void glassIntoPath(Canvas c) {
            Bitmap bm = backdrop.frame();
            if (bm == null) return;
            float sc = backdrop.scale();
            int[] loc = new int[2], bloc = new int[2];
            getLocationInWindow(loc);
            backdrop.getLocationInWindow(bloc);
            float bx = (loc[0] - bloc[0]) * sc, by = (loc[1] - bloc[1]) * sc;
            src.set((int) Math.max(0, bx), (int) Math.max(0, by),
                    (int) Math.min(bm.getWidth(), bx + getWidth() * sc),
                    (int) Math.min(bm.getHeight(), by + getHeight() * sc));
            dst.set(0, 0, getWidth(), getHeight());
            c.drawBitmap(bm, src, dst, blurPaint);
            fill.setColor(light ? 0x4FFFFFFF : 0x55223044);
            c.drawPath(path, fill);
        }

        @Override
        protected void onDraw(Canvas c) {
            if (x1 == 0 && getWidth() > 0) onSizeChanged(getWidth(), getHeight(), 0, 0);
            float r1 = radius * pressScale1, r2 = radius * pressScale2;
            path.reset();
            path.addCircle(x1, y1, r1, Path.Direction.CW);
            path.addCircle(x2, y2, r2, Path.Direction.CW);
            float dx = x2 - x1, dy = y2 - y1;
            float dist = (float) Math.hypot(dx, dy);
            float gap = dist - (r1 + r2);
            float fuse = 42f * density;
            if (dist > 1f && gap < fuse) {
                float f = Math.max(0f, Math.min(1f, 1f - gap / fuse));
                float half = radius * 0.78f * f + 2f * density;
                float ux = dx / dist, uy = dy / dist;
                float px = -uy, py = ux;
                float mx = (x1 + x2) / 2f, my = (y1 + y2) / 2f;
                bridge.reset();
                bridge.moveTo(x1 + px * half, y1 + py * half);
                bridge.quadTo(mx + px * half * 0.55f, my + py * half * 0.55f,
                        x2 + px * half, y2 + py * half);
                bridge.lineTo(x2 - px * half, y2 - py * half);
                bridge.quadTo(mx - px * half * 0.55f, my - py * half * 0.55f,
                        x1 - px * half, y1 - py * half);
                bridge.close();
                path.op(bridge, Path.Op.UNION);
            }
            c.save();
            c.clipPath(path);
            glassIntoPath(c);
            // 边缘高光
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(Math.max(1.5f, 1.4f * density));
            float lx = getWidth() * (0.2f + 0.6f * lightPhase);
            stroke.setShader(new LinearGradient(lx - radius * 2, 0, lx + radius * 2, getHeight(),
                    new int[]{0xEEFFFFFF, 0x22FFFFFF, 0x00FFFFFF, 0x77FFFFFF},
                    new float[]{0f, 0.4f, 0.75f, 1f}, Shader.TileMode.CLAMP));
            c.drawPath(path, stroke);
            c.restore();
            // 高光点
            high.setStyle(Paint.Style.FILL);
            high.setShader(new RadialGradient(x1 - r1 * 0.35f, y1 - r1 * 0.35f, r1 * 0.7f,
                    new int[]{0xAAFFFFFF, 0x22FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
            c.save();
            c.clipPath(path);
            c.drawCircle(x1 - r1 * 0.25f, y1 - r1 * 0.28f, r1 * 0.8f, high);
            c.restore();
            // 中心文字
            textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            textPaint.setTextSize(15 * density);
            textPaint.setColor(light ? 0xFF0F2438 : 0xFFFFFFFF);
            textPaint.setTextAlign(Paint.Align.CENTER);
            c.drawText("A", x1, y1 + 5 * density, textPaint);
            c.drawText("B", x2, y2 + 5 * density, textPaint);
        }
    }
}
