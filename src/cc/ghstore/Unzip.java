package cc.ghstore;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** 解压 zip（防目录穿越），解压完自动找里面的 apk。 */
public class Unzip {

    public interface Cb {
        void done(File dir, int files, File apk);
        void fail(String msg);
    }

    static final Handler UI = new Handler(Looper.getMainLooper());

    public static File targetDir(Context c, String zipName) {
        String base = zipName;
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        File root = new File(c.getExternalFilesDir(null), "unzip");
        if (!root.exists()) root.mkdirs();
        return new File(root, Prefs.safe(base));
    }

    public static boolean isUnzipped(Context c, String zipName) {
        File d = targetDir(c, zipName);
        if (!d.exists() || !d.isDirectory()) return false;
        if (new File(d, ".gh_unzipped").exists()) return true;
        File[] fs = d.listFiles();
        return fs != null && fs.length > 0;
    }

    /** 后台解压，回调在主线程。 */
    public static void runAsync(final Context c, final File zip, final Cb cb) {
        new Thread(new Runnable() {
            public void run() {
                final File dir = targetDir(c, zip.getName());
                int files = 0;
                File apk = null;
                String err = null;
                try {
                    if (dir.exists()) deleteTree(dir);
                    dir.mkdirs();
                    files = extract(zip, dir);
                    if (files > 0) {
                        try {
                            new File(dir, ".gh_unzipped").createNewFile();
                        } catch (IOException ignore) {
                        }
                    }
                    apk = findApk(dir, 0);
                } catch (Exception e) {
                    err = e.getMessage() == null ? "解压失败" : e.getMessage();
                }
                final int n = files;
                final File a = apk;
                final String e2 = err;
                UI.post(new Runnable() {
                    public void run() {
                        if (e2 != null) cb.fail(e2);
                        else cb.done(dir, n, a);
                    }
                });
            }
        }).start();
    }

    static int extract(File zip, File out) throws IOException {
        int count = 0;
        String root = out.getCanonicalPath();
        ZipInputStream zis = null;
        try {
            zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(zip)));
            ZipEntry e;
            byte[] buf = new byte[8192];
            while ((e = zis.getNextEntry()) != null) {
                String name = e.getName();
                if (name == null || name.isEmpty()) continue;
                File f = new File(out, name);
                String path = f.getCanonicalPath();
                if (!path.equals(root) && !path.startsWith(root + File.separator)) {
                    throw new IOException("压缩包里有非法路径");
                }
                if (e.isDirectory()) {
                    f.mkdirs();
                    continue;
                }
                File parent = f.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                FileOutputStream fos = new FileOutputStream(f);
                try {
                    int r;
                    while ((r = zis.read(buf)) > 0) fos.write(buf, 0, r);
                } finally {
                    fos.close();
                }
                count++;
                zis.closeEntry();
            }
        } finally {
            if (zis != null) {
                try {
                    zis.close();
                } catch (IOException ignore) {
                }
            }
        }
        return count;
    }

    static File findApk(File dir, int depth) {
        if (depth > 4) return null;
        File[] fs = dir.listFiles();
        if (fs == null) return null;
        for (File f : fs) {
            if (f.isFile() && f.getName().toLowerCase().endsWith(".apk")) return f;
        }
        for (File f : fs) {
            if (f.isDirectory()) {
                File r = findApk(f, depth + 1);
                if (r != null) return r;
            }
        }
        return null;
    }

    static void deleteTree(File f) {
        if (f.isDirectory()) {
            File[] fs = f.listFiles();
            if (fs != null) for (File c : fs) deleteTree(c);
        }
        f.delete();
    }

    /** 解压目录里所有文件（前 N 个），给列表展示用。 */
    public static java.util.List<File> topFiles(File dir, int max) {
        java.util.List<File> out = new java.util.ArrayList<File>();
        collect(dir, out, max, 0);
        return out;
    }

    static void collect(File dir, java.util.List<File> out, int max, int depth) {
        if (out.size() >= max || depth > 3) return;
        File[] fs = dir.listFiles();
        if (fs == null) return;
        java.util.Arrays.sort(fs);
        for (File f : fs) {
            if (out.size() >= max) return;
            if (f.isFile()) out.add(f);
        }
        for (File f : fs) {
            if (out.size() >= max) return;
            if (f.isDirectory()) collect(f, out, max, depth + 1);
        }
    }
}
