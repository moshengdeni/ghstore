package cc.ghstore;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.OutputStream;

/** 打赏页：微信支付 / 支付宝收款码横向排列，可保存到相册、点击放大查看。 */
public class DonateActivity extends Activity {

    Palette p;
    int BG, CARD, LINE, TXT, SUB, ACC, DIM, ONACC;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = Palette.of(this);
        BG = p.bg; CARD = p.card; LINE = p.line; TXT = p.text; SUB = p.sub;
        ACC = p.accent; DIM = p.dim; ONACC = p.onAccent;
        buildUi();
        playEnter();
    }

    LinearLayout pageRoot;
    boolean leaving = false;

    void playEnter() {
        int d = Nav.pendingEnterDir;
        if (d == 0) return;
        Nav.pendingEnterDir = 0;
        if (pageRoot == null) return;
        float w = getResources().getDisplayMetrics().widthPixels;
        pageRoot.setTranslationX(d * w);
        pageRoot.animate().translationX(0).setDuration(200).start();
    }

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    void buildUi() {
        LinearLayout root = new LinearLayout(this);
        pageRoot = root;
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Glass.bg(this));
        root.setFitsSystemWindows(false);

        FrameLayout top = new FrameLayout(this);
        top.setPadding(dp(14), dp(14), dp(14), dp(6));
        TextView back = tv("‹ 返回", 15, TXT, false);
        back.setPadding(dp(4), dp(6), dp(12), dp(6));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        });
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        top.addView(back, blp);
        TextView title = tv("打赏", 19, TXT, true);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        tlp.gravity = Gravity.CENTER;
        top.addView(title, tlp);
        root.addView(top);

        ScrollView sv = new ScrollView(this);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(4), dp(14), dp(24));
        sv.addView(box, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView tip = tv("感谢您的支持，点击图片可放大，长按或点保存可存到相册", 12, SUB, false);
        tip.setGravity(Gravity.CENTER);
        tip.setPadding(0, dp(4), 0, dp(12));
        box.addView(tip);

        // 两张收款码横向排列
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(12);
        box.addView(row, rlp);

        LinearLayout col1 = codeCard(R.drawable.pay_wechat, "微信支付", "wechat_pay");
        LinearLayout col2 = codeCard(R.drawable.pay_alipay, "支付宝", "alipay_pay");
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp1.rightMargin = dp(8);
        row.addView(col1, lp1);
        row.addView(col2, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        setContentView(root);
        Bars.full(this, root);
    }

    LinearLayout codeCard(final int imgRes, String label, final String fileBase) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(8), dp(10), dp(8), dp(10));
        card.setBackground(Glass.make(this, CARD, LINE, 18, true));

        final ImageView iv = new ImageView(this);
        iv.setImageResource(imgRes);
        iv.setAdjustViewBounds(false);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(230)));
        iv.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(DonateActivity.this, ImageViewerActivity.class);
                i.putExtra("res", imgRes);
                startActivity(i);
            }
        });
        card.addView(iv);

        TextView t = tv(label, 13, TXT, true);
        t.setPadding(0, dp(8), 0, dp(6));
        card.addView(t);

        TextView save = tv("保存", 12, ONACC, true);
        save.setPadding(dp(18), dp(8), dp(18), dp(8));
        save.setBackground(Glass.make(this, ACC, 0, 12, false));
        PressFx.attach(save);
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                saveImage(imgRes, fileBase);
            }
        });
        card.addView(save);
        return card;
    }

    void saveImage(final int resId, final String baseName) {
        Toast.makeText(this, "正在保存…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            public void run() {
                String msg;
                try {
                    Bitmap bmp = BitmapFactory.decodeResource(getResources(), resId);
                    if (bmp == null) throw new Exception("读取图片失败");
                    if (Build.VERSION.SDK_INT >= 29) {
                        ContentValues v = new ContentValues();
                        v.put(MediaStore.Images.Media.DISPLAY_NAME, baseName + ".jpg");
                        v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                        v.put(MediaStore.Images.Media.RELATIVE_PATH,
                                Environment.DIRECTORY_PICTURES + "/GitHubStore");
                        Uri uri = getContentResolver().insert(
                                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                        if (uri == null) throw new Exception("无法创建文件");
                        OutputStream os = getContentResolver().openOutputStream(uri);
                        bmp.compress(Bitmap.CompressFormat.JPEG, 96, os);
                        os.flush();
                        os.close();
                        msg = "已保存到相册 Pictures/GitHubStore";
                    } else {
                        String url = MediaStore.Images.Media.insertImage(getContentResolver(), bmp, baseName, "");
                        msg = url != null ? "已保存到相册" : "保存失败";
                    }
                    bmp.recycle();
                } catch (Exception e) {
                    msg = "保存失败：" + e.getMessage();
                }
                final String fm = msg;
                runOnUiThread(new Runnable() {
                    public void run() {
                        Toast.makeText(DonateActivity.this, fm, Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }

    TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp < 12 ? 12 : sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    @Override
    public void finish() {
        if (leaving || pageRoot == null || pageRoot.getWidth() == 0) {
            doFinish();
            return;
        }
        leaving = true;
        float w = getResources().getDisplayMetrics().widthPixels;
        pageRoot.animate().translationX(w).setDuration(180).withEndAction(new Runnable() {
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
