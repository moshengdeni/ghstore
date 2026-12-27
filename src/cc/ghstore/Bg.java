package cc.ghstore;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.util.LruCache;

/** 按页面的自定义背景：主页/详情页两类，图片居中裁剪 + 透明度。 */
public final class Bg {
    private Bg() {}

    public static final String[] PAGE_KEYS = {"home", "detail"};
    public static final String[] PAGE_LABELS = {"主页", "详情页"};

    private static final LruCache<String, Bitmap> CACHE =
            new LruCache<String, Bitmap>(24 * 1024 * 1024) {
                protected int sizeOf(String key, Bitmap value) {
                    return value == null ? 0 : value.getByteCount();
                }
            };

    public static String keyFor(Context c) {
        if (c == null) return "";
        String n = c.getClass().getSimpleName();
        if ("DockHostActivity".equals(n)) return ""; // 宿主只做默认底色，页面自己画背景
        if ("DetailActivity".equals(n) || "RootModuleDetailActivity".equals(n)) return "detail";
        if ("Application".equals(n)) return "";
        return "home";
    }

    public static boolean hasCustom(Context c) {
        String key = keyFor(c);
        return !key.isEmpty() && !Prefs.bgUri(c, key).isEmpty();
    }

    public static String sig(Context c) {
        return Prefs.bgSig(c);
    }

    public static void invalidate() {
        CACHE.evictAll();
    }

    /** 当前 Activity 的页面背景；未设置时返回 null，由 Glass 回退到默认主题背景。 */
    public static Drawable custom(Context c) {
        return customForKey(c, keyFor(c));
    }

    /** 按显式页面键取背景；宿主容器用它绘制整屏主页背景，避免状态栏和页面分成两层。 */
    public static Drawable customForKey(Context c, String key) {
        if (c == null || key == null || key.isEmpty()) return null;
        String uri = Prefs.bgUri(c, key);
        if (uri == null || uri.isEmpty()) return null;
        Palette p = Palette.of(c);
        Bitmap bmp = load(c, uri);
        if (bmp == null) return null;
        return new PageBg(bmp, Prefs.bgTransparency(c, key), p.bg);
    }

    static Bitmap load(Context c, String uriText) { return load(c, uriText, 0); }

    static Bitmap load(Context c, String uriText, boolean blur) {
        return load(c, uriText, blur ? 18 : 0);
    }

    static Bitmap load(Context c, String uriText, int blurRadius) {
        String cacheKey = blurRadius > 0 ? (uriText + "#blur" + blurRadius) : uriText;
        Bitmap hit = CACHE.get(cacheKey);
        if (hit != null && !hit.isRecycled()) return hit;
        try {
            Uri uri = Uri.parse(uriText);
            int tw = c.getResources().getDisplayMetrics().widthPixels;
            int th = c.getResources().getDisplayMetrics().heightPixels;
            if (tw <= 0) tw = 1080;
            if (th <= 0) th = 1920;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            java.io.InputStream in = c.getContentResolver().openInputStream(uri);
            if (in == null) return null;
            BitmapFactory.decodeStream(in, null, bounds);
            in.close();
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            while (bounds.outWidth / sample > tw || bounds.outHeight / sample > th) sample *= 2;
            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inSampleSize = sample;
            in = c.getContentResolver().openInputStream(uri);
            if (in == null) return null;
            Bitmap bmp = BitmapFactory.decodeStream(in, null, opt);
            in.close();
            if (bmp == null) return null;
            if (blurRadius > 0) bmp = blur(c, bmp, blurRadius);
            CACHE.put(cacheKey, bmp);
            return bmp;
        } catch (Exception ignore) {
            return null;
        }
    }

    /** 仅用于玻璃卡片内部的背景采样；页面背景仍保持清晰。 */
    static Bitmap blur(Context c, Bitmap src) {
        return blur(c, src, 18);
    }

    static Bitmap blur(Context c, Bitmap src, int radius) {
        if (src == null) return src;
        try {
            android.renderscript.RenderScript rs = android.renderscript.RenderScript.create(c);
            android.renderscript.Allocation in = android.renderscript.Allocation.createFromBitmap(rs, src);
            android.renderscript.Allocation outA = android.renderscript.Allocation.createTyped(rs, in.getType());
            android.renderscript.ScriptIntrinsicBlur script = android.renderscript.ScriptIntrinsicBlur.create(
                    rs, android.renderscript.Element.U8_4(rs));
            script.setRadius(Math.min(25f, Math.max(0f, radius)));
            script.setInput(in);
            script.forEach(outA);
            outA.copyTo(src);
            rs.destroy();
            return src;
        } catch (Throwable ignore) {
            try {
                int w = src.getWidth(), h = src.getHeight();
                int sw = Math.max(1, w / 8), sh = Math.max(1, h / 8);
                Bitmap small = Bitmap.createScaledBitmap(src, sw, sh, true);
                Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                Canvas cv = new Canvas(out);
                Paint pp = new Paint(Paint.FILTER_BITMAP_FLAG);
                cv.drawBitmap(small, null, new RectF(0, 0, w, h), pp);
                if (small != src) small.recycle();
                return out;
            } catch (Throwable e) { return null; }
        }
    }

    static class PageBg extends Drawable {
        final Bitmap bitmap;
        final int transparency;
        final int baseColor;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        final Paint base = new Paint();
        final Matrix matrix = new Matrix();
        final RectF dst = new RectF();

        PageBg(Bitmap b, int transparency, int baseColor) {
            bitmap = b;
            this.transparency = Math.max(0, Math.min(100, transparency));
            this.baseColor = baseColor;
            base.setColor(baseColor);
            paint.setAlpha(255 * (100 - this.transparency) / 100);
        }

        @Override public void draw(Canvas canvas) {
            if (bitmap == null || bitmap.isRecycled()) return;
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            float scale = Math.max((float) b.width() / bitmap.getWidth(),
                    (float) b.height() / bitmap.getHeight());
            float w = bitmap.getWidth() * scale;
            float h = bitmap.getHeight() * scale;
            float left = b.left + (b.width() - w) / 2f;
            float top = b.top + (b.height() - h) / 2f;
            dst.set(left, top, left + w, top + h);
            canvas.drawRect(b, base);
            paint.setDither(true);
            canvas.drawBitmap(bitmap, null, dst, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter colorFilter) { paint.setColorFilter(colorFilter); invalidateSelf(); }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }
}
