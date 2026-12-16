package cc.ghstore;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 匿名联网统计：App 直接请求公开免费计数器（abacus.jasoncameron.dev），无需自建服务。
 * 上报内容只有随机安装 ID、仓库名；同一安装对同一仓库只算一次“人数”。
 */
public class StatsClient {

    static final String BASE = "https://countapi.mileshilliard.com/api/v1";
    static final String NS = "ghstore_aio_";

    public interface Cb {
        void done(long users, long downloads);
    }

    static String key(String repo, String suffix) {
        String k = repo.toLowerCase().replaceAll("[^a-z0-9]", "_");
        if (k.length() > 40) k = k.substring(0, 40);
        return NS + k + suffix;
    }

    static long hit(String key) {
        String full = key.startsWith(NS) ? key : NS + key;
        for (int attempt = 0; attempt < 3; attempt++) {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(BASE + "/hit/" + full).openConnection();
                c.setConnectTimeout(4000);
                c.setReadTimeout(4000);
                c.setRequestProperty("User-Agent", Net.ua);
                int code = c.getResponseCode();
                if (code == 200) {
                    InputStream in = c.getInputStream();
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] b = new byte[1024];
                    int r;
                    while ((r = in.read(b)) > 0) bos.write(b, 0, r);
                    in.close();
                    long v = new JSONObject(bos.toString("UTF-8")).optLong("value", -1);
                    if (v >= 0) return v;
                }
            } catch (Exception ignore) {
            } finally {
                if (c != null) c.disconnect();
            }
        }
        return -1;
    }

    /** 打开 App 时确保本机算一个使用人数（成功后才打标记，失败下次启动再试）。 */
    public static void ensureInstall(final Context c) {
        if (Prefs.statsInstallReported(c)) return;
        new Thread(new Runnable() {
            public void run() {
                ensureInstallSync(c);
            }
        }).start();
    }

    static void ensureInstallSync(Context c) {
        if (Prefs.statsInstallReported(c)) return;
        long v = hit("all_u");
        if (v >= 0) {
            Prefs.markStatsInstall(c);
            Prefs.setStatsUsers(c, v);
        }
    }

    /** 打开 App 时后台预取累计使用人数写入缓存，后面进统计页直接秒开。 */
    public static void preloadUsers(final Context c) {
        new Thread(new Runnable() {
            public void run() {
                long v = hitGet("all_u");
                if (v >= 0) Prefs.setStatsUsers(c, v);
            }
        }).start();
    }

    public static void reportDownload(final Context c, final String repo) {
        if (repo == null || repo.isEmpty()) return;
        new Thread(new Runnable() {
            public void run() {
                try {
                    ensureInstallSync(c);
                    hit(key(repo, "_d"));
                    hit("all_d");
                    if (!Prefs.statsRepoReported(c, repo)) {
                        if (hit(key(repo, "_u")) >= 0) Prefs.markStatsRepo(c, repo);
                    }
                } catch (Exception ignore) {
                }
            }
        }).start();
    }

    public static void fetch(final Context c, final String repo, final Cb cb) {
        new Thread(new Runnable() {
            public void run() {
                long users = hitGet(key(repo, "_u"));
                long downloads = hitGet(key(repo, "_d"));
                final long fu = users, fd = downloads;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    public void run() {
                        cb.done(fu, fd);
                    }
                });
            }
        }).start();
    }

    static long hitGet(String key) {
        String full = key.startsWith(NS) ? key : NS + key;
        for (int attempt = 0; attempt < 3; attempt++) {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(BASE + "/get/" + full).openConnection();
                c.setConnectTimeout(4000);
                c.setReadTimeout(4000);
                c.setRequestProperty("User-Agent", Net.ua);
                int code = c.getResponseCode();
                if (code == 404) return 0;
                if (code == 200) {
                    InputStream in = c.getInputStream();
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] b = new byte[1024];
                    int r;
                    while ((r = in.read(b)) > 0) bos.write(b, 0, r);
                    in.close();
                    long v = new JSONObject(bos.toString("UTF-8")).optLong("value", -1);
                    if (v >= 0) return v;
                }
            } catch (Exception ignore) {
            } finally {
                if (c != null) c.disconnect();
            }
        }
        return -1;
    }
}
