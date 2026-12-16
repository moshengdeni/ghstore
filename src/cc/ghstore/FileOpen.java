package cc.ghstore;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.webkit.MimeTypeMap;
import android.widget.Toast;

import java.io.File;

/** 按扩展名判断 mime，用系统应用打开或分享任意文件。 */
public class FileOpen {

    public static String mime(File f) {
        String name = f.getName().toLowerCase();
        if (name.endsWith(".apk")) return "application/vnd.android.package-archive";
        if (name.endsWith(".tar.gz") || name.endsWith(".tgz")) return "application/gzip";
        int d = name.lastIndexOf('.');
        String ext = d > 0 ? name.substring(d + 1) : "";
        String m = null;
        try {
            m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        } catch (Exception ignore) {
        }
        if (m == null) {
            // MimeTypeMap 不认识的常见格式补一下
            if (ext.equals("7z")) m = "application/x-7z-compressed";
            else if (ext.equals("rar")) m = "application/vnd.rar";
            else if (ext.equals("xz")) m = "application/x-xz";
            else if (ext.equals("jar")) m = "application/java-archive";
            else if (ext.equals("ipa")) m = "application/octet-stream";
            else if (ext.equals("exe") || ext.equals("msi")) m = "application/octet-stream";
            else if (ext.equals("deb")) m = "application/vnd.debian.binary-package";
            else m = "application/octet-stream";
        }
        return m;
    }

    /** 没有能打开的应用时返回 false。 */
    public static boolean open(Context c, File f) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(Prefs.uriFor(c, f), mime(f));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void share(Context c, File f) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType(mime(f));
            i.putExtra(Intent.EXTRA_STREAM, Prefs.uriFor(c, f));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            c.startActivity(Intent.createChooser(i, "用其他应用打开").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            Toast.makeText(c, "没有能打开这个文件的应用", Toast.LENGTH_SHORT).show();
        }
    }

    /** 直接打开，打不开就弹分享。 */
    public static void openOrShare(Context c, File f) {
        if (f == null || !f.exists()) {
            Toast.makeText(c, "文件不存在", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!open(c, f)) share(c, f);
    }
}
