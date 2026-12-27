package cc.ghstore;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import java.io.File;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

/** Root 模块详情：布局和操作与项目详情页保持一致。 */
public class RootModuleDetailActivity extends Activity {
    /** 从下载记录等入口打开模块详情。 */
    public static void open(Activity act, RootModule m) {
        if (act == null || m == null) return;
        Intent i = new Intent(act, RootModuleDetailActivity.class);
        i.putExtra("source", m.source);
        i.putExtra("id", m.id);
        i.putExtra("name", m.name);
        i.putExtra("summary", m.summary);
        i.putExtra("author", m.author);
        i.putExtra("version", m.version);
        i.putExtra("versionCode", m.versionCode);
        i.putExtra("downloadUrl", m.downloadUrl);
        i.putExtra("sourceUrl", m.sourceUrl);
        i.putExtra("readmeUrl", m.readmeUrl);
        i.putExtra("detailUrl", m.detailUrl);
        i.putExtra("license", m.license);
        i.putExtra("metamodule", m.metamodule);
        i.putExtra("zygisk", m.zygisk);
        i.putExtra("verified", m.verified);
        i.putExtra("stars", m.stars);
        i.putExtra("iconUrl", m.iconUrl);
        act.startActivity(i);
    }

    Palette p;
    int TXT, SUB, DIM, ACC, ONACC, CARD, LINE, GOLD, OK, ERR;
    String source, id, name, summary, author, version, downloadUrl, sourceUrl, readmeUrl, detailUrl, license;
    boolean metamodule, zygisk, verified;
    long stars = -1;
    RootModule model;
    ImageView iconView;
    View iconFallback;
    MarkdownView readmeView;
    TextView readmeState, readmeTitle, readmeToggle;
    String origReadme = "", zhReadme = "";
    boolean showZh = true, translating = false;
    TextView sourceBtn, dlBtn, actionBtn, saveBtn, stateView;
    TextView favBtn;
    long dlId = -1;
    boolean downloading = false, ticking = false;
    File pendingSaveFile;
    boolean receiverOn = false;
    final android.content.BroadcastReceiver dlReceiver = new android.content.BroadcastReceiver() {
        public void onReceive(android.content.Context c, Intent intent) {
            if (DownloadManager.ACTION_DOWNLOAD_COMPLETE.equals(intent == null ? null : intent.getAction())) {
                refreshAfterDownload();
            }
        }
    };
    final Handler ui = new Handler(Looper.getMainLooper());

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    TextView tv(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s == null ? "" : s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    Drawable pill(int fill, int stroke) { return Glass.make(this, fill, stroke, 999, false); }
    Drawable round(int fill, int stroke) { return Glass.make(this, fill, stroke, 18, true); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent in = getIntent();
        if (in == null) { finish(); return; }
        source = in.getStringExtra("source");
        id = in.getStringExtra("id");
        name = in.getStringExtra("name");
        summary = in.getStringExtra("summary");
        author = in.getStringExtra("author");
        version = in.getStringExtra("version");
        downloadUrl = in.getStringExtra("downloadUrl");
        sourceUrl = in.getStringExtra("sourceUrl");
        readmeUrl = in.getStringExtra("readmeUrl");
        detailUrl = in.getStringExtra("detailUrl");
        license = in.getStringExtra("license");
        metamodule = in.getBooleanExtra("metamodule", false);
        zygisk = in.getBooleanExtra("zygisk", false);
        verified = in.getBooleanExtra("verified", false);
        stars = in.getLongExtra("stars", -1);
        if (source == null) source = "ShizuSU";
        if (id == null) id = "";
        if (name == null) name = id.isEmpty() ? "模块详情" : id;
        if (summary == null) summary = "";
        p = Palette.of(this);
        TXT = p.text; SUB = p.sub; DIM = p.dim; ACC = p.accent;
        ONACC = p.onAccent; CARD = p.card; LINE = p.line; GOLD = p.gold; OK = p.ok; ERR = p.err;
        model = new RootModule();
        model.source = source; model.id = id; model.name = name; model.summary = summary;
        model.author = author == null ? "" : author;
        model.version = version == null ? "" : version;
        model.downloadUrl = downloadUrl == null ? "" : downloadUrl;
        model.sourceUrl = sourceUrl == null ? "" : sourceUrl;
        model.readmeUrl = readmeUrl == null ? "" : readmeUrl;
        model.detailUrl = detailUrl == null ? "" : detailUrl;
        model.license = license == null ? "" : license;
        model.metamodule = metamodule; model.zygisk = zygisk; model.verified = verified;
        model.stars = stars;
        if (model.iconUrl.isEmpty()) model.iconUrl = RootModule.githubAvatar(model.sourceUrl);
        buildUi();
        File saved = ModuleDownload.savedFile(this, model);
        if (saved != null) showDone(saved);
        else {
            long id = ModuleDownload.savedId(this, model);
            if (id > 0) {
                dlId = id;
                Cursor cur = null;
                try {
                    DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                    cur = dm.query(new DownloadManager.Query().setFilterById(id));
                    if (cur != null && cur.moveToFirst()) {
                        int st = cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                        if (st == DownloadManager.STATUS_RUNNING || st == DownloadManager.STATUS_PAUSED
                                || st == DownloadManager.STATUS_PENDING) {
                            downloading = true;
                            dlBtn.setText("0%");
                            tick();
                        }
                    }
                } catch (Exception ignore) {
                } finally {
                    if (cur != null) cur.close();
                }
            }
        }
        loadDetail();
        registerDlReceiver();
    }

    void registerDlReceiver() {
        if (receiverOn) return;
        try {
            android.content.IntentFilter f = new android.content.IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
            if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(dlReceiver, f, Context.RECEIVER_EXPORTED);
            else registerReceiver(dlReceiver, f);
            receiverOn = true;
        } catch (Exception ignore) {}
    }

    void refreshAfterDownload() {
        File f = ModuleDownload.savedFile(this, model);
        if (f != null) {
            downloading = false; ticking = false;
            showDone(f);
        } else if (downloading) {
            tick();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        refreshAfterDownload();
        registerDlReceiver();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        try { if (receiverOn) unregisterReceiver(dlReceiver); } catch (Exception ignore) {}
        ui.removeCallbacksAndMessages(null);
    }

    View iconFor(RootModule m, int sizeDp) {
        int px = dp(sizeDp);
        FrameLayout wrap = new FrameLayout(this);
        wrap.setBackground(Glass.make(this, CARD, LINE, 8, false));
        wrap.setClipToOutline(true);
        TextView letter = tv(m.name == null || m.name.isEmpty() ? "M" : m.name.substring(0, 1),
                17, ACC, true);
        letter.setGravity(Gravity.CENTER);
        letter.setBackground(Glass.make(this, Glass.wash(ACC), LINE, 8, false));
        wrap.addView(letter, new FrameLayout.LayoutParams(px, px));
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(null);
        if (m.iconUrl != null && !m.iconUrl.isEmpty()) {
            ImageLoader.load(iv, m.iconUrl, px, px);
        }
        wrap.addView(iv, new FrameLayout.LayoutParams(px, px));
        iconView = iv;
        return wrap;
    }

    void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Glass.bg(this));
        root.setFitsSystemWindows(false);

        FrameLayout top = new FrameLayout(this);
        top.setBackgroundColor(0x00000000);
        top.setPadding(dp(12), dp(12), dp(12), dp(4));
        TextView back = tv("‹ 返回", 14, TXT, false);
        back.setPadding(dp(4), dp(4), dp(10), dp(4));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        top.addView(back, blp);

        TextView title = tv(name, 19, TXT, true);
        title.setGravity(Gravity.CENTER);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(70);
        tlp.rightMargin = dp(70);
        tlp.gravity = Gravity.CENTER;
        top.addView(title, tlp);

        ImageView open = new ImageView(this);
        open.setImageResource(R.drawable.ic_open_link);
        open.setColorFilter(ACC);
        open.setScaleType(ImageView.ScaleType.FIT_CENTER);
        open.setPadding(dp(10), dp(10), dp(10), dp(10));
        open.setBackground(null);
        PressFx.attach(open);
        open.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openSource(); }
        });
        FrameLayout.LayoutParams olp = new FrameLayout.LayoutParams(dp(42), dp(42));
        olp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        top.addView(open, olp);
        root.addView(top);

        TextView sub = tv(id + "  ·  " + source, 11, DIM, false);
        sub.setGravity(Gravity.CENTER);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        sub.setPadding(dp(16), 0, dp(16), dp(4));
        root.addView(sub);

        ScrollView sv = new NoScrollView(this);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(4), dp(14), dp(28));

        // 简介卡片：与项目详情页同结构
        LinearLayout intro = new LinearLayout(this);
        intro.setOrientation(LinearLayout.VERTICAL);
        intro.setPadding(dp(16), dp(14), dp(16), dp(15));
        intro.setBackground(round(CARD, LINE));
        intro.addView(tv("简介", 12, DIM, true));
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        View iv = iconFor(model, 40);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(40), dp(40));
        ilp.rightMargin = dp(8);
        nameRow.addView(iv, ilp);
        TextView nameView = tv(name, 17, ACC, true);
        nameView.setSingleLine(true);
        nameView.setEllipsize(TextUtils.TruncateAt.END);
        nameRow.addView(nameView, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams nrlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nrlp.topMargin = dp(8); nrlp.bottomMargin = dp(4);
        intro.addView(nameRow, nrlp);
        TextView desc = tv(summary.isEmpty() ? "（没有简介）" : summary, 13, TXT, false);
        desc.setPadding(0, dp(6), 0, 0);
        desc.setTextIsSelectable(true);
        intro.addView(desc);
        content.addView(intro, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // 统计 + 标签
        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.VERTICAL);
        stats.setPadding(dp(16), dp(13), dp(16), dp(13));
        stats.setBackground(round(CARD, LINE));
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stlp.topMargin = dp(12);
        stats.setLayoutParams(stlp);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(stat(stars >= 0 ? "★ " + stars : "★ —"),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(stat(version == null || version.isEmpty() ? "版本未知" : version),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(stat(source), new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        stats.addView(row);
        StringBuilder meta = new StringBuilder();
        if (author != null && !author.isEmpty()) meta.append("作者 ").append(author);
        if (license != null && !license.isEmpty()) {
            if (meta.length() > 0) meta.append("   ");
            meta.append("许可证 ").append(license);
        }
        if (meta.length() > 0) {
            TextView mt = tv(meta.toString(), 11, DIM, false);
            mt.setPadding(0, dp(8), 0, 0);
            stats.addView(mt);
        }
        LinearLayout tags = new LinearLayout(this);
        tags.setOrientation(LinearLayout.HORIZONTAL);
        tags.setPadding(0, dp(8), 0, 0);
        if (metamodule) addTag(tags, "元模块");
        if (zygisk) addTag(tags, "Zygisk");
        if (verified) addTag(tags, "已验证");
        if (tags.getChildCount() > 0) stats.addView(tags);
        content.addView(stats);

        // 操作行：下载 / 收藏
        LinearLayout ops = new LinearLayout(this);
        ops.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams olp2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        olp2.topMargin = dp(12); olp2.bottomMargin = dp(2);
        boolean isApk = "LSPosed".equals(source);
        dlBtn = tv("下载", 15, ONACC, true);
        dlBtn.setGravity(Gravity.CENTER);
        dlBtn.setSingleLine(true);
        dlBtn.setPadding(dp(12), dp(14), dp(12), dp(14));
        dlBtn.setBackground(pill(model.downloadUrl.isEmpty() ? DIM : ACC, 0));
        PressFx.attach(dlBtn);
        dlBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { onDownloadClick(); }
        });
        ops.addView(dlBtn, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        actionBtn = tv(isApk ? "安装" : "保存", 15, ONACC, true);
        actionBtn.setGravity(Gravity.CENTER);
        actionBtn.setSingleLine(true);
        actionBtn.setPadding(dp(12), dp(14), dp(12), dp(14));
        actionBtn.setBackground(pill(ACC, 0));
        actionBtn.setVisibility(View.GONE);
        PressFx.attach(actionBtn);
        actionBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                File f = ModuleDownload.savedFile(RootModuleDetailActivity.this, model);
                if (f == null) return;
                if (!ModuleDownload.validFile(RootModuleDetailActivity.this, model, f)) {
                    f.delete();
                    actionBtn.setVisibility(View.GONE);
                    saveBtn.setVisibility(View.GONE);
                    dlBtn.setText("下载");
                    stateView.setTextColor(ERR);
                    stateView.setText("安装包校验失败，请重新下载");
                    return;
                }
                if (f.getName().toLowerCase().endsWith(".apk")) UpdateChecker.installApk(RootModuleDetailActivity.this, f);
                else startSaveFile(f);
            }
        });
        LinearLayout.LayoutParams actlp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        actlp.leftMargin = dp(8);
        ops.addView(actionBtn, actlp);
        saveBtn = tv("保存", 15, ACC, true);
        saveBtn.setGravity(Gravity.CENTER);
        saveBtn.setSingleLine(true);
        saveBtn.setPadding(dp(12), dp(14), dp(12), dp(14));
        saveBtn.setBackground(pill(0, LINE));
        saveBtn.setVisibility(View.GONE);
        PressFx.attach(saveBtn);
        saveBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                File f = ModuleDownload.savedFile(RootModuleDetailActivity.this, model);
                if (f != null) startSaveFile(f);
            }
        });
        LinearLayout.LayoutParams savelp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        savelp.leftMargin = dp(8);
        ops.addView(saveBtn, savelp);
        boolean favNow = RootModule.isFavorite(this, model);
        favBtn = tv(favNow ? "★ 已收藏" : "☆ 收藏", 14, favNow ? GOLD : TXT, true);
        favBtn.setGravity(Gravity.CENTER);
        favBtn.setSingleLine(true);
        favBtn.setPadding(dp(12), dp(14), dp(12), dp(14));
        favBtn.setBackground(favNow ? pill(0x22E3B341, 0) : pill(CARD, LINE));
        PressFx.attach(favBtn);
        favBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean now = RootModule.toggleFavorite(RootModuleDetailActivity.this, model);
                styleFav(now);
                android.widget.Toast.makeText(RootModuleDetailActivity.this,
                        now ? "已收藏模块" : "已取消收藏", android.widget.Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams fvlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        fvlp.leftMargin = dp(8);
        ops.addView(favBtn, fvlp);
        content.addView(ops, olp2);
        stateView = tv("", 12, SUB, false);
        stateView.setPadding(dp(2), dp(2), dp(2), dp(8));
        stateView.setVisibility(View.GONE);
        content.addView(stateView);

        // README 卡片
        LinearLayout rb = new LinearLayout(this);
        rb.setOrientation(LinearLayout.VERTICAL);
        rb.setPadding(dp(16), dp(14), dp(16), dp(14));
        rb.setBackground(round(CARD, LINE));
        LinearLayout.LayoutParams rblp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rblp.topMargin = dp(12);
        rb.setLayoutParams(rblp);
        LinearLayout rh = new LinearLayout(this);
        rh.setOrientation(LinearLayout.HORIZONTAL);
        rh.setGravity(Gravity.CENTER_VERTICAL);
        readmeTitle = tv("README", 12, DIM, true);
        rh.addView(readmeTitle, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        readmeToggle = tv("AI 翻译", 11, ACC, false);
        readmeToggle.setPadding(dp(6), dp(2), dp(2), dp(2));
        readmeToggle.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { clickReadmeTranslate(); }
        });
        rh.addView(readmeToggle);
        rb.addView(rh);
        readmeState = tv("正在加载 README…", 12, DIM, false);
        readmeState.setPadding(0, dp(8), 0, 0);
        rb.addView(readmeState);
        readmeView = new MarkdownView(this);
        readmeView.setPadding(0, dp(8), 0, 0);
        readmeView.setVisibility(View.GONE);
        rb.addView(readmeView);
        content.addView(rb);

        sv.addView(content, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        Bars.full(this, root);
        Bars.applyIconFlags(this);
    }

    void addTag(LinearLayout row, String s) {
        TextView c = tv(s, 11, ACC, false);
        c.setPadding(dp(10), dp(5), dp(10), dp(5));
        c.setBackground(pill(CARD, LINE));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(6);
        row.addView(c, lp);
    }

    TextView stat(String s) {
        TextView t = tv(s, 12, TXT, true);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    void onDownloadClick() {
        if (downloading) {
            ModuleDownload.cancel(this, model);
            downloading = false; dlId = -1;
            dlBtn.setText("下载");
            stateView.setVisibility(View.VISIBLE);
            stateView.setTextColor(SUB);
            stateView.setText("已取消下载");
            return;
        }
        File old = ModuleDownload.savedFile(this, model);
        if (old != null) { showDone(old); return; }
        dlBtn.setText("准备中");
        stateView.setVisibility(View.VISIBLE);
        stateView.setTextColor(SUB);
        stateView.setText("准备下载…");
        ModuleDownload.start(this, model, new ModuleDownload.Cb() {
            public void onStart(long id, int channel) {
                dlId = id; downloading = true;
                dlBtn.setText("0%");
                stateView.setText("正在下载 " + ModuleDownload.fileName(model)
                        + "  ·  通道 " + Net.DL_NAMES[channel]);
                tick();
            }
            public void onErr(String msg) {
                dlBtn.setText("下载");
                stateView.setTextColor(ERR);
                stateView.setText("下载失败：" + msg);
            }
        });
    }

    void tick() {
        if (ticking) return;
        ticking = true;
        ui.post(new Runnable() {
            public void run() {
                if (!downloading || dlId <= 0) { ticking = false; return; }
                Cursor cur = null;
                try {
                    DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                    cur = dm.query(new DownloadManager.Query().setFilterById(dlId));
                    if (cur != null && cur.moveToFirst()) {
                        int st = cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                        long done = cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                        long total = cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                        if (st == DownloadManager.STATUS_SUCCESSFUL) {
                            downloading = false; ticking = false;
                            File f = ModuleDownload.savedFile(RootModuleDetailActivity.this, model);
                            if (f != null) showDone(f);
                            else { dlBtn.setText("下载"); stateView.setTextColor(ERR);
                                stateView.setText("安装包校验失败或文件不存在，请重新下载"); }
                            return;
                        } else if (st == DownloadManager.STATUS_FAILED) {
                            downloading = false; ticking = false;
                            Prefs.clearRootDl(RootModuleDetailActivity.this, RootModule.key(model));
                            dlBtn.setText("下载");
                            stateView.setTextColor(ERR);
                            stateView.setText("下载失败，再点一次重试");
                            return;
                        } else {
                            dlBtn.setText(total > 0
                                    ? Math.min(99, done * 100 / total) + "%"
                                    : "下载中");
                        }
                    }
                } catch (Exception ignore) {
                } finally {
                    if (cur != null) cur.close();
                }
                ui.postDelayed(this, DlProgress.POLL_MS);
            }
        });
    }

    void showDone(File f) {
        boolean apk = f.getName().toLowerCase().endsWith(".apk");
        dlBtn.setText("下载");
        actionBtn.setText(apk ? "安装" : "保存");
        actionBtn.setVisibility(View.VISIBLE);
        saveBtn.setVisibility(apk ? View.VISIBLE : View.GONE);
        stateView.setVisibility(View.VISIBLE);
        stateView.setTextColor(OK);
        stateView.setText("已下载 " + f.getName());
    }

    void startSaveFile(File f) {
        try {
            pendingSaveFile = f;
            FolderSave.pick(this, f, 7797);
        } catch (Exception e) {
            android.widget.Toast.makeText(this, "打开保存位置失败：" + e.getMessage(),
                    android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 7797) return;
        File src = pendingSaveFile;
        pendingSaveFile = null;
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            String msg = FolderSave.save(this, data, src);
            if (msg != null) android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            android.widget.Toast.makeText(this, "保存失败：" + e.getMessage(),
                    android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    void styleFav(boolean on) {
        if (favBtn == null) return;
        favBtn.setText(on ? "★ 已收藏" : "☆ 收藏");
        favBtn.setTextColor(on ? GOLD : TXT);
        favBtn.setBackground(on ? pill(0x22E3B341, 0) : pill(CARD, LINE));
    }

    void openSource() {
        String u = model.sourceUrl;
        if (u == null || u.isEmpty()) u = model.readmeUrl;
        if (u == null || u.isEmpty()) {
            android.widget.Toast.makeText(this, "没有可打开的源码地址", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u))); }
        catch (Exception ignore) {}
    }

    void clickReadmeTranslate() {
        if (origReadme == null || origReadme.trim().isEmpty()) {
            android.widget.Toast.makeText(this, "没有可翻译的 README",
                    android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        if (zhReadme != null && !zhReadme.isEmpty()) {
            showZh = !showZh;
            renderReadme();
            return;
        }
        translateReadme();
    }

    void translateReadme() {
        if (origReadme == null || origReadme.trim().isEmpty() || translating) return;
        translating = true;
        if (readmeToggle != null) readmeToggle.setText("翻译中…");
        Trans.zhMarkdown(this, origReadme, new Trans.Cb() {
            public void done(final String zh, final String err) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        translating = false;
                        if (zh != null && !zh.trim().isEmpty()) {
                            zhReadme = zh;
                            showZh = true;
                            renderReadme();
                        } else {
                            renderReadme();
                            android.widget.Toast.makeText(RootModuleDetailActivity.this,
                                    "翻译失败：" + (err == null ? "未知错误" : err),
                                    android.widget.Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        });
    }

    void renderReadme() {
        if (origReadme == null || origReadme.trim().isEmpty()) return;
        String r = showZh && zhReadme != null && !zhReadme.isEmpty() ? zhReadme : origReadme;
        readmeState.setVisibility(View.GONE);
        readmeView.setVisibility(View.VISIBLE);
        if (readmeView.getTag() == null || !r.equals(readmeView.getTag())) {
            readmeView.setTag(r);
            readmeView.render(r);
        }
        if (readmeToggle != null) {
            readmeToggle.setText(zhReadme != null && !zhReadme.isEmpty()
                    ? (showZh ? "原文" : "译文") : "AI 翻译");
        }
    }

    String fetchGithubReadme(String repoFull) {
        if (repoFull == null || repoFull.isEmpty()) return "";
        try { return Gh.readme(repoFull); } catch (Exception ignore) { return ""; }
    }

    void loadDetail() {
        new Thread(new Runnable() {
            public void run() {
                String text = "";
                String newSource = "";
                String newIcon = "";
                try {
                    if ("ShizuSU".equals(source) || "Magisk".equals(source)) {
                        JSONObject o = null;
                        if (detailUrl != null && !detailUrl.isEmpty()) {
                            try { o = new JSONObject(Net.publicGet(detailUrl)); } catch (Exception ignore) {}
                        }
                        if (o == null && id != null && !id.isEmpty()) {
                            try {
                                o = new JSONObject(Net.publicGet(
                                        "https://raw.githubusercontent.com/qianyumeng0228/ShizuSU-Modules/main/module/"
                                                + Uri.encode(id) + ".json"));
                            } catch (Exception ignore) {}
                        }
                        if (o != null) {
                            text = o.optString("readme", "");
                            if (text.trim().isEmpty()) text = o.optString("readmeHTML", "");
                            newSource = o.optString("sourceUrl", o.optString("homepageUrl", ""));
                            newIcon = RootModule.githubAvatar(newSource);
                            JSONObject rel = o.optJSONObject("latestRelease");
                            if (rel != null) {
                                String du = rel.optString("downloadUrl", "");
                                if (!du.isEmpty()) downloadUrl = du;
                            }
                        }
                        if (newSource != null && !newSource.isEmpty()) {
                            String ghRepo = RootModule.githubFull(newSource);
                            if (!ghRepo.isEmpty()) {
                                String ghText = fetchGithubReadme(ghRepo);
                                if (!ghText.trim().isEmpty()) text = ghText;
                            }
                        }
                    } else if ("LSPosed".equals(source)) {
                        // LSPosed 模块从 GitHub 源码仓库读取 README；无 sourceCode 时回退到 Xposed-Modules-Repo
                        String repoFull = RootModule.githubFull(sourceUrl);
                        if (repoFull.isEmpty() && id != null && !id.isEmpty()) {
                            repoFull = "Xposed-Modules-Repo/" + id;
                        }
                        text = fetchGithubReadme(repoFull);
                    } else if (readmeUrl != null && !readmeUrl.isEmpty()) {
                        text = Net.publicGet(readmeUrl);
                    }
                } catch (Exception ignore) {}
                final String out = text, ns = newSource, ni = newIcon;
                ui.post(new Runnable() {
                    public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        if (ns != null && !ns.isEmpty()) {
                            model.sourceUrl = ns;
                            if (model.iconUrl.isEmpty() && ni != null) model.iconUrl = ni;
                            if (!model.iconUrl.isEmpty() && iconView != null) {
                                ImageLoader.load(iconView, model.iconUrl, dp(40), dp(40));
                            }
                        }
                        if (downloadUrl != null && !downloadUrl.isEmpty()) {
                            model.downloadUrl = downloadUrl;
                        }
                        origReadme = out == null ? "" : out;
                        if (origReadme.trim().isEmpty()) {
                            readmeState.setVisibility(View.VISIBLE);
                            readmeState.setText("暂无 README 内容，可点击右上角外链查看上游项目。");
                        } else {
                            renderReadme();
                            if (Trans.aiOn(RootModuleDetailActivity.this)) {
                                translateReadme();
                            }
                        }
                    }
                });
            }
        }).start();
    }

    @Override
    public void onBackPressed() { finish(); }
}
