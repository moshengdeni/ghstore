package cc.ghstore;

import android.app.Activity;
import android.app.Dialog;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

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
        check(act, false, null);
    }

    static boolean manualInFlight = false;
    static long lastManualStart = 0;
    static final long MANUAL_COOLDOWN_MS = 3000L;

    public static void checkManual(final Activity act) {
        checkManual(act, null);
    }

    /**
     * 手动检查更新。返回 false 表示上一次请求还在进行中，本次被忽略（不会重复提交）。
     */
    public static boolean checkManual(final Activity act, final Runnable onDone) {
        synchronized (UpdateChecker.class) {
            long now = android.os.SystemClock.uptimeMillis();
            if (manualInFlight) return false;
            if (lastManualStart != 0 && now - lastManualStart < MANUAL_COOLDOWN_MS) return false;
            lastManualStart = now;
            manualInFlight = true;
        }
        Runnable finish = new Runnable() {
            public void run() {
                synchronized (UpdateChecker.class) {
                    manualInFlight = false;
                }
                if (onDone != null) onDone.run();
            }
        };
        try {
            check(act, true, finish);
        } catch (Exception e) {
            synchronized (UpdateChecker.class) {
                manualInFlight = false;
            }
            if (onDone != null) onDone.run();
            return false;
        }
        return true;
    }

    /** 隐藏测试入口（搜索框输入“测试更新弹窗jjm”）：直接用最新 Release 数据展示更新弹窗。 */
    public static void showTestDialog(final Activity act) {
        final Activity holder = act;
        POOL.execute(new Runnable() {
            public void run() {
                String tag = "v12.2", body = "更新弹窗测试预览", url = "https://github.com/moshengdeni/ghstore/releases";
                try {
                    JSONObject o = new JSONObject(Net.api(API_PATH));
                    String t = o.optString("tag_name", "");
                    if (t.length() > 0) tag = t;
                    String b = o.optString("body", "");
                    if (b.length() > 0) body = b;
                    String u = o.optString("html_url", url);
                    JSONArray assets = o.optJSONArray("assets");
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject a = assets.getJSONObject(i);
                            String n = a.optString("name", "");
                            if (n.toLowerCase().endsWith(".apk")) {
                                String au = a.optString("browser_download_url", "");
                                if (au.length() > 0) { u = au; break; }
                            }
                        }
                    }
                    url = u;
                } catch (Exception ignore) {
                }
                final String ft = tag, fb = body, fu = url;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    public void run() {
                        if (!holder.isFinishing()) showDialog(holder, ft, fb, fu);
                    }
                });
            }
        });
    }

    static String versionName(Activity act) {
        try {
            PackageInfo pi = act.getPackageManager().getPackageInfo(act.getPackageName(), 0);
            return pi.versionName == null ? "" : pi.versionName;
        } catch (Exception e) {
            return "";
        }
    }

    static int versionCode(Activity act) {
        try {
            PackageInfo pi = act.getPackageManager().getPackageInfo(act.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? (int) pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    static String norm(String v) {
        return VersionLogic.norm(v);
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
        return VersionLogic.cmp(a, b);
    }

    static void check(final Activity act, final boolean manual, final Runnable onDone) {
        final Activity holder = act;
        POOL.execute(new Runnable() {
            public void run() {
                String tag = null, body = null, url = null, err = null;
                boolean force = false;
                String forceMsg = "";
                int latestVc = 0;
                try {
                    // 强制更新由仓库里的 update-config.json 控制
                    JSONObject cfgFile = new JSONObject(Net.api(
                            "/repos/moshengdeni/ghstore/contents/update-config.json"));
                    String b64 = cfgFile.optString("content", "")
                            .replace("\n", "").replace("\r", "");
                    String cfgText = new String(android.util.Base64.decode(
                            b64, android.util.Base64.DEFAULT), "UTF-8");
                    JSONObject cfg = new JSONObject(cfgText);
                    int curVc = versionCode(act);
                    int minVc = cfg.optInt("min_version_code", 0);
                    latestVc = cfg.optInt("latest_version_code", 0);
                    if (cfg.optBoolean("enabled", false) && minVc > 0
                            && curVc > 0 && curVc < minVc) {
                        force = true;
                        forceMsg = cfg.optString("message", "");
                    }
                } catch (Exception ignore) {
                    // 配置不存在或读取失败时保持普通更新流程
                }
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
                final boolean fforce = force;
                final String fmsg = forceMsg;
                final int flatestVc = latestVc;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    public void run() {
                        try {
                            if (holder.isFinishing()) return;
                            if (ferr != null) {
                                if (manual) {
                                    Toast.makeText(holder, "检查更新失败：" + ferr, Toast.LENGTH_SHORT).show();
                                }
                                return;
                            }
                            String cur = versionName(holder);
                            String latest = norm(ftag);
                            int curVc = versionCode(holder);
                            boolean blockedByTest = flatestVc > 0 && curVc >= flatestVc;
                            if (fforce || (cmp(latest, cur) > 0 && !blockedByTest)) {
                                showDialog(holder, ftag, fbody, furl, fforce, fmsg);
                            } else if (manual) {
                                Toast.makeText(holder, "已是最新版本 v" + cur, Toast.LENGTH_SHORT).show();
                            }
                        } finally {
                            if (onDone != null) onDone.run();
                        }
                    }
                });
            }
        });
    }

    static int dp(Context c, int v) {
        return (int) (v * c.getResources().getDisplayMetrics().density);
    }

    static void showDialog(final Activity act, String tag, String body, final String url) {
        showDialog(act, tag, body, url, false, "");
    }

    static void showDialog(final Activity act, String tag, String body, final String url,
                           final boolean force, String forceMsg) {
        String msg = body == null ? "" : body.trim();
        if (msg.length() > 1200) msg = msg.substring(0, 1200) + "…";
        if (force && forceMsg != null && !forceMsg.trim().isEmpty()) msg = forceMsg.trim();
        if (msg.length() == 0) msg = "建议更新到最新版本。";
        String target = url;
        if (target == null || target.length() == 0) target = "https://github.com/moshengdeni/ghstore/releases";
        final String link = target;
        final String tagText = tag == null ? "" : tag;
        Palette p = Palette.of(act);
        final int surface = p.light ? 0xFFFFFFFF : 0xFF161B22;
        int line = p.line, txt = p.text, sub = p.sub, dim = p.dim, acc = p.accent, onAcc = p.onAccent;

        final Dialog d = new Dialog(act);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(act, 20), dp(act, 18), dp(act, 20), dp(act, 14));
        root.setBackground(Glass.make(act, surface, line, 24, false));

        LinearLayout head = new LinearLayout(act);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(act);
        title.setText(force ? "需要更新" : "发现新版本");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        title.setTextColor(txt);
        title.setTypeface(null, Typeface.BOLD);
        head.addView(title, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (tagText.length() > 0) {
            TextView ver = new TextView(act);
            ver.setText(tagText);
            ver.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            ver.setTextColor(onAcc);
            ver.setTypeface(null, Typeface.BOLD);
            ver.setPadding(dp(act, 10), dp(act, 4), dp(act, 10), dp(act, 4));
            ver.setBackground(Glass.make(act, acc, 0, 999, false));
            head.addView(ver);
        }
        root.addView(head);

        TextView meta = new TextView(act);
        meta.setText("当前 v" + versionName(act) + "  →  最新 " + (tagText.length() > 0 ? tagText : "—"));
        meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        meta.setTextColor(dim);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = dp(act, 6);
        root.addView(meta, mlp);

        TextView notes = new TextView(act);
        notes.setText(msg);
        notes.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        notes.setTextColor(sub);
        notes.setLineSpacing(dp(act, 3), 1f);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(act, 14);
        root.addView(notes, nlp);

        View div = new View(act);
        div.setBackgroundColor(line);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(act, 1)));
        dlp.topMargin = dp(act, 16);
        dlp.bottomMargin = dp(act, 12);
        root.addView(div, dlp);

        LinearLayout btnRow = new LinearLayout(act);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);

        if (!force) {
            TextView later = new TextView(act);
            later.setText("稍后");
            later.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            later.setTextColor(sub);
            later.setPadding(dp(act, 6), dp(act, 10), dp(act, 14), dp(act, 10));
            later.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { d.dismiss(); }
            });
            PressFx.attach(later);
            btnRow.addView(later);
        }

        View spacer = new View(act);
        btnRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        if (!force) {
            TextView browser = new TextView(act);
            browser.setText("浏览器打开");
            browser.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            browser.setTextColor(sub);
            browser.setPadding(dp(act, 10), dp(act, 10), dp(act, 10), dp(act, 10));
            browser.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    d.dismiss();
                    openBrowser(act, link);
                }
            });
            PressFx.attach(browser);
            btnRow.addView(browser);
        }

        TextView dl = new TextView(act);
        dl.setText(force ? "立即更新" : "下载安装");
        dl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        dl.setTextColor(onAcc);
        dl.setTypeface(null, Typeface.BOLD);
        dl.setGravity(Gravity.CENTER);
        dl.setPadding(dp(act, 18), dp(act, 10), dp(act, 18), dp(act, 10));
        dl.setBackground(Glass.make(act, acc, 0, 999, false));
        dl.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (!force) d.dismiss();
                else {
                    dl.setEnabled(false);
                    dl.setAlpha(0.55f);
                    dl.setText("正在下载…");
                }
                startDownload(act, link, tagText);
            }
        });
        PressFx.attach(dl);
        LinearLayout.LayoutParams dl_lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dl_lp.leftMargin = dp(act, 8);
        btnRow.addView(dl, dl_lp);

        root.addView(btnRow);
        d.setContentView(root);
        d.setCanceledOnTouchOutside(!force);
        if (force) {
            d.setCancelable(false);
            d.setOnKeyListener(new android.content.DialogInterface.OnKeyListener() {
                public boolean onKey(android.content.DialogInterface dialog, int keyCode,
                                     android.view.KeyEvent event) {
                    return keyCode == android.view.KeyEvent.KEYCODE_BACK
                            && event.getAction() == android.view.KeyEvent.ACTION_DOWN;
                }
            });
        }
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            int screenW = act.getResources().getDisplayMetrics().widthPixels;
            w.setLayout(Math.max(dp(act, 280), screenW - dp(act, 48)),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.gravity = Gravity.CENTER;
            lp.dimAmount = 0.45f;
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setAttributes(lp);
        }
    }

    static void openBrowser(Activity act, String link) {
        try {
            act.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link)));
        } catch (Exception e) {
            Toast.makeText(act, "打开浏览器失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    static String apkName(String tag) {
        String v = norm(tag).replaceAll("[^0-9A-Za-z._-]", "_");
        if (v.isEmpty()) v = "latest";
        return "update-" + v + ".apk";
    }

    /** 用系统 DownloadManager 下载更新包：优先当前下载通道，失败自动换线路；完成后直接调起安装器。 */
    static void startDownload(final Activity act, final String url, final String tag) {
        // 先按用户在下载页的设置选线路；设置为自动时，后台测速选最快通道
        final Activity holder = act;
        Toast.makeText(act, "正在选择较快的下载线路…", Toast.LENGTH_SHORT).show();
        POOL.execute(new Runnable() {
            public void run() {
                int ch = 0;
                int manual = Prefs.dlChannel(holder);
                try {
                    if (manual >= 0 && manual < Net.DL_NAMES.length) ch = manual;
                    else ch = Net.fastestChannel(url);
                } catch (Exception e) {
                    ch = manual >= 0 ? manual : 0;
                }
                final int fch = ch;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    public void run() {
                        if (holder.isFinishing()) return;
                        beginDownload(holder, url, tag, fch);
                    }
                });
            }
        });
    }

    static void beginDownload(final Activity act, final String url, String tag, int firstChannel) {
        try {
            final DownloadManager dm = (DownloadManager) act.getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm == null) {
                Toast.makeText(act, "下载服务不可用", Toast.LENGTH_SHORT).show();
                return;
            }
            final String fname = apkName(tag);
            final File out = new File(act.getExternalFilesDir(null), "apk/" + fname);

            int pref = firstChannel;
            if (pref < 0 || pref >= Net.DL_PREFIX.length) pref = 0;
            final java.util.List<String> list = new java.util.ArrayList<String>();
            list.add(Net.accel(url, pref));
            for (int i = 0; i < Net.DL_PREFIX.length; i++) {
                if (i == pref) continue;
                String u = Net.accel(url, i);
                if (u != null && !list.contains(u)) list.add(u);
            }
            final String[] cand = list.toArray(new String[0]);
            final int[] idx = {0};
            final long[] idHolder = {0};

            final BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (!DownloadManager.ACTION_DOWNLOAD_COMPLETE.equals(intent.getAction())) return;
                    long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                    if (id < 0 || id != idHolder[0]) return;
                    int status = -1, reason = 0;
                    boolean found = false;
                    Cursor cur = null;
                    try {
                        cur = dm.query(new DownloadManager.Query().setFilterById(id));
                        if (cur != null && cur.moveToFirst()) {
                            found = true;
                            status = cur.getInt(cur.getColumnIndex(DownloadManager.COLUMN_STATUS));
                            reason = cur.getInt(cur.getColumnIndex(DownloadManager.COLUMN_REASON));
                        }
                    } catch (Exception ignore) {
                    } finally {
                        if (cur != null) try { cur.close(); } catch (Exception ignore) {}
                    }
                    // 用户从通知栏/下载管理取消：记录已被删掉（或原因码为未知）→ 不再自动重试
                    if (!found || (status == DownloadManager.STATUS_FAILED
                            && reason == DownloadManager.ERROR_UNKNOWN)) {
                        try { context.unregisterReceiver(this); } catch (Exception ignore) {}
                        try { if (out.exists()) out.delete(); } catch (Exception ignore) {}
                        return;
                    }
                    boolean ok = status == DownloadManager.STATUS_SUCCESSFUL && looksApk(out);
                    if (ok) {
                        try { context.unregisterReceiver(this); } catch (Exception ignore) {}
                        installApk(context, out);
                        return;
                    }
                    // 失败或拿到无效文件：清掉残留，换下一条线路
                    try { dm.remove(id); } catch (Exception ignore) {}
                    try { if (out.exists()) out.delete(); } catch (Exception ignore) {}
                    idx[0]++;
                    if (idx[0] < cand.length) {
                        try {
                            enqueueAttempt(dm, act, cand[idx[0]], fname, out, idHolder);
                            Toast.makeText(context, "下载失败，正在换线路重试…", Toast.LENGTH_SHORT).show();
                        } catch (Exception e) {
                            try { context.unregisterReceiver(this); } catch (Exception ignore) {}
                            Toast.makeText(context, "开始下载失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    } else {
                        try { context.unregisterReceiver(this); } catch (Exception ignore) {}
                        Toast.makeText(context, "更新下载失败（已尝试 " + cand.length + " 条线路，原因码 " + reason + "）",
                                Toast.LENGTH_LONG).show();
                    }
                }
            };
            IntentFilter filter = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
            if (Build.VERSION.SDK_INT >= 33) {
                act.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                act.registerReceiver(receiver, filter);
            }
            enqueueAttempt(dm, act, cand[0], fname, out, idHolder);
            Toast.makeText(act, "开始下载更新，完成后会调起安装", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(act, "开始下载失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    static void enqueueAttempt(DownloadManager dm, Activity act, String url, String fname,
                               File out, long[] idHolder) throws Exception {
        try {
            if (out != null && out.exists()) out.delete();
        } catch (Exception ignore) {
        }
        DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
        req.setTitle("代码货架更新");
        req.setDescription("正在下载新版本");
        req.setMimeType("application/vnd.android.package-archive");
        req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        req.setDestinationInExternalFilesDir(act, "apk", fname);
        req.addRequestHeader("User-Agent", Net.ua);
        if (Build.VERSION.SDK_INT >= 24) req.setAllowedOverMetered(true);
        req.setAllowedOverRoaming(true);
        idHolder[0] = dm.enqueue(req);
    }

    /** 简单校验：文件足够大且以 ZIP 头（PK）开头，避免把错误页面当 APK 去安装。 */
    static boolean looksApk(File f) {
        if (f == null || !f.isFile() || f.length() < 4096) return false;
        java.io.FileInputStream in = null;
        try {
            in = new java.io.FileInputStream(f);
            int a = in.read();
            int b = in.read();
            return a == 'P' && b == 'K';
        } catch (Exception e) {
            return false;
        } finally {
            if (in != null) try { in.close(); } catch (Exception ignore) {}
        }
    }

    static void installApk(Context c, File f) {
        try {
            if (f == null || !f.isFile()) {
                Toast.makeText(c, "更新包不存在", Toast.LENGTH_SHORT).show();
                return;
            }
            if (Build.VERSION.SDK_INT >= 26 && !c.getPackageManager().canRequestPackageInstalls()) {
                Toast.makeText(c, "请允许本应用安装未知来源应用", Toast.LENGTH_LONG).show();
                Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + c.getPackageName()));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(i);
                return;
            }
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(Prefs.uriFor(c, f), "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Exception e) {
            Toast.makeText(c, "无法调起安装器：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
