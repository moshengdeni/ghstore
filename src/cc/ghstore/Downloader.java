package cc.ghstore;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** 下载 + 版本选择弹窗（圆角统一）。下载前并发探测所有通道，选最快的一条。 */
public class Downloader {

    public interface OnPick {
        void onPick(Gh.Asset a, String version);
    }

    static final java.util.concurrent.ConcurrentHashMap<String, Boolean> CANCEL_START =
            new java.util.concurrent.ConcurrentHashMap<String, Boolean>();

    /** 取消某仓库正在测速待入队或正在进行的下载。 */
    public static void cancel(Context c, String repo) {
        if (repo == null || repo.isEmpty()) return;
        CANCEL_START.put(repo, Boolean.TRUE);
        try {
            DownloadManager dm = (DownloadManager) c.getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm != null) {
                for (DlProgress.Row r : DlProgress.all(c)) {
                    if (!r.active() || !repo.equals(r.repo)) continue;
                    try { dm.remove(r.id); } catch (Exception ignore) {}
                }
            }
        } catch (Exception ignore) {}
        DlProgress.clearPreparing(repo);
    }

    public interface StartCb {
        void onStart(long id, int channel);

        void onErr(String msg);
    }

    static int dp(Context c, int v) {
        return (int) (v * c.getResources().getDisplayMetrics().density);
    }

    static Drawable round(Context c, int fill, int stroke, float radius) {
        return Glass.make(c, fill, stroke, radius, false);
    }

    static TextView tv(Context c, String s, int sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp < 12 ? 12 : sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    public static long enqueue(Context c, String repo, String version, Gh.Asset a, int channel) throws Exception {
        String fname = Prefs.safe(a.name);
        String url = Net.accel(a.url, channel);
        if (url == null || url.isEmpty()) throw new Exception("下载地址为空");
        DownloadManager dm = (DownloadManager) c.getSystemService(Context.DOWNLOAD_SERVICE);
        DownloadManager.Request req = new DownloadManager.Request(android.net.Uri.parse(url));
        req.setTitle(a.name);
        req.setDescription(repo + (version == null ? "" : "  " + version));
        try {
            req.setMimeType(FileOpen.mime(new File(fname)));
        } catch (Exception ignore) {
        }
        req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        req.setDestinationInExternalFilesDir(c, "apk", fname);
        req.addRequestHeader("User-Agent", Net.ua);
        if (Build.VERSION.SDK_INT >= 24) req.setAllowedOverMetered(true);
        req.setAllowedOverRoaming(true);
        long id = dm.enqueue(req);
        Prefs.putDownload(c, id, a.name, repo,
                new File(c.getExternalFilesDir(null), "apk/" + fname).getAbsolutePath(), version);
        Prefs.putDownloadSize(c, id, a.size);
        StatsClient.reportDownload(c, repo);
        return id;
    }

    /**
     * 下载前测速所有通道，选最快的一条再入队。回调在主线程。
     */
    public static void start(final Activity act, final String repo, final String version,
                             final Gh.Asset a, final StartCb cb) {
        final Handler ui = new Handler(Looper.getMainLooper());
        CANCEL_START.remove(repo);
        DlProgress.setPreparing(repo);
        new Thread(new Runnable() {
            public void run() {
                int ch = 0;
                int manual = Prefs.dlChannel(act);
                try {
                    if (manual >= 0 && manual < Net.DL_NAMES.length) {
                        ch = manual;
                    } else if (a.url != null && a.url.startsWith("https://raw.githubusercontent.com/")) {
                        // raw APK 走代理容易拿到错误页，自动模式直连
                        ch = 0;
                    } else {
                        ch = Net.fastestChannel(a.url);
                    }
                } catch (Exception ignore) {
                    ch = manual >= 0 ? manual : 0;
                }
                long id = -1;
                String err = null;
                if (CANCEL_START.remove(repo) != null) {
                    DlProgress.clearPreparing(repo);
                    final String ferr = "已取消";
                    ui.post(new Runnable() {
                        public void run() { cb.onErr(ferr); }
                    });
                    return;
                }
                try {
                    id = enqueue(act.getApplicationContext(), repo, version, a, ch);
                    if (CANCEL_START.remove(repo) != null) {
                        try {
                            DownloadManager dm = (DownloadManager) act.getApplicationContext()
                                    .getSystemService(Context.DOWNLOAD_SERVICE);
                            if (dm != null && id > 0) dm.remove(id);
                        } catch (Exception ignore) {}
                        err = "已取消";
                        id = -1;
                    }
                } catch (Exception e) {
                    err = e.getMessage() == null ? "下载失败" : e.getMessage();
                }
                DlProgress.clearPreparing(repo);
                final int fch = ch;
                final long fid = id;
                final String ferr = err;
                ui.post(new Runnable() {
                    public void run() {
                        if (ferr != null) cb.onErr(ferr);
                        else cb.onStart(fid, fch);
                    }
                });
            }
        }).start();
    }

    public static void pick(final Activity act, final String repo, final OnPick cb) {
        String cached = Prefs.relsGet(act, repo);
        if (cached != null) {
            try {
                List<Gh.Release> rels = Gh.ensureDownloadable(Gh.parseReleases(cached), repo);
                show(act, repo, rels, cb, null);
                return;
            } catch (Exception ignore) {
            }
        }
        Toast.makeText(act, "正在获取版本列表…", Toast.LENGTH_SHORT).show();
        final Handler ui = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            public void run() {
                List<Gh.Release> rels = null;
                String err = null;
                try {
                    rels = Gh.releases(act, repo, 10);
                } catch (Exception e) {
                    err = e.getMessage() == null ? "获取失败" : e.getMessage();
                }
                final List<Gh.Release> r2 = rels;
                final String e2 = err;
                ui.post(new Runnable() {
                    public void run() {
                        if (act.isFinishing()) return;
                        if (r2 == null) {
                            // 网络失败也给源码包兜底，永远有可下载项
                            List<Gh.Release> fallback = Gh.ensureDownloadable(new ArrayList<Gh.Release>(), repo);
                            show(act, repo, fallback, cb, e2 + "  已提供源码包下载");
                            return;
                        }
                        show(act, repo, r2, cb, null);
                    }
                });
            }
        }).start();
    }

    static void show(final Activity act, String repo, List<Gh.Release> rels,
                     final OnPick cb, String note) {
        final android.app.Dialog[] ref = new android.app.Dialog[1];
        final Palette p = Palette.of(act);

        LinearLayout panel = new LinearLayout(act);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Glass.make(act, p.card, p.line, 22, true));

        // 标题（居中）+ 关闭
        FrameLayout head = new FrameLayout(act);
        head.setPadding(dp(act, 18), dp(act, 16), dp(act, 18), dp(act, 8));
        TextView title = tv(act, repo, 16, p.text, true);
        title.setGravity(Gravity.CENTER);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(act, 34);
        tlp.rightMargin = dp(act, 34);
        head.addView(title, tlp);
        TextView close = tv(act, "✕", 16, p.sub, false);
        close.setPadding(dp(act, 8), dp(act, 4), dp(act, 4), dp(act, 4));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        clp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        head.addView(close, clp);
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (ref[0] != null) ref[0].dismiss();
            }
        });
        panel.addView(head);

        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(act, 16), dp(act, 2), dp(act, 16), dp(act, 8));

        if (note != null && !note.isEmpty()) {
            TextView ntv = tv(act, note, 11, p.warn, false);
            ntv.setPadding(dp(act, 2), dp(act, 4), dp(act, 2), dp(act, 8));
            box.addView(ntv);
        }

        if (rels == null || rels.isEmpty()) {
            TextView none = tv(act, "没有可列出的版本", 13, p.sub, false);
            none.setPadding(dp(act, 2), dp(act, 16), 0, dp(act, 8));
            box.addView(none);
        }

        int shown = 0;
        for (final Gh.Release r : rels == null ? new ArrayList<Gh.Release>() : rels) {
            if (shown >= 10) break;
            TextView tag = tv(act, r.tag + (r.date.isEmpty() ? "" : "   " + r.date), 12, p.sub, true);
            tag.setPadding(0, dp(act, shown == 0 ? 4 : 14), 0, dp(act, 6));
            box.addView(tag);
            if (r.apks.isEmpty()) {
                TextView n = tv(act, "这个版本没有发布文件", 12, p.dim, false);
                n.setPadding(dp(act, 2), 0, 0, dp(act, 4));
                box.addView(n);
            }
            int shownAssets = 0;
            for (final Gh.Asset a : r.apks) {
                if (shownAssets >= 12) break;
                shownAssets++;
                LinearLayout row = new LinearLayout(act);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(act, 12), dp(act, 11), dp(act, 12), dp(act, 11));
                row.setBackground(Glass.make(act, p.accent, 0, 14, false));

                String badgeTxt = a.badge();
                TextView badge = tv(act, badgeTxt, 9, 0xFF0D1117, true);
                badge.setPadding(dp(act, 5), dp(act, 2), dp(act, 5), dp(act, 2));
                badge.setBackground(Glass.flat(0xCCFFFFFF, 0, 6, act.getResources().getDisplayMetrics().density));
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                blp.rightMargin = dp(act, 6);
                row.addView(badge, blp);

                TextView name = tv(act, a.name, 13, p.onAccent, false);
                name.setSingleLine(true);
                name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
                row.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                TextView size = tv(act, a.sizeText(), 11, p.onAccent, false);
                size.setPadding(dp(act, 8), 0, 0, 0);
                row.addView(size);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dp(act, 6);
                box.addView(row, lp);
                final String version = r.tag;
                row.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        if (ref[0] != null) ref[0].dismiss();
                        cb.onPick(a, version);
                    }
                });
            }
            if (r.apks.size() > 12) {
                TextView more = tv(act, "另有 " + (r.apks.size() - 12) + " 个文件", 10, p.dim, false);
                more.setPadding(dp(act, 4), dp(act, 2), 0, dp(act, 2));
                box.addView(more);
            }
            shown++;
        }

        ScrollView sv = new ScrollView(act);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(box, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        panel.addView(sv, slp);

        android.app.Dialog dlg = new android.app.Dialog(act);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dlg.setContentView(panel);
        dlg.setCanceledOnTouchOutside(true);
        ref[0] = dlg;
        dlg.show();
        Motion.dialogIn(dlg, panel);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int screenH = act.getResources().getDisplayMetrics().heightPixels;
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = (int) (act.getResources().getDisplayMetrics().widthPixels * 0.92f);
            lp.height = (int) Math.min(screenH * 0.72f, dp(act, 560));
            lp.gravity = Gravity.CENTER;
            w.setAttributes(lp);
        }
    }
}
