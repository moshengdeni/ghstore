package cc.ghstore;

import android.content.Context;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 超级激进预取：把列表里的所有项目提前抓详情和版本列表写进缓存。
 * 独立 12 线程池，页面打开直接读缓存，不等网络。
 */
public class CacheWarmer {

    static final ExecutorService ex = Executors.newFixedThreadPool(12);
    static final Set<String> queued = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    static final Set<String> cachedRels = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    public static void warm(Context c, List<String> fulls) {
        if (c == null || fulls == null || fulls.isEmpty()) return;
        final Context app = c.getApplicationContext();
        int n = 0;
        for (final String f : fulls) {
            if (f == null || f.isEmpty()) continue;
            if (n++ >= 80) break;
            boolean hasDetail = DiskCache.get(app, "detail:" + f) != null;
            boolean hasRels = Prefs.relsGet(app, f) != null;
            if (hasDetail && hasRels) continue;
            if (!queued.add(f)) continue;
            ex.execute(new Runnable() {
                public void run() {
                    try {
                        if (DiskCache.get(app, "detail:" + f) == null) {
                            Gh.Detail d = Gh.detail(f);
                            if (d.error == null) {
                                Gh.cacheDetail(app, d);
                                Prefs.starPut(app, f, d.stars);
                                Prefs.descPut(app, f, d.desc);
                            }
                        }
                        if (Prefs.relsGet(app, f) == null) {
                            try {
                                Gh.releases(app, f, 6);
                            } catch (Exception ignore) {
                            }
                        }
                        cachedRels.add(f);
                    } catch (Exception ignore) {
                    } finally {
                        queued.remove(f);
                    }
                }
            });
        }
    }

    public static boolean hasDetail(Context c, String full) {
        return c != null && full != null && DiskCache.get(c, "detail:" + full) != null;
    }
}
