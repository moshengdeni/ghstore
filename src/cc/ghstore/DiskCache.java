package cc.ghstore;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

/** 磁盘缓存：打开页面先读缓存，网络结果后台刷新覆盖。 */
public class DiskCache {

    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "dcache");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    static String name(String key) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
            byte[] b = md.digest(key.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte x : b) sb.append(String.format("%02x", x & 0xff));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(key.hashCode());
        }
    }

    static File file(Context c, String key) {
        return new File(dir(c), name(key));
    }

    public static String get(Context c, String key) {
        File f = file(c, key);
        if (!f.exists()) return null;
        FileInputStream in = null;
        try {
            in = new FileInputStream(f);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) > 0) bos.write(buf, 0, r);
            return bos.toString("UTF-8");
        } catch (Exception e) {
            return null;
        } finally {
            if (in != null) try {
                in.close();
            } catch (Exception ignore) {
            }
        }
    }

    public static void put(Context c, String key, String value) {
        if (value == null) return;
        FileOutputStream out = null;
        try {
            File f = file(c, key);
            File tmp = new File(f.getAbsolutePath() + ".tmp");
            out = new FileOutputStream(tmp);
            out.write(value.getBytes("UTF-8"));
            out.flush();
            out.close();
            out = null;
            tmp.renameTo(f);
        } catch (Exception e) {
            try {
                if (out != null) out.close();
            } catch (Exception ignore) {
            }
        }
    }

    public static void remove(Context c, String key) {
        try {
            file(c, key).delete();
        } catch (Exception ignore) {
        }
    }

    public static int clear(Context c) {
        int n = 0;
        try {
            File[] fs = dir(c).listFiles();
            if (fs != null) {
                for (File f : fs) {
                    if (f.isFile() && f.delete()) n++;
                }
            }
        } catch (Exception ignore) {
        }
        return n;
    }

    public static int count(Context c) {
        try {
            File[] fs = dir(c).listFiles();
            return fs == null ? 0 : fs.length;
        } catch (Exception e) {
            return 0;
        }
    }

    public static long size(Context c) {
        long s = 0;
        try {
            File[] fs = dir(c).listFiles();
            if (fs != null) {
                for (File f : fs) if (f.isFile()) s += f.length();
            }
        } catch (Exception ignore) {
        }
        return s;
    }
}
