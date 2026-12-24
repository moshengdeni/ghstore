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
    /** 项目卡片、详情页和模块页共用同一刷新间隔，避免同一任务显示不同步。 */
    public static final long POLL_MS = 600L;

    public static int percent(long done, long total, long fallbackTotal) {
        long t = total > 0 ? total : fallbackTotal;
        if (t <= 0) return 0;
        int p = (int) (done * 100 / t);
        if (p < 0) p = 0;
        return Math.min(99, p);
    }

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
            return percent(done, total, 0);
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
                    if (r.total <= 0) r.total = Prefs.dlSize(ctx, r.id);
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

    /** repo -> 最新一条记录：进行中优先，其次成功优先，再按 id 取最新。 */
    public static Map<String, Row> latestByRepo(Context ctx) {
        Map<String, Row> m = new HashMap<String, Row>();
        for (Row r : all(ctx)) {
            if (r.repo == null || r.repo.isEmpty()) continue;
            Row prev = m.get(r.repo);
            if (prev == null) {
                m.put(r.repo, r);
                continue;
            }
            boolean ra = r.active(), pa = prev.active();
            if (ra && !pa) {
                m.put(r.repo, r);
            } else if (ra && pa) {
                if (r.status == DownloadManager.STATUS_RUNNING) m.put(r.repo, r);
            } else if (!ra && !pa) {
                boolean rs = r.status == DownloadManager.STATUS_SUCCESSFUL;
                boolean ps = prev.status == DownloadManager.STATUS_SUCCESSFUL;
                if (rs && !ps) m.put(r.repo, r);
                else if (rs == ps && r.id > prev.id) m.put(r.repo, r);
            }
        }
        return m;
    }

    // 正在测速选通道的仓库（内存态，最多保留 20 秒，跨页面共享）
    static final java.util.concurrent.ConcurrentHashMap<String, Long> PREP =
            new java.util.concurrent.ConcurrentHashMap<String, Long>();

    public static void setPreparing(String repo) {
        if (repo != null && !repo.isEmpty()) PREP.put(repo, System.currentTimeMillis());
    }

    public static void clearPreparing(String repo) {
        if (repo != null) PREP.remove(repo);
    }

    public static boolean isPreparing(String repo) {
        if (repo == null) return false;
        Long t = PREP.get(repo);
        if (t == null) return false;
        if (System.currentTimeMillis() - t > 20000L) {
            PREP.remove(repo);
            return false;
        }
        return true;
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
