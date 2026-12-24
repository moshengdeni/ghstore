package cc.ghstore;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 极简远程图片加载：内存缓存 + 后台下载 + 按目标尺寸采样。 */
public class ImageLoader {
    static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override
        protected int sizeOf(String k, Bitmap b) {
            return b.getByteCount();
        }
    };
    // 图标并发下载：首页/搜索页一屏会同时出现多个小图标
    static final ExecutorService ICON_POOL = Executors.newFixedThreadPool(10);
    static final ExecutorService IMAGE_POOL = Executors.newFixedThreadPool(6);
    static final ExecutorService RACE_POOL = Executors.newCachedThreadPool();
    static final Handler UI = new Handler(Looper.getMainLooper());

    public static void load(final ImageView iv, final String url, final int reqW, final int reqH) {
        load(iv, url, reqW, reqH, null);
    }

    public static void load(final ImageView iv, final String url, final int reqW, final int reqH,
                            final Runnable onDone) {
        if (iv == null || url == null || url.isEmpty()) {
            if (onDone != null) onDone.run();
            return;
        }
        iv.setTag(url);
        Bitmap cached = CACHE.get(url);
        if (cached != null) {
            iv.setImageBitmap(cached);
            if (onDone != null) onDone.run();
            return;
        }
        (reqW > 0 && reqW <= 160 ? ICON_POOL : IMAGE_POOL).execute(new Runnable() {
            public void run() {
                final Bitmap bm = fetchCached(iv.getContext(), url, reqW, reqH);
                if (bm != null) CACHE.put(url, bm);
                UI.post(new Runnable() {
                    public void run() {
                        if (bm != null && url.equals(iv.getTag())) iv.setImageBitmap(bm);
                        if (onDone != null) onDone.run();
                    }
                });
            }
        });
    }

    static String cacheName(String url, int reqW, int reqH) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] d = md.digest(url.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b & 0xff));
            return sb.toString() + "_" + reqW + "x" + reqH + ".img";
        } catch (Exception e) {
            return Integer.toHexString(url.hashCode()) + "_" + reqW + "x" + reqH + ".img";
        }
    }

    static Bitmap fetchCached(android.content.Context ctx, String url, int reqW, int reqH) {
        File dir = new File(ctx.getCacheDir(), "imgcache");
        File f = new File(dir, cacheName(url, reqW, reqH));
        try {
            if (f.exists() && f.length() > 0) {
                Bitmap bm = BitmapFactory.decodeFile(f.getAbsolutePath());
                if (bm != null) return bm;
            }
        } catch (Exception ignore) {
        }
        Bitmap bm = fetch(url, reqW, reqH);
        if (bm != null) {
            try {
                if (!dir.exists()) dir.mkdirs();
                FileOutputStream out = new FileOutputStream(f);
                bm.compress(Bitmap.CompressFormat.PNG, 90, out);
                out.close();
            } catch (Exception ignore) {
            }
        }
        return bm;
    }

    public static Bitmap fetch(String url, int reqW, int reqH) {
        if (url == null || url.isEmpty()) return null;
        java.util.List<String> all = candidates(url);
        if (all.isEmpty()) return null;
        final java.util.List<String> cands = all.size() > 2 ? all.subList(0, 2) : all;
        if (cands.size() == 1) return fetchOne(cands.get(0), reqW, reqH);
        // 多个 CDN/镜像同时请求，谁先成功用谁，避免顺序等待
        java.util.concurrent.ExecutorCompletionService<Bitmap> ecs =
                new java.util.concurrent.ExecutorCompletionService<Bitmap>(RACE_POOL);
        for (final String u : cands) {
            ecs.submit(new java.util.concurrent.Callable<Bitmap>() {
                public Bitmap call() { return fetchOne(u, reqW, reqH); }
            });
        }
        long end = System.currentTimeMillis() + 9000;
        for (int i = 0; i < cands.size(); i++) {
            long remain = end - System.currentTimeMillis();
            if (remain <= 0) return null;
            try {
                java.util.concurrent.Future<Bitmap> f = ecs.poll(remain,
                        java.util.concurrent.TimeUnit.MILLISECONDS);
                if (f == null) return null;
                Bitmap bm = f.get();
                if (bm != null) return bm;
            } catch (Exception ignore) {
            }
        }
        return null;
    }

    /** GitHub 图片直连经常超时，按 jsDelivr → 镜像 → 直连 的顺序尝试。 */
    static java.util.List<String> candidates(String url) {
        java.util.List<String> out = new java.util.ArrayList<String>();
        try {
            String u = url;
            if (u.startsWith("https://raw.githubusercontent.com/")) {
                // 仓库图片：jsDelivr → gh-proxy → 直连
                String rest = u.substring("https://raw.githubusercontent.com/".length());
                String[] parts = rest.split("/", 4);
                if (parts.length == 4 && !parts[2].contains("/")) {
                    String jsd = "https://cdn.jsdelivr.net/gh/" + parts[0] + "/" + parts[1]
                            + "@" + parts[2] + "/" + parts[3];
                    if (!out.contains(jsd)) out.add(jsd);
                }
                if (!out.contains(u)) out.add(u);
                String p = "https://gh-proxy.com/" + u;
                if (!out.contains(p)) out.add(p);
                return out;
            }
            if (u.contains("avatars.githubusercontent.com/")) {
                // 头像：gh-proxy → 直连 → wsrv 小图代理
                String p = "https://gh-proxy.com/" + u;
                if (!out.contains(p)) out.add(p);
                if (!out.contains(u)) out.add(u);
                try {
                    String w = "https://wsrv.nl/?url=" + java.net.URLEncoder.encode(u, "UTF-8")
                            + "&w=96&h=96&fit=cover";
                    if (!out.contains(w)) out.add(w);
                } catch (Exception ignore) {
                }
                return out;
            }
            if (u.contains("github.com/")) {
                // github.com/owner.png：直连 → gh-proxy
                if (!out.contains(u)) out.add(u);
                String p = "https://gh-proxy.com/" + u;
                if (!out.contains(p)) out.add(p);
                return out;
            }
        } catch (Exception ignore) {
        }
        out.add(url);
        return out;
    }

    static Bitmap fetchOne(String url, int reqW, int reqH) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(3500);
            c.setReadTimeout(7000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", Net.ua);
            c.setRequestProperty("Accept", "image/*,*/*;q=0.8");
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) return null;
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
                if (bos.size() > 8 * 1024 * 1024) break;
            }
            in.close();
            byte[] data = bos.toByteArray();
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            int w = bounds.outWidth, h = bounds.outHeight;
            if (w <= 0 || h <= 0) return null;
            int sample = 1;
            while (reqW > 0 && reqH > 0 && (w / sample) > reqW * 2 && (h / sample) > reqH * 2) sample *= 2;
            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inSampleSize = sample;
            opt.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeByteArray(data, 0, data.length, opt);
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
