package cc.ghstore;

import android.app.DownloadManager;
import android.content.Context;
import android.database.Cursor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 从系统 DownloadManager 查询各项目当前的下载进度（跨页面共享）。 */
public class DlProgress {

    public static class Row {
        public long id;
        public int status;
        public long done, total;
        public String title = "";
        public String repo = "";

        public boolean active() {
            return status == DownloadManager.STATUS_RUNNING
                    || status == DownloadManager.STATUS_PENDING
                    || status == DownloadManager.STATUS_PAUSED;
        }

        public int pct() {
            return total > 0 ? (int) (done * 100 / total) : 0;
        }
    }

    public static List<Row> all(Context ctx) {
        List<Row> out = new ArrayList<Row>();
        DownloadManager dm = (DownloadManager) ctx.getSystemService(Context.DOWNLOAD_SERVICE);
        if (dm == null) return out;
        Cursor cur = null;
        try {
            cur = dm.query(new DownloadManager.Query());
            if (cur != null) {
                while (cur.moveToNext()) {
                    Row r = new Row();
                    r.id = cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_ID));
                    r.status = cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                    r.done = cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                    r.total = cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                    String t = cur.getString(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE));
                    r.title = t == null ? "" : t;
                    String rp = Prefs.dlRepo(ctx, r.id);
                    r.repo = rp == null ? "" : rp;
                    out.add(r);
                }
            }
        } catch (Exception ignore) {
        } finally {
            if (cur != null) cur.close();
        }
        return out;
    }

    /** repo -> 进行中的下载记录 */
    public static Map<String, Row> activeByRepo(Context ctx) {
        Map<String, Row> m = new HashMap<String, Row>();
        for (Row r : all(ctx)) {
            if (!r.active() || r.repo.isEmpty()) continue;
            Row prev = m.get(r.repo);
            if (prev == null || r.status == DownloadManager.STATUS_RUNNING) m.put(r.repo, r);
        }
        return m;
    }

    public static Row latestSuccessful(Context ctx, String repo) {
        Row pick = null;
        for (Row r : all(ctx)) {
            if (!repo.equals(r.repo)) continue;
            if (r.status == DownloadManager.STATUS_SUCCESSFUL) pick = r;
        }
        return pick;
    }
}
