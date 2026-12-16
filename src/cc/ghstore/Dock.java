package cc.ghstore;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 悬浮底部 dock（浮在内容之上，周围透明可穿透点击）。 */
public class Dock {

    public static final int HOME = 0, DOWNLOAD = 1, FAVORITE = 2, SETTINGS = 3;

    /** 页面把自己的内容容器暴露给 dock，切换时只平移内容，dock 常驻不动。 */
    public interface Host {
        View content();
    }

    static int dp(Activity a, int v) {
        return (int) (v * a.getResources().getDisplayMetrics().density);
    }

    /** 把圆角 dock 叠放在内容容器底部；容器其它区域透明、触摸穿透。 */
    public static LinearLayout overlay(FrameLayout container, final Activity act, final int current) {
        Palette p = Palette.of(act);
        final LinearLayout bar = new LinearLayout(act);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(dp(act, 7), dp(act, 7), dp(act, 7), dp(act, 7));
        bar.setBackground(Glass.make(act, p.card, p.line, 999, true));
        bar.setElevation(dp(act, 3));

        String[] labels = {"主页", "下载", "收藏", "我的"};
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            boolean on = i == current;
            TextView item = new TextView(act);
            item.setText(labels[i]);
            item.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(act, 5), dp(act, 8), dp(act, 5), dp(act, 8));
            item.setMinHeight(dp(act, 42));
            item.setMinWidth(dp(act, 56));
            item.setTextColor(on ? p.onAccent : p.sub);
            item.setTypeface(null, on ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            item.setBackground(on ? Glass.make(act, p.accent, 0, 999, false) : null);
            PressFx.attach(item);
            item.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    go(act, idx, current);
                }
            });
            // 四等分铺满，项与项之间不留缝，整块区域都可点击
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.leftMargin = 0;
            lp.rightMargin = 0;
            bar.addView(item, lp);
        }
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.BOTTOM;
        blp.leftMargin = dp(act, 12);
        blp.rightMargin = dp(act, 12);
        blp.bottomMargin = dp(act, 10);
        container.addView(bar, blp);
        return bar;
    }

    /** 点 dock 立即切换：旧页面向外平移和新页面进入同时开始，dock 不动。 */
    static void go(final Activity act, int idx, final int current) {
        if (idx == current) return;
        boolean forward = idx > current;
        Nav.enterForward = forward;
        Nav.pendingEnterDir = forward ? 1 : -1;
        final Intent intent;
        if (idx == DOWNLOAD) {
            intent = new Intent(act, DownloadActivity.class);
        } else if (idx == FAVORITE) {
            intent = new Intent(act, FavoritesActivity.class);
        } else if (idx == SETTINGS) {
            intent = new Intent(act, SettingsActivity.class);
        } else {
            intent = new Intent(act, MainActivity.class);
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        if (act instanceof Host) {
            View c = ((Host) act).content();
            if (c != null) {
                float w = c.getWidth() > 0 ? c.getWidth()
                        : act.getResources().getDisplayMetrics().widthPixels;
                int dir = forward ? 1 : -1;
                c.animate().translationX(-dir * w).setDuration(180).start();
            }
        }
        act.startActivity(intent);
        act.overridePendingTransition(0, 0);
    }
}
