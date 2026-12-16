package cc.ghstore;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 联网检查 GitHub Release 更新：启动时自动查一次，也可在「我的 → 关于」手动查。 */
public class UpdateChecker {

    /** 更新源：本仓库的 GitHub Releases。 */
    static final String API_PATH = "/repos/moshengdeni/ghstore/releases/latest";
    static final ExecutorService POOL = Executors.newSingleThreadExecutor();
    static boolean checkedOnLaunch = false;

    public static void checkOnLaunch(final Activity act) {
        if (checkedOnLaunch) return;
        checkedOnLaunch = true;
        check(act, false);
    }

    public static void checkManual(final Activity act) {
        check(act, true);
    }

    static String versionName(Activity act) {
        try {
            PackageInfo pi = act.getPackageManager().getPackageInfo(act.getPackageName(), 0);
            return pi.versionName == null ? "" : pi.versionName;
        } catch (Exception e) {
            return "";
        }
    }

    static String norm(String v) {
        if (v == null) return "";
        v = v.trim();
        while (v.startsWith("v") || v.startsWith("V")) v = v.substring(1);
        int k = v.indexOf('-');
        if (k > 0) v = v.substring(0, k);
        return v;
    }

    static int num(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9].*", ""));
        } catch (Exception e) {
            return 0;
        }
    }

    /** 版本号逐段比较：a>b 返回 1，相等 0，a<b 返回 -1。 */
    static int cmp(String a, String b) {
        String[] x = a.split("\\.");
        String[] y = b.split("\\.");
        int n = Math.max(x.length, y.length);
        for (int i = 0; i < n; i++) {
            int xi = i < x.length ? num(x[i]) : 0;
            int yi = i < y.length ? num(y[i]) : 0;
            if (xi != yi) return xi > yi ? 1 : -1;
        }
        return 0;
    }

    static void check(final Activity act, final boolean manual) {
        final Activity holder = act;
        POOL.execute(new Runnable() {
            public void run() {
                String tag = null, body = null, url = null, err = null;
                try {
                    String json = Net.api(API_PATH);
                    JSONObject o = new JSONObject(json);
                    tag = o.optString("tag_name", "");
                    body = o.optString("body", "");
                    url = o.optString("html_url", "");
                    String apk = null;
                    JSONArray assets = o.optJSONArray("assets");
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject a = assets.getJSONObject(i);
                            String n = a.optString("name", "");
                            if (n.toLowerCase().endsWith(".apk")) {
                                apk = a.optString("browser_download_url", "");
                                if (apk.length() > 0) break;
                            }
                        }
                    }
                    if (apk != null && apk.length() > 0) url = apk;
                } catch (Exception e) {
                    err = e.getMessage() == null ? e.toString() : e.getMessage();
                }
                final String ftag = tag, fbody = body, furl = url, ferr = err;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    public void run() {
                        if (holder.isFinishing()) return;
                        if (ferr != null) {
                            if (manual) {
                                Toast.makeText(holder, "检查更新失败：" + ferr, Toast.LENGTH_SHORT).show();
                            }
                            return;
                        }
                        String cur = versionName(holder);
                        String latest = norm(ftag);
                        if (cmp(latest, cur) > 0) {
                            showDialog(holder, ftag, fbody, furl);
                        } else if (manual) {
                            Toast.makeText(holder, "已是最新版本 v" + cur, Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        });
    }

    static void showDialog(final Activity act, String tag, String body, final String url) {
        String msg = body == null ? "" : body.trim();
        if (msg.length() > 1500) msg = msg.substring(0, 1500) + "…";
        if (msg.length() == 0) msg = "建议更新到最新版本。";
        String target = url;
        if (target == null || target.length() == 0) target = "https://github.com/moshengdeni/ghstore/releases";
        final String link = target;
        new AlertDialog.Builder(act)
                .setTitle("发现新版本 " + tag)
                .setMessage(msg)
                .setPositiveButton("去下载", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            act.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link)));
                        } catch (Exception e) {
                            Toast.makeText(act, "打开浏览器失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("稍后", null)
                .show();
    }
}
