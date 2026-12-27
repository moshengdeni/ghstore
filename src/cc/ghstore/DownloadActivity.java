package cc.ghstore;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 下载管理：速率 / 预估剩余时间 / 通道选择 / 完成后自动安装。 */
public class DownloadActivity extends Activity implements Dock.Host {

    Palette p;
    int BG, CARD, LINE, TXT, SUB, ACC, OK, WARN, ERR, DIM, ONACC;
    String sig = "";

    LinearLayout root, listBox;
    DownloadManager dm;
    final Handler ui = new Handler(Looper.getMainLooper());
    int lastSign = -1;
    final Set<String> unzipping = new HashSet<String>();
    final Set<Long> autoInstalled = new HashSet<Long>();
    final Map<Long, long[]> speedHist = new HashMap<Long, long[]>();
    TextView autoChk, chanInfo;
    static final int REQ_SAVE = 7788;
    File pendingSaveFile;

    static class Item {
        long id = -1;
        String name = "";
        String repo = "";
        String version = "";
        String url = "";
        int status = -1;
        long done, total;
        long speed;
        long etaSec = -1;
        File file;
        RootModule module;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
        p = Palette.of(this);
        BG = p.bg;
        CARD = p.card;
        LINE = p.line;
        TXT = p.text;
        SUB = p.sub;
        ACC = p.accent;
        OK = p.ok;
        WARN = p.warn;
        ERR = p.err;
        DIM = p.dim;
        ONACC = p.onAccent;
        sig = Palette.sig(this);
        buildUi();
        reload();
    }

    public View content() {
        return root;
    }

    void playEnter() {
        if (Dock.isEmbedded(this)) { if (root != null) { root.animate().cancel(); root.setTranslationX(0f); root.setAlpha(1f); } return; }
        int d = Nav.pendingEnterDir;
        boolean full = Nav.pendingFullSlide;
        Nav.pendingEnterDir = 0;
        Nav.pendingFullSlide = false;
        if (root == null) return;
        if (!full || d == 0) {
            root.animate().cancel();
            root.setTranslationX(0f);
            root.setAlpha(1f);
            return;
        }
        float w = getResources().getDisplayMetrics().widthPixels;
        Nav.enter(root, d * w);
    }

    String chanLabel() {
        int ch = Prefs.dlChannel(this);
        return "通道：" + (ch < 0 ? "自动选最快" : Net.DL_NAMES[ch]) + "  ▾";
    }

    void updateChanLabel() {
        if (chanInfo == null) return;
        int ch = Prefs.dlChannel(this);
        chanInfo.setText(chanLabel());
        chanInfo.setTextColor(ch < 0 ? SUB : ACC);
        chanInfo.setTypeface(null, ch < 0 ? Typeface.NORMAL : Typeface.BOLD);
    }

    void showChannelDialog() {
        final android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(16), dp(16), dp(12));
        panel.setBackground(Glass.make(this, CARD, LINE, 20, true));

        TextView title = tv("下载通道", 16, TXT, true);
        title.setGravity(Gravity.CENTER);
        panel.addView(title);
        TextView tip = tv("自动模式会先测速选最快，手动指定则直接使用该通道", 11, SUB, false);
        tip.setGravity(Gravity.CENTER);
        tip.setPadding(0, dp(4), 0, dp(8));
        panel.addView(tip);

        final String[] labels = new String[Net.DL_NAMES.length + 1];
        labels[0] = "自动（选最快）";
        for (int i = 0; i < Net.DL_NAMES.length; i++) labels[i + 1] = Net.DL_NAMES[i];
        int cur = Prefs.dlChannel(this);
        int checked = cur < 0 ? 0 : cur + 1;
        for (int i = 0; i < labels.length; i++) {
            final int which = i;
            boolean on = which == checked;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(12), dp(14), dp(12));
            row.setBackground(Glass.make(this,
                    on ? ((ACC & 0x00FFFFFF) | 0x22000000) : CARD, on ? ACC : LINE, 14, false));
            row.addView(tv(labels[i], 14, on ? ACC : TXT, on),
                    new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(tv(on ? "●" : "○", 14, on ? ACC : DIM, false));
            PressFx.attach(row);
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Prefs.setDlChannel(DownloadActivity.this, which == 0 ? -1 : which - 1);
                    updateChanLabel();
                    d.dismiss();
                }
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = dp(6);
            panel.addView(row, rlp);
        }

        TextView cancel = tv("取消", 13, SUB, false);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(0, dp(12), 0, dp(2));
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                d.dismiss();
            }
        });
        panel.addView(cancel);

        ScrollView sv = new NoScrollView(this);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.addView(panel, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        d.setContentView(sv);
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.88f);
            w.setLayout(width, android.view.WindowManager.LayoutParams.WRAP_CONTENT);
        }
        d.show();
    }

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    Drawable round(int fill, int stroke, float r) {
        return Glass.make(this, fill, stroke, r, true);
    }

    Drawable round(int fill, int stroke, int r) {
        return Glass.make(this, fill, stroke, r, false);
    }

    Drawable pill(int fill, int stroke) {
        return Glass.make(this, fill, stroke, 20, false);
    }

    TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp < 12 ? 12 : sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Dock.isEmbedded(this) ? null : Glass.bg(this));
        root.setFitsSystemWindows(false);

        FrameLayout top = new FrameLayout(this);
        top.setPadding(dp(16), dp(14), dp(16), dp(6));

        TextView title = tv("下载", 19, TXT, true);
        title.setGravity(Gravity.START);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        tlp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        top.addView(title, tlp);
        root.addView(top);

        // 选项条：下载通道 + 自动安装，两个等宽圆角按钮
        LinearLayout optRow = new LinearLayout(this);
        optRow.setOrientation(LinearLayout.HORIZONTAL);
        optRow.setGravity(Gravity.CENTER_VERTICAL);
        optRow.setPadding(dp(16), dp(6), dp(16), dp(4));

        chanInfo = tv(chanLabel(), 12, SUB, false);
        chanInfo.setGravity(Gravity.CENTER);
        chanInfo.setSingleLine(true);
        chanInfo.setEllipsize(TextUtils.TruncateAt.END);
        chanInfo.setPadding(dp(10), dp(10), dp(10), dp(10));
        chanInfo.setBackground(round(CARD, LINE, 22));
        PressFx.attach(chanInfo);
        chanInfo.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showChannelDialog();
            }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        clp.rightMargin = dp(8);
        optRow.addView(chanInfo, clp);

        boolean ai = Prefs.autoInstall(this);
        autoChk = tv(ai ? "自动安装：开" : "自动安装：关", 12, ai ? ACC : SUB, ai);
        autoChk.setGravity(Gravity.CENTER);
        autoChk.setSingleLine(true);
        autoChk.setPadding(dp(10), dp(10), dp(10), dp(10));
        autoChk.setBackground(round(CARD, LINE, 22));
        PressFx.attach(autoChk);
        autoChk.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean now = !Prefs.autoInstall(DownloadActivity.this);
                Prefs.setAutoInstall(DownloadActivity.this, now);
                autoChk.setText(now ? "自动安装：开" : "自动安装：关");
                autoChk.setTextColor(now ? ACC : SUB);
                autoChk.setTypeface(null, now ? Typeface.BOLD : Typeface.NORMAL);
                toast(now ? "下载完成后自动安装 APK" : "已关闭自动安装");
            }
        });
        optRow.addView(autoChk, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(optRow);
        updateChanLabel();

        ScrollView sv = new NoScrollView(this);
        sv.setFillViewport(true);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(16), dp(4), dp(16), dp(104));
        sv.addView(listBox, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        FrameLayout contentWrap = new FrameLayout(this);
        contentWrap.addView(sv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        root.addView(contentWrap, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        FrameLayout shell = new FrameLayout(this);
        shell.setBackgroundColor(0x00000000);
        shell.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        if (!Dock.isEmbedded(this)) Dock.overlay(shell, this, Dock.DOWNLOAD);
        setContentView(shell);
        if (Dock.isEmbedded(this)) Bars.embedded(this); else Bars.full(this, root);
    }

    // ------------------------------------------------------------ 数据

    List<Item> collect() {
        List<Item> out = new ArrayList<Item>();
        Cursor c = null;
        try {
            c = dm.query(new DownloadManager.Query());
            if (c != null) {
                while (c.moveToNext()) {
                    Item it = new Item();
                    it.id = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID));
                    it.status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                    it.name = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE));
                    it.done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                    it.total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                    if (it.total <= 0) it.total = Prefs.dlSize(this, it.id);
                    it.url = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_URI));
                    String repo = Prefs.dlRepo(this, it.id);
                    it.repo = repo == null ? "" : repo;
                    String mj = Prefs.dlModule(this, it.id);
                    if (mj != null && !mj.isEmpty()) {
                        try { it.module = RootModule.fromJson(new org.json.JSONObject(mj)); } catch (Exception ignore) {}
                    }
                    String lu = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI));
                    if (lu != null && lu.startsWith("file://")) {
                        File local = new File(Uri.parse(lu).getPath());
                        if (local.exists()) it.file = local;
                    }
                    if (it.file == null || !it.file.exists()) {
                        String p2 = Prefs.dlPath(this, it.id);
                        if (p2 != null) it.file = new File(p2);
                    }
                    if ((it.file == null || !it.file.exists()) && it.name != null) {
                        File guess = new File(new File(getExternalFilesDir(null), "apk"), Prefs.safe(it.name));
                        if (guess.exists()) it.file = guess;
                    }
                    if (it.name != null && !it.name.toLowerCase().endsWith(".apk")
                            && !it.name.toLowerCase().endsWith(".zip")
                            && it.file != null && it.file.getName().toLowerCase().endsWith(".apk")) {
                        it.name = it.file.getName();
                    }
                    if (it.name == null || it.name.isEmpty()) {
                        it.name = it.file != null ? it.file.getName() : "未命名";
                    }
                    out.add(it);
                }
            }
        } catch (Exception ignore) {
        } finally {
            if (c != null) c.close();
        }

        File dir = new File(getExternalFilesDir(null), "apk");
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (!f.isFile()) continue;
                boolean known = false;
                for (Item it : out) {
                    if (it.file != null && it.file.getAbsolutePath().equals(f.getAbsolutePath())) {
                        known = true;
                        break;
                    }
                }
                if (known) continue;
                Item it = new Item();
                it.name = f.getName();
                it.file = f;
                it.status = DownloadManager.STATUS_SUCCESSFUL;
                out.add(it);
            }
        }

        Collections.sort(out, new Comparator<Item>() {
            public int compare(Item a, Item b) {
                return rank(a) - rank(b);
            }
        });
        return out;
    }

    int rank(Item it) {
        if (it.status == DownloadManager.STATUS_RUNNING || it.status == DownloadManager.STATUS_PENDING
                || it.status == DownloadManager.STATUS_PAUSED) return 0;
        if (it.status == DownloadManager.STATUS_FAILED) return 1;
        return 2;
    }

    int signature(List<Item> items) {
        int s = unzipping.size();
        for (Item it : items) {
            int pct = it.total > 0 ? (int) (it.done * 100 / it.total) : 0;
            s = s * 31 + it.status * 7 + pct + it.name.hashCode();
        }
        return s;
    }

    void reload() {
        List<Item> items = collect();
        for (Item it : items) computeSpeed(it);
        int sig = signature(items);
        if (sig != lastSign) {
            lastSign = sig;
            render(items);
        }
        autoInstall(items);
        scheduleNext(items);
    }

    void computeSpeed(Item it) {
        boolean active = rank(it) == 0;
        long now = System.currentTimeMillis();
        long[] prev = speedHist.get(it.id);
        if (!active) {
            it.speed = 0;
            speedHist.remove(it.id);
            return;
        }
        if (prev != null && now > prev[1] && it.done >= prev[0]) {
            long dt = Math.max(1, now - prev[1]);
            double inst = (it.done - prev[0]) * 1000.0 / dt;
            double sm = prev[2] > 0 ? (prev[2] * 0.75 + inst * 0.25) : inst;
            it.speed = Math.max(0, (long) sm);
            if (it.total > 0 && it.speed > 0) {
                long eta = (it.total - it.done) / it.speed;
                it.etaSec = it.etaSec >= 0 ? (it.etaSec * 3 + eta) / 4 : eta;
            }
        }
        speedHist.put(it.id, new long[]{it.done, now, it.speed});
    }

    void autoInstall(List<Item> items) {
        if (!Prefs.autoInstall(this)) return;
        for (final Item it : items) {
            if (rank(it) != 2) continue;
            if (it.id <= 0 || it.file == null || !it.file.exists()) continue;
            if (!it.file.getName().toLowerCase().endsWith(".apk")) continue;
            if (autoInstalled.contains(it.id)) continue;
            autoInstalled.add(it.id);
            if (it.file.exists()) install(it.file);
        }
    }

    void scheduleNext(List<Item> items) {
        boolean hasActive = false;
        for (Item it : items) if (rank(it) == 0) hasActive = true;
        if (hasActive) {
            ui.postDelayed(new Runnable() {
                public void run() {
                    reload();
                }
            }, 800);
        }
    }

    // ------------------------------------------------------------ 渲染

    void render(List<Item> items) {
        listBox.removeAllViews();
        if (items.isEmpty()) {
            LinearLayout empty = new LinearLayout(this);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(80), 0, 0);
            TextView ic = tv("↓", 40, LINE, true);
            ic.setGravity(Gravity.CENTER);
            empty.addView(ic);
            TextView t = tv("还没有下载任务", 14, SUB, false);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(10), 0, 0);
            empty.addView(t);
            TextView h = tv("在首页点「下载」选个版本试试", 11, DIM, false);
            h.setGravity(Gravity.CENTER);
            h.setPadding(0, dp(6), 0, 0);
            empty.addView(h);
            listBox.addView(empty);
            return;
        }

        int active = 0, done = 0, failed = 0;
        for (Item it : items) {
            if (rank(it) == 0) active++;
            else if (rank(it) == 1) failed++;
            else done++;
        }

        if (active > 0) {
            groupTitle("下载中  " + active, "全部取消", new Runnable() {
                public void run() {
                    cancelAllActive();
                }
            });
            for (Item it : items) if (rank(it) == 0) addRow(it);
        }
        if (failed > 0) {
            groupTitle("失败  " + failed, null, null);
            for (Item it : items) if (rank(it) == 1) addRow(it);
        }
        if (done > 0) {
            groupTitle("已完成  " + done, "全部删除", new Runnable() {
                public void run() {
                    deleteAllDone();
                }
            });
            for (Item it : items) if (rank(it) == 2) addRow(it);
        }
    }

    void groupTitle(String s, String action, final Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(12), dp(4), dp(8));
        TextView t = tv(s, 11, DIM, true);
        row.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (action != null) {
            TextView b = tv(action, 12, SUB, false);
            b.setPadding(dp(12), dp(5), dp(12), dp(5));
            b.setBackground(pill(CARD, LINE));
            PressFx.attach(b);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    onClick.run();
                }
            });
            row.addView(b);
        }
        listBox.addView(row);
    }

    void cancelAllActive() {
        java.util.List<Item> items = collect();
        for (Item it : items) {
            if (rank(it) == 0) {
                try {
                    if (it.id > 0) dm.remove(it.id);
                } catch (Exception ignore) {
                }
                if (it.file != null) it.file.delete();
            }
        }
        toast("已取消全部下载");
        lastSign = -1;
        reload();
    }

    void deleteAllDone() {
        java.util.List<Item> items = collect();
        for (Item it : items) {
            if (rank(it) == 2) {
                try {
                    if (it.id > 0) dm.remove(it.id);
                } catch (Exception ignore) {
                }
                if (it.file != null) it.file.delete();
            }
        }
        toast("已删除全部已下载文件");
        lastSign = -1;
        reload();
    }

    void addRow(final Item it) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        card.setBackground(round(CARD, LINE, 18));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.bottomMargin = dp(12);
        listBox.addView(card, clp);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        TextView name = tv(it.name, 13, TXT, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        head.addView(name, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        boolean active = rank(it) == 0;
        boolean failedRow = rank(it) == 1;
        boolean zip = isZip(it.name);
        File innerApk = zip ? unzippedApk(it) : null;
        boolean unz = zip && innerApk == null && (it.file != null || it.name != null)
                && isUnzippedItem(it);
        boolean busy = it.file != null && unzipping.contains(it.file.getName());

        boolean apk = it.name.toLowerCase().endsWith(".apk");
        String label;
        if (active) label = "取消";
        else if (failedRow) label = "重试";
        else if (busy) label = "解压中";
        else if (zip && innerApk != null) label = "安装";
        else if (unz) label = "打开";
        else if (zip) label = "解压";
        else if (apk) label = "安装";
        else label = "打开";

        TextView act = tv(label, 12, (label.equals("取消") || label.equals("打开")) ? SUB : ACC,
                !label.equals("取消") && !label.equals("打开"));
        act.setPadding(dp(14), dp(8), dp(14), dp(8));
        act.setBackground(round(active || label.equals("打开") ? 0x00000000
                : Glass.wash(ACC), (active || label.equals("打开")) ? LINE : 0, 11));
        head.addView(act);
        if (!active && it.file != null && it.file.exists() && it.file.length() > 0) {
            TextView saveBtn = tv("保存", 12, SUB, false);
            saveBtn.setPadding(dp(12), dp(8), dp(12), dp(8));
            saveBtn.setBackground(round(0x00000000, LINE, 11));
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            slp.leftMargin = dp(6);
            head.addView(saveBtn, slp);
            PressFx.attach(saveBtn);
            saveBtn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    saveToDownloads(it);
                }
            });
        }
        if (!active) {
            TextView delBtn = tv("删除", 12, SUB, false);
            delBtn.setPadding(dp(12), dp(8), dp(12), dp(8));
            delBtn.setBackground(round(0x00000000, LINE, 11));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            dlp.leftMargin = dp(6);
            head.addView(delBtn, dlp);
            PressFx.attach(delBtn);
            delBtn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    delete(it);
                }
            });
        }
        card.addView(head);

        long shownSize;
        if (!active && !failedRow && it.file != null && it.file.exists()) {
            shownSize = it.file.length();
        } else {
            shownSize = it.total > 0 ? it.total : (it.file != null ? it.file.length() : 0);
        }
        String sub = (it.repo.isEmpty() ? "" : it.repo)
                + (it.version.isEmpty() ? "" : "  " + it.version)
                + (shownSize > 0 ? "  " + size(shownSize) : (active ? "  大小计算中" : ""));
        if (zip && (innerApk != null || unz)) sub = sub + "  已解压";
        TextView subTv = tv(sub.isEmpty() ? "本地文件" : sub, 12, SUB, false);
        subTv.setFontFeatureSettings("tnum");
        subTv.setSingleLine(true);
        subTv.setEllipsize(TextUtils.TruncateAt.END);
        subTv.setPadding(0, dp(4), 0, 0);
        card.addView(subTv);

        if (active) {
            if (it.total > 0) {
                int pct = (int) (it.done * 100 / it.total);
                if (pct > 99) pct = 99;
                ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                pb.setMax(100);
                pb.setProgress(pct);
                pb.setProgressTintList(android.content.res.ColorStateList.valueOf(ACC));
                pb.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(LINE));
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(6));
                plp.topMargin = dp(9);
                card.addView(pb, plp);
                String sp = it.speed > 0 ? formatSpeed(it.speed) : "0 KB/s";
                String eta = it.etaSec >= 0 ? ("  剩余 " + formatEta(it.etaSec)) : "  剩余 计算中";
                String sizeTxt = "  " + size(it.done) + " / " + size(it.total);
                TextView row = tv(pct + "%" + sizeTxt + "  " + sp + eta, 12, SUB, false);
                row.setFontFeatureSettings("tnum");
                row.setPadding(0, dp(5), 0, 0);
                card.addView(row);
            } else {
                // 有些下载在拿到响应头之前还不知道总大小，先显示连续进度动画。
                ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                pb.setIndeterminate(true);
                try { pb.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(ACC)); } catch (Exception ignore) {}
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(6));
                plp.topMargin = dp(9);
                card.addView(pb, plp);
                TextView row = tv("下载中 · 正在获取文件大小", 12, SUB, false);
                row.setPadding(0, dp(5), 0, 0);
                card.addView(row);
            }
        } else if (failedRow) {
            TextView f = tv("下载失败，点重试再次自动选最快通道", 10, ERR, false);
            f.setPadding(0, dp(6), 0, 0);
            card.addView(f);
        }

        final File target = innerApk != null ? innerApk : it.file;
        // 点击卡片：进入对应项目详情（没有仓库信息时才退回原来的“打开/安装文件”行为）
        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (it.module != null && it.module.id != null && !it.module.id.isEmpty()) {
                    RootModuleDetailActivity.open(DownloadActivity.this, it.module);
                    overridePendingTransition(0, 0);
                    return;
                }
                String repo = it.repo == null ? "" : it.repo.trim();
                if (repo.indexOf('/') > 0) {
                    Nav.enterForward = true;
                    Nav.pendingEnterDir = 1;
                    Intent di = new Intent(DownloadActivity.this, DetailActivity.class);
                    di.putExtra("repo", repo);
                    startActivity(di);
                    overridePendingTransition(0, 0);
                    return;
                }
                if (!active) {
                    if (target != null && target.exists()) {
                        if (target.getName().toLowerCase().endsWith(".apk")) install(target);
                        else FileOpen.openOrShare(DownloadActivity.this, target);
                    } else if (isZip(it.name) && it.file != null) doUnzip(it);
                    else toast("文件不存在，删除后重新下载");
                }
            }
        });

        act.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int r = rank(it);
                if (r == 0) {
                    cancel(it);
                } else if (r == 1) {
                    retry(it);
                } else if (isZip(it.name)) {
                    if (innerApk != null && innerApk.exists()) install(innerApk);
                    else if (unz) openDir(it);
                    else doUnzip(it);
                } else if (it.file != null && it.file.exists()) {
                    if (it.name.toLowerCase().endsWith(".apk")) install(it.file);
                    else FileOpen.openOrShare(DownloadActivity.this, it.file);
                } else {
                    toast("文件不存在");
                }
            }
        });
    }

    String formatSpeed(long bytesPerSec) {
        double kb = bytesPerSec / 1024.0;
        if (kb < 1024) return String.format("%.0f KB/s", kb);
        return String.format("%.1f MB/s", kb / 1024.0);
    }

    String formatEta(long sec) {
        if (sec < 60) return sec + " 秒";
        if (sec < 3600) return (sec / 60) + " 分 " + (sec % 60) + " 秒";
        return (sec / 3600) + " 小时 " + ((sec % 3600) / 60) + " 分";
    }

    boolean isZip(String name) {
        String n = name.toLowerCase();
        return n.endsWith(".zip") || n.endsWith(".xapk") || n.endsWith(".apks");
    }

    File zipDir(Item it) {
        if (it.file != null) {
            File d = Unzip.targetDir(this, it.file.getName());
            if (d.exists()) return d;
        }
        if (it.name != null && !it.name.isEmpty()) {
            File d2 = Unzip.targetDir(this, Prefs.safe(it.name));
            if (d2.exists()) return d2;
        }
        return null;
    }

    File unzippedApk(Item it) {
        File dir = zipDir(it);
        File f = dir == null ? null : Unzip.findApk(dir, 0);
        return (f != null && f.exists()) ? f : null;
    }

    boolean isUnzippedItem(Item it) {
        if (it.file != null && Unzip.isUnzipped(this, it.file.getName())) return true;
        return it.name != null && Unzip.isUnzipped(this, Prefs.safe(it.name));
    }

    void openDir(Item it) {
        if (it.file == null) return;
        File dir = Unzip.targetDir(this, it.file.getName());
        List<File> fs = Unzip.topFiles(dir, 5);
        StringBuilder sb = new StringBuilder("已解压到 " + dir.getAbsolutePath());
        if (!fs.isEmpty()) {
            sb.append("\n");
            for (File f : fs) sb.append("  ").append(f.getName()).append("\n");
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("解压内容")
                .setMessage(sb.toString().trim())
                .setPositiveButton("知道了", null)
                .show();
    }

    void doUnzip(final Item it) {
        if (it.file == null || !it.file.exists()) {
            toast("文件不存在");
            return;
        }
        final String key = it.file.getName();
        if (!unzipping.add(key)) return;
        lastSign = -1;
        reload();
        Unzip.runAsync(this, it.file, new Unzip.Cb() {
            public void done(File dir, int files, File apk) {
                unzipping.remove(key);
                toast("解压完成，共 " + files + " 个文件");
                lastSign = -1;
                reload();
                if (apk != null) install(apk);
            }

            public void fail(String msg) {
                unzipping.remove(key);
                toast("解压失败：" + msg);
                lastSign = -1;
                reload();
            }
        });
    }

    String size(long b) {
        if (b <= 0) return "";
        double kb = b / 1024.0;
        if (kb < 1024) return String.format("%.0f KB", kb);
        return String.format("%.1f MB", kb / 1024.0);
    }

    // ------------------------------------------------------------ 操作

    void cancel(Item it) {
        try {
            if (it.id > 0) dm.remove(it.id);
        } catch (Exception ignore) {
        }
        if (it.file != null) it.file.delete();
        toast("已取消");
        lastSign = -1;
        reload();
    }

    void delete(Item it) {
        try {
            if (it.id > 0) dm.remove(it.id);
        } catch (Exception ignore) {
        }
        if (it.file != null && it.file.delete()) toast("已删除文件");
        else toast("已移出列表");
        lastSign = -1;
        reload();
    }

    void retry(Item it) {
        if (it.url == null || it.url.isEmpty()) {
            toast("没有可重试的地址，请回首页重新下载");
            return;
        }
        try {
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(it.url));
            req.setTitle(it.name);
            try {
                req.setMimeType(FileOpen.mime(new File(it.name)));
            } catch (Exception ignore) {
            }
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            boolean rootModule = it.repo != null && it.repo.startsWith("Root 模块");
            req.setDestinationInExternalFilesDir(this, rootModule ? "root_modules" : "apk", it.name);
            req.addRequestHeader("User-Agent", Net.ua);
            if (Build.VERSION.SDK_INT >= 24) req.setAllowedOverMetered(true);
            long id = dm.enqueue(req);
            if (it.repo != null && !it.repo.isEmpty()) {
                Prefs.putDownload(this, id, it.name, it.repo,
                        new File(getExternalFilesDir(rootModule ? "root_modules" : null),
                                (rootModule ? "" : "apk/") + it.name).getAbsolutePath(), it.version);
                StatsClient.reportDownload(this, it.repo);
            }
            toast("已重新下载");
            lastSign = -1;
            reload();
        } catch (Exception e) {
            toast("重试失败：" + e.getMessage());
        }
    }

    void saveToDownloads(final Item it) {
        if (it == null || it.file == null || !it.file.exists() || it.file.length() == 0) {
            toast("文件还没下载完成");
            return;
        }
        try {
            pendingSaveFile = it.file;
            FolderSave.pick(this, it.file, REQ_SAVE);
        } catch (Exception e) {
            toast("打开保存位置失败：" + e.getMessage());
        }
    }

    @Override
    public void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_SAVE) return;
        File src = pendingSaveFile;
        pendingSaveFile = null;
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            String msg = FolderSave.save(this, data, src);
            if (msg != null) toast(msg);
        } catch (Exception e) {
            toast("保存失败：" + e.getMessage());
        }
    }

    void install(File f) {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            toast("请允许安装未知来源应用");
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception ignore) {
            }
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(Prefs.uriFor(this, f), "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            toast("无法打开安装器：" + e.getMessage());
        }
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!sig.equals(Palette.sig(this))) {
            recreate();
            return;
        }
        lastSign = -1;
        reload();
        playEnter();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ui.removeCallbacksAndMessages(null);
    }

    boolean leaving = false;

    public void finish() {
        View c = content();
        if (leaving || c == null || c.getWidth() == 0) {
            doFinish();
            return;
        }
        leaving = true;
        int ret = Nav.enterForward ? -1 : 1;
        Nav.pendingEnterDir = 0;
        float w = c.getWidth();
        c.animate().translationX(-ret * w).setDuration(Nav.EXIT_MS)
                .setInterpolator(Nav.EASE).withEndAction(new Runnable() {
            public void run() {
                doFinish();
            }
        }).start();
    }

    void doFinish() {
        super.finish();
        overridePendingTransition(0, 0);
    }
}
