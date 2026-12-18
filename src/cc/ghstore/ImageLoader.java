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
    static final ExecutorService POOL = Executors.newFixedThreadPool(4);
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
        POOL.execute(new Runnable() {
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
        for (String u : candidates(url)) {
            Bitmap bm = fetchOne(u, reqW, reqH);
            if (bm != null) return bm;
        }
        return null;
    }

    /** GitHub 图片直连经常超时，按 jsDelivr → 镜像 → 直连 的顺序尝试。 */
    static java.util.List<String> candidates(String url) {
        java.util.List<String> out = new java.util.ArrayList<String>();
        try {
            String u = url;
            if (u.startsWith("https://raw.githubusercontent.com/")) {
                String rest = u.substring("https://raw.githubusercontent.com/".length());
                String[] parts = rest.split("/", 4);
                if (parts.length == 4) {
                    String branch = parts[2];
                    if (!branch.contains("/")) {
                        String jsd = "https://cdn.jsdelivr.net/gh/" + parts[0] + "/" + parts[1]
                                + "@" + branch + "/" + parts[3];
                        if (!out.contains(jsd)) out.add(jsd);
                    }
                }
                for (int i = 1; i < Net.DL_PREFIX.length; i++) {
                    String m = Net.accel(u, i);
                    if (m != null && !out.contains(m)) out.add(m);
                }
                if (!out.contains(u)) out.add(u);
                return out;
            }
            if (u.contains("avatars.githubusercontent.com/")) {
                // 头像：gh-proxy 优先，其次直连/小尺寸代理
                String p = "https://gh-proxy.com/" + u;
                if (!out.contains(p)) out.add(p);
                if (!out.contains(u)) out.add(u);
                try {
                    String w = "https://wsrv.nl/?url=" + java.net.URLEncoder.encode(u, "UTF-8")
                            + "&w=96&h=96&fit=cover";
                    if (!out.contains(w)) out.add(w);
                } catch (Exception ignore) {
                }
                for (int i = 1; i < Net.DL_PREFIX.length; i++) {
                    String m = Net.accel(u, i);
                    if (m != null && !out.contains(m)) out.add(m);
                }
                return out;
            }
            if (u.contains("github.com/") || u.contains("githubusercontent.com/")) {
                if (u.startsWith("https://github.com/")) {
                    if (!out.contains(u)) out.add(u); // github.com/owner.png 直连通常较快
                }
                for (int i = 2; i < Net.DL_PREFIX.length; i++) {
                    String m = Net.accel(u, i);
                    if (m != null && !out.contains(m)) out.add(m);
                }
                for (int i = 1; i < 2 && i < Net.DL_PREFIX.length; i++) {
                    String m = Net.accel(u, i);
                    if (m != null && !out.contains(m)) out.add(m);
                }
                if (!out.contains(u)) out.add(u);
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
            c.setConnectTimeout(6000);
            c.setReadTimeout(12000);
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
