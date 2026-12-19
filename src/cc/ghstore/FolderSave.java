package cc.ghstore;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Intent;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;

/** 保存文件：先让用户在系统文件夹选择器里选目录，再在该目录创建同名文件。 */
public class FolderSave {

    public static void pick(Activity a, File src, int reqCode) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        a.startActivityForResult(i, reqCode);
    }

    /** 把 src 复制到用户选中的文件夹；失败时抛出带中文原因的异常。 */
    public static String save(Activity a, Intent data, File src) throws Exception {
        if (data == null || data.getData() == null) return null;
        if (src == null || !src.exists() || src.length() == 0) throw new Exception("源文件不存在或尚未下载完成");
        Uri tree = data.getData();
        ContentResolver cr = a.getContentResolver();
        try {
            int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            if (flags != 0) cr.takePersistableUriPermission(tree, flags);
        } catch (Exception ignore) {
        }
        String docId = DocumentsContract.getTreeDocumentId(tree);
        Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, docId);
        Uri out = DocumentsContract.createDocument(cr, parent, FileOpen.mime(src), src.getName());
        if (out == null) throw new Exception("这个文件夹不可写入，请换一个位置");
        FileInputStream in = null;
        OutputStream os = null;
        try {
            os = cr.openOutputStream(out);
            if (os == null) throw new Exception("目标位置不可写入");
            in = new FileInputStream(src);
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            os.flush();
            return "已保存到所选文件夹：" + src.getName();
        } finally {
            try { if (in != null) in.close(); } catch (Exception ignore) {}
            try { if (os != null) os.close(); } catch (Exception ignore) {}
        }
    }
}
