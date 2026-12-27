package cc.ghstore;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/** 页面背景二级菜单：只保留常用页面，卡片预览 + 自定义选择弹窗。 */
public class BackgroundSettingsActivity extends Activity {
    LinearLayout root, box;
    Palette p;
    String pendingKey = "";
    static final int REQ_IMAGE = 7911;

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = Palette.of(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Glass.bg(this));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(14), dp(16), dp(0));
        TextView back = tv("‹ 返回", 15, p.text, false);
        back.setPadding(dp(4), dp(6), dp(12), dp(6));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        top.addView(back);
        TextView title = tv("页面背景", 20, p.text, true);
        top.addView(title);
        root.addView(top);

        TextView note = tv("主页背景应用于除详情页外的所有页面 · 可调透明度", 12, p.sub, false);
        note.setPadding(dp(18), dp(6), dp(18), dp(12));
        root.addView(note);

        ScrollView sv = new NoScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), 0, dp(16), dp(32));
        sv.addView(box, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        Bars.full(this, root);
        buildRows();
    }

    void buildRows() {
        box.removeAllViews();
        addSection("背景分组", 0, Bg.PAGE_KEYS.length);
        TextView footer = tv("背景只保存在本机，不会上传；切换页面或重启后保留。", 11, p.dim, false);
        footer.setPadding(dp(4), dp(16), dp(4), 0);
        box.addView(footer);
    }

    void addSection(String title, int from, int to) {
        TextView head = tv(title, 12, p.dim, true);
        head.setPadding(dp(4), dp(14), 0, dp(8));
        box.addView(head);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Glass.make(this, p.card, p.line, 18, true));
        for (int i = from; i < to; i++) {
            if (i > from) card.addView(divider());
            addPageRow(card, Bg.PAGE_KEYS[i], Bg.PAGE_LABELS[i]);
        }
        box.addView(card);
    }

    View divider() {
        View v = new View(this);
        v.setBackgroundColor(p.line);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.leftMargin = dp(72); lp.rightMargin = dp(14);
        v.setLayoutParams(lp);
        return v;
    }

    void addPageRow(LinearLayout card, final String key, final String label) {
        final boolean set = !Prefs.bgUri(this, key).isEmpty();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(11), dp(14), dp(11));
        row.setBackground(Glass.make(this, 0, 0, 18, false));
        PressFx.attach(row);
        ImageView preview = preview(key, 46, 58);
        row.addView(preview);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(12);
        TextView name = tv(label, 14, p.text, true);
        texts.addView(name);
        TextView state = tv(set ? "已设置 · 透明度 " + Prefs.bgTransparency(this, key) + "%" : "跟随当前主题背景",
                11, set ? p.accent : p.dim, false);
        state.setPadding(0, dp(4), 0, 0);
        texts.addView(state);
        row.addView(texts, tlp);
        TextView action = tv(set ? "更换" : "设置", 12, p.accent, true);
        action.setPadding(dp(10), dp(4), 0, dp(4));
        row.addView(action);
        row.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showPageDialog(key, label); }
        });
        card.addView(row);
    }

    ImageView preview(String key, int w, int h) {
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(Glass.make(this, p.chip, p.line, 10, false));
        iv.setClipToOutline(true);
        iv.setOutlineProvider(new ViewOutlineProvider() {
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(10));
            }
        });
        String uri = Prefs.bgUri(this, key);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(w), dp(h)));
        if (!uri.isEmpty()) {
            Bitmap bmp = Bg.load(this, uri);
            if (bmp != null) {
                iv.setImageBitmap(bmp);
                iv.setAlpha(1f - Prefs.bgTransparency(this, key) / 100f);
            }
        }
        return iv;
    }

    void showPageDialog(final String key, final String label) {
        final boolean set = !Prefs.bgUri(this, key).isEmpty();
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(16), dp(18), dp(12));
        panel.setBackground(Glass.make(this, p.card, p.line, 22, true));
        panel.setClickable(true);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = tv(label + " · 背景", 17, p.text, true);
        head.addView(title, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = tv("✕", 15, p.sub, false);
        close.setPadding(dp(8), dp(4), dp(2), dp(4));
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { d.dismiss(); }
        });
        head.addView(close);
        panel.addView(head);

        ImageView big = preview(key, 140, 112);
        big.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(112)));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(112));
        blp.topMargin = dp(12);
        panel.addView(big, blp);

        TextView choose = button("选择本地图片", p.accent, p.onAccent, true);
        choose.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                d.dismiss();
                pickImage(key);
            }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(12);
        panel.addView(choose, clp);

        final TextView transTitle = tv("透明度  " + Prefs.bgTransparency(this, key) + "%", 12, p.sub, false);
        transTitle.setPadding(0, dp(12), 0, dp(2));
        panel.addView(transTitle);
        final TextView transHint = tv("0% 不透明 · 100% 完全透明", 10, p.dim, false);
        transHint.setPadding(0, 0, 0, dp(4));
        panel.addView(transHint);
        SeekBar seek = new SeekBar(this);
        seek.setMax(100);
        seek.setProgress(Prefs.bgTransparency(this, key));
        try { seek.setProgressTintList(android.content.res.ColorStateList.valueOf(p.accent)); } catch (Exception ignore) {}
        panel.addView(seek);
        final ImageView livePreview = big;
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                transTitle.setText("透明度  " + progress + "%");
                livePreview.setAlpha(1f - progress / 100f);
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {
                Prefs.setBgTransparency(BackgroundSettingsActivity.this, key, bar.getProgress());
                Bg.invalidate();
                ThemeSync.refreshOthers(BackgroundSettingsActivity.this);
                buildRows();
            }
        });

        if (set) {
            TextView clear = tv("清除此页背景", 12, p.err, false);
            clear.setGravity(Gravity.CENTER);
            clear.setPadding(dp(8), dp(11), dp(8), dp(6));
            clear.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Prefs.setBgUri(BackgroundSettingsActivity.this, key, "");
                    Prefs.setBgTransparency(BackgroundSettingsActivity.this, key, 0);
                    Bg.invalidate();
                    ThemeSync.refreshOthers(BackgroundSettingsActivity.this);
                    d.dismiss();
                    buildRows();
                }
            });
            panel.addView(clear, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }

        d.setContentView(panel);
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0x00000000));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.90f),
                    LinearLayout.LayoutParams.WRAP_CONTENT);
        }
        Motion.dialogIn(d, panel);
    }

    TextView button(String s, int fill, int color, boolean bold) {
        TextView t = tv(s, 12, color, bold);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(10), dp(9), dp(10), dp(9));
        t.setBackground(Glass.make(this, fill, 0, 15, false));
        PressFx.attach(t);
        return t;
    }

    void pickImage(String key) {
        pendingKey = key;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(i, REQ_IMAGE); }
        catch (Exception e) { toast("无法打开图片选择器"); }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_IMAGE || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignore) {}
        if (!pendingKey.isEmpty()) {
            Prefs.setBgUri(this, pendingKey, uri.toString());
            Bg.invalidate();
            ThemeSync.refreshOthers(this);
            buildRows();
            toast("背景已应用到 " + pageLabel(pendingKey));
        }
    }

    String pageLabel(String key) {
        for (int i = 0; i < Bg.PAGE_KEYS.length; i++)
            if (Bg.PAGE_KEYS[i].equals(key)) return Bg.PAGE_LABELS[i];
        return key;
    }

    TextView tv(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    void toast(String s) { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show(); }

    @Override public void finish() {
        super.finish();
        overridePendingTransition(0, 0);
    }
}
