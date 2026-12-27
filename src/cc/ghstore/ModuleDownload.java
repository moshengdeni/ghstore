package cc.ghstore;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import java.io.File;
import java.io.FileInputStream;

/** 模块下载：照搬项目下载流程（应用目录落盘 → 安装/保存），记录下载 ID 便于重建卡片后恢复状态。 */
public final class ModuleDownload {
    private ModuleDownload() {}

    public interface Cb {
        void onStart(long id, int channel);
        void onErr(String msg);
    }

    /** 跟随项目下载设置：手动指定则用指定通道，否则自动测速选最快。 */
    public static int pickChannel(Activity act, RootModule m) {
        int manual = Prefs.dlChannel(act);
        if (manual >= 0 && manual < Net.DL_NAMES.length) return manual;
        // F-Droid raw.githubusercontent APK：代理通道可能返回错误页，自动模式走直连更可靠
        String u = m.downloadUrl == null ? "" : m.downloadUrl;
        if (u.startsWith("https://raw.githubusercontent.com/")) return 0;
        try {
            int ch = Net.fastestChannel(m.downloadUrl);
            return (ch >= 0 && ch < Net.DL_NAMES.length) ? ch : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    public static String fileName(RootModule m) {
        String base = RootModule.safeName(m.id + "-" + (m.version == null ? "" : m.version));
        return base + ("LSPosed".equals(m.source) ? ".apk" : ".zip");
    }

    public static File file(Activity act, RootModule m) {
        return new File(new File(act.getExternalFilesDir(null), "apk"), Prefs.safe(fileName(m)));
    }

    public static boolean validFile(Activity act, RootModule m, File f) {
        if (f == null || !f.isFile() || f.length() < 64) return false;
        String fn = f.getName().toLowerCase();
        try {
            if (fn.endsWith(".apk")) {
                PackageManager pm = act.getPackageManager();
                PackageInfo pi = pm.getPackageArchiveInfo(f.getAbsolutePath(), 0);
                return pi != null && pi.packageName != null && !pi.packageName.isEmpty();
            }
            FileInputStream in = new FileInputStream(f);
            try {
                int a = in.read(), b = in.read();
                return a == 'P' && b == 'K';
            } finally { in.close(); }
        } catch (Exception e) {
            return false;
        }
    }

    public static File savedFile(Activity act, RootModule m) {
        File f = file(act, m);
        if (f.exists() && f.length() > 0) {
            if (validFile(act, m, f)) return f;
            f.delete();
            Prefs.clearRootDl(act, RootModule.key(m));
            return null;
        }
        // 兼容旧版本写入的路径
        File alt = new File(new File(act.getExternalFilesDir(null), "root_modules"), fileName(m));
        if (alt.exists() && alt.length() > 0) {
            if (validFile(act, m, alt)) return alt;
            alt.delete();
            Prefs.clearRootDl(act, RootModule.key(m));
        }
        return null;
    }

    public static long savedId(Context c, RootModule m) {
        return Prefs.rootDlId(c, RootModule.key(m));
    }

    public static void start(final Activity act, final RootModule m, final Cb cb) {
        if (m == null || m.downloadUrl == null || m.downloadUrl.trim().isEmpty()) {
            if (cb != null) cb.onErr("没有可下载的文件");
            return;
        }
        // 完全复用项目下载逻辑：自动测速、手动通道、下载页记录、文件落盘 apk 目录
        final String fn = fileName(m);
        final boolean apk = fn.toLowerCase().endsWith(".apk");
        Gh.Asset a = new Gh.Asset();
        a.name = fn;
        a.url = m.downloadUrl;
        a.size = 0;
        a.kind = apk ? 1 : 2;
        final String repoLabel = (apk ? "Root 模块（LSPosed）：" : "Root 模块（Magisk）：") + m.name;
        Downloader.start(act, repoLabel, m.version == null ? "" : m.version, a,
                new Downloader.StartCb() {
                    public void onStart(long id, int channel) {
                        Prefs.putRootDl(act, RootModule.key(m), id, file(act, m).getAbsolutePath());
                        Prefs.putDownloadModule(act, id, m.toJson().toString());
                        if (cb != null) cb.onStart(id, channel);
                    }
                    public void onErr(String msg) {
                        if (cb != null) cb.onErr(msg);
                    }
                });
    }

    public static void cancel(Activity act, RootModule m) {
        try {
            long id = savedId(act, m);
            if (id > 0) {
                DownloadManager dm = (DownloadManager) act.getSystemService(Context.DOWNLOAD_SERVICE);
                dm.remove(id);
            }
            Prefs.clearRootDl(act, RootModule.key(m));
            File f = file(act, m);
            if (f != null && f.exists()) f.delete();
        } catch (Exception ignore) {}
    }
}
