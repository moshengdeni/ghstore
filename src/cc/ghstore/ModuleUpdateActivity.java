package cc.ghstore;

import android.app.Activity;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.AssetManager;
import android.content.res.Resources;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 模块更新尝试页：检测已安装 LSPosed 模块与索引版本，支持逐个更新和 Root 批量更新。 */
public class ModuleUpdateActivity extends Activity {
    Palette p;
    int CARD, LINE, TXT, SUB, DIM, ACC, OK, ERR;
    final Handler ui = new Handler(Looper.getMainLooper());
    LinearLayout listBox;
    TextView summary, status;
    boolean scanning, busy;
    List<RootModule> updates = new ArrayList<RootModule>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = Palette.of(this);
        CARD = p.card; LINE = p.line; TXT = p.text; SUB = p.sub; DIM = p.dim;
        ACC = p.accent; OK = p.ok; ERR = p.err;
        buildUi();
        scan();
    }

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp < 11 ? 11 : sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    TextView btn(String s) {
        TextView t = tv(s, 12, ACC, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(12), dp(8), dp(12), dp(8));
        t.setBackground(Glass.make(this, CARD, LINE, 14, false));
        PressFx.attach(t);
        return t;
    }

    void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Glass.bg(this));
        root.setPadding(dp(16), dp(16), dp(16), dp(20));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = tv("‹", 28, TXT, false);
        back.setPadding(dp(4), 0, dp(10), 0);
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
        top.addView(back);
        top.addView(tv("模块更新", 21, TXT, true), new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView refresh = btn("重新检测");
        refresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (!busy) scan(); }
        });
        top.addView(refresh);
        root.addView(top);

        TextView tip = tv("检测已安装的 LSPosed / libxposed（含现代 API）模块与公开索引版本；批量更新需要 Root，失败时回退系统安装器。", 11, DIM, false);
        tip.setPadding(0, dp(5), 0, dp(10));
        root.addView(tip);

        LinearLayout summaryCard = new LinearLayout(this);
        summaryCard.setOrientation(LinearLayout.VERTICAL);
        summaryCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        summaryCard.setBackground(Glass.make(this, CARD, LINE, 18, true));
        summary = tv("正在检测…", 14, TXT, true);
        summaryCard.addView(summary);
        status = tv("", 12, SUB, false);
        status.setPadding(0, dp(5), 0, 0);
        summaryCard.addView(status);
        root.addView(summaryCard);

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        llp.topMargin = dp(10);
        root.addView(listBox, llp);

        ScrollView sv = new NoScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(root, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        setContentView(sv);
        Bars.full(this, sv);
    }

    /** 现代 libxposed 模块把标记放在 APK 的 META-INF/xposed/ 中，不再依赖 xposed_init。 */
    boolean hasModernMarker(String apkPath) {
        if (apkPath == null || apkPath.isEmpty()) return false;
        java.util.zip.ZipFile zf = null;
        try {
            zf = new java.util.zip.ZipFile(apkPath);
            java.util.Enumeration<? extends java.util.zip.ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                String name = en.nextElement().getName();
                if ("META-INF/xposed/java_init.list".equals(name)
                        || "META-INF/xposed/module.prop".equals(name)
                        || "META-INF/xposed/scope.list".equals(name)) return true;
            }
        } catch (Exception ignore) {
        } finally {
            if (zf != null) try { zf.close(); } catch (Exception ignore) {}
        }
        return false;
    }

    Map<String, PackageInfo> installedModules() {
        Map<String, PackageInfo> out = new HashMap<String, PackageInfo>();
        PackageManager pm = getPackageManager();
        List<PackageInfo> all = pm.getInstalledPackages(PackageManager.GET_META_DATA);
        for (PackageInfo pi : all) {
            if (pi.applicationInfo == null) continue;
            boolean x = false;
            ApplicationInfo ai = pi.applicationInfo;
            if (ai.metaData != null) {
                Object v = ai.metaData.get("xposedmodule");
                if (v != null && ("true".equalsIgnoreCase(String.valueOf(v)) || Boolean.TRUE.equals(v))) x = true;
            }
            if (!x) {
                try {
                    Resources res = pm.getResourcesForApplication(ai);
                    AssetManager am = res.getAssets();
                    InputStream in = am.open("xposed_init");
                    in.close();
                    x = true;
                } catch (Exception ignore) {}
            }
            if (!x) x = hasModernMarker(pi.applicationInfo.sourceDir);
            if (x) out.put(pi.packageName, pi);
        }
        return out;
    }

    static long code(String s) {
        try { return Long.parseLong(s == null ? "0" : s.trim()); } catch (Exception e) { return 0L; }
    }

    void scan() {
        if (scanning || busy) return;
        scanning = true;
        summary.setText("正在检测…");
        status.setText("");
        listBox.removeAllViews();
        new Thread(new Runnable() {
            public void run() {
                Map<String, PackageInfo> installed = installedModules();
                List<RootModule> index = RootModuleActivity.sharedFor(0);
                String err = null;
                try {
                    if (index == null) {
                        index = RootModule.parseLsposed(RootModuleActivity.fetchSource(0, false));
                        RootModuleActivity.SHARED_LSPOSED = index;
                    }
                } catch (Exception e) { err = e.getMessage() == null ? "索引加载失败" : e.getMessage(); }
                final Map<String, PackageInfo> inst = installed;
                final List<RootModule> idx = index;
                final String fe = err;
                ui.post(new Runnable() {
                    public void run() {
                        scanning = false;
                        if (isFinishing() || isDestroyed()) return;
                        paint(inst, idx, fe);
                    }
                });
            }
        }).start();
    }

    void paint(Map<String, PackageInfo> inst, List<RootModule> idx, String err) {
        updates.clear();
        summary.setText("已安装 LSPosed 模块 " + inst.size() + " 个");
        if (err != null) { status.setText("索引加载失败：" + err); return; }
        if (idx == null) { status.setText("暂无索引"); return; }
        for (RootModule m : idx) {
            PackageInfo pi = inst.get(m.id);
            if (pi == null) continue;
            long latest = code(m.versionCode), have = pi.versionCode & 0xFFFFFFFFL;
            if (latest > 0 && latest > have && m.downloadUrl != null && m.downloadUrl.endsWith(".apk")) {
                updates.add(m);
            }
        }
        status.setText(updates.isEmpty() ? "已安装模块暂未发现可更新版本" : "发现 " + updates.size() + " 个可更新 LSPosed 模块");
        listBox.removeAllViews();
        if (updates.isEmpty()) return;
        if (updates.size() > 1) {
            TextView all = btn("批量更新（需 Root）");
            all.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { startQueue(0, true); }
            });
            listBox.addView(all);
        }
        for (final RootModule m : updates) {
            PackageInfo pi = inst.get(m.id);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(12), dp(14), dp(12));
            card.setBackground(Glass.make(this, CARD, LINE, 15, false));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.topMargin = dp(8);
            card.setLayoutParams(clp);
            card.addView(tv(m.name + "  ·  " + m.id, 13, TXT, true));
            TextView ver = tv("已安装 " + (pi.versionName == null ? pi.versionCode : pi.versionName)
                    + " → 最新 " + (m.version == null ? m.versionCode : m.version), 12, SUB, false);
            ver.setPadding(0, dp(4), 0, dp(7));
            card.addView(ver);
            TextView go = btn("更新");
            go.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { startQueue(updates.indexOf(m), false); }
            });
            card.addView(go);
            listBox.addView(card);
        }
    }

    void startQueue(final int pos, final boolean batch) {
        if (busy) return;
        if (pos < 0 || pos >= updates.size()) return;
        busy = true;
        final RootModule m = updates.get(pos);
        status.setText("正在下载 " + m.name + "：" + (pos + 1) + " / " + updates.size());
        ModuleDownload.start(ModuleUpdateActivity.this, m, new ModuleDownload.Cb() {
            public void onStart(long id, int channel) {
                pollFile(m, pos, batch, 0);
            }
            public void onErr(String msg) {
                busy = false;
                status.setText("下载失败：" + msg);
            }
        });
    }

    void pollFile(final RootModule m, final int pos, final boolean batch, final int tries) {
        if (isFinishing() || isDestroyed()) return;
        File f = ModuleDownload.savedFile(ModuleUpdateActivity.this, m);
        if (f != null && ModuleDownload.validFile(ModuleUpdateActivity.this, m, f)) {
            installAndNext(m, f, pos, batch);
            return;
        }
        if (tries > 90) {
            busy = false;
            status.setText("下载超时：" + m.name);
            return;
        }
        ui.postDelayed(new Runnable() {
            public void run() { pollFile(m, pos, batch, tries + 1); }
        }, 700);
    }

    void installAndNext(final RootModule m, final File f, final int pos, final boolean batch) {
        status.setText("正在安装 " + m.name + "…");
        new Thread(new Runnable() {
            public void run() {
                final boolean ok = rootInstall(f);
                ui.post(new Runnable() {
                    public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        if (ok) {
                            status.setText("已安装：" + m.name);
                            if (batch) {
                                if (pos + 1 < updates.size()) startQueue(pos + 1, true);
                                else {
                                    busy = false;
                                    status.setText("批量更新完成（成功安装的模块已提交）");
                                    ui.postDelayed(new Runnable() { public void run() { scan(); } }, 800);
                                }
                            } else {
                                busy = false;
                                ui.postDelayed(new Runnable() { public void run() { scan(); } }, 800);
                            }
                        } else {
                            busy = false;
                            status.setText("需要 Root 静默安装，改为系统安装器：" + m.name);
                            UpdateChecker.installApk(ModuleUpdateActivity.this, f);
                        }
                    }
                });
            }
        }).start();
    }

    static String shQuote(String s) { return "'" + s.replace("'", "'\\''") + "'"; }

    boolean rootInstall(File apk) {
        Process proc = null;
        try {
            proc = Runtime.getRuntime().exec(new String[]{"su", "-c",
                    "pm install -r " + shQuote(apk.getAbsolutePath())});
            InputStream in = proc.getInputStream();
            byte[] buf = new byte[256];
            while (in.read(buf) > 0) { /* drain */ }
            in = proc.getErrorStream();
            while (in.read(buf) > 0) { /* drain */ }
            return proc.waitFor() == 0;
        } catch (Exception ignore) {
            return false;
        } finally {
            if (proc != null) proc.destroy();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ui.removeCallbacksAndMessages(null);
    }
}
