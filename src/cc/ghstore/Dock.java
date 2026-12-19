package cc.ghstore;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.WeakHashMap;

/** 悬浮底部 dock；单一宿主使用时只更新静态选中态，不做 dock 动画。 */
public class Dock {

    public static final int HOME = 0, DOWNLOAD = 1, FAVORITE = 2, SETTINGS = 3;
    static final WeakHashMap<Activity, DockBar> BARS = new WeakHashMap<Activity, DockBar>();

    public interface Host {
        View content();
    }

    public interface OnSelect {
        void onSelect(int idx);
    }

    public static boolean isEmbedded(Activity a) {
        return a != null && a.getIntent() != null
                && a.getIntent().getBooleanExtra("embedded_no_dock", false);
    }

    static int dp(Activity a, int v) {
        return (int) (v * a.getResources().getDisplayMetrics().density);
    }

    static class DockBar extends LinearLayout {
        Palette p;
        final TextView[] items = new TextView[4];
        final OnSelect onSelect;
        int current;

        DockBar(Activity act, final int current, OnSelect onSelect) {
            super(act);
            this.onSelect = onSelect;
            p = Palette.of(act);
            setOrientation(LinearLayout.HORIZONTAL);
            setGravity(Gravity.CENTER);
            setPadding(dp(act, 7), dp(act, 7), dp(act, 7), dp(act, 7));
            setBackground(Glass.dockBg(act));
            setElevation(dp(act, 3));
            String[] labels = {"主页", "下载", "收藏", "我的"};
            for (int i = 0; i < 4; i++) {
                final int idx = i;
                TextView item = new TextView(act);
                item.setText(labels[i]);
                item.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                item.setGravity(Gravity.CENTER);
                item.setPadding(dp(act, 5), dp(act, 8), dp(act, 5), dp(act, 8));
                item.setMinHeight(dp(act, 42));
                item.setMinWidth(dp(act, 56));
                PressFx.attach(item);
                item.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        if (onSelect != null) onSelect.onSelect(idx);
                    }
                });
                items[i] = item;
                addView(item, new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            }
            setSelectedNow(current);
        }

        void setSelectedNow(int selected) {
            current = selected;
            for (int i = 0; i < 4; i++) {
                boolean on = i == selected;
                items[i].setTextColor(on ? p.onAccent : p.sub);
                items[i].setTypeface(null, on ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
                items[i].setBackground(on ? Glass.make(getContext(), p.accent, 0, 999, false) : null);
            }
        }

        void refreshColors(Activity act) {
            p = Palette.of(act);
            setBackground(Glass.dockBg(act));
            setSelectedNow(current);
        }
    }

    public static LinearLayout overlay(FrameLayout container, final Activity act, final int current) {
        return overlay(container, act, current, new OnSelect() {
            public void onSelect(int idx) {
                go(act, idx, current);
            }
        });
    }

    public static LinearLayout overlay(FrameLayout container, final Activity act,
                                       final int current, final OnSelect onSelect) {
        DockBar bar = new DockBar(act, current, onSelect);
        synchronized (BARS) {
            BARS.put(act, bar);
        }
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.BOTTOM;
        blp.leftMargin = dp(act, 12);
        blp.rightMargin = dp(act, 12);
        blp.bottomMargin = dp(act, 10);
        container.addView(bar, blp);
        bar.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            public WindowInsets onApplyWindowInsets(View v, WindowInsets ins) {
                int left, right, bottom;
                if (Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets i = ins.getInsets(
                            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    left = i.left;
                    right = i.right;
                    bottom = i.bottom;
                } else {
                    left = ins.getSystemWindowInsetLeft();
                    right = ins.getSystemWindowInsetRight();
                    bottom = ins.getSystemWindowInsetBottom();
                }
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
                lp.leftMargin = dp(act, 12) + left;
                lp.rightMargin = dp(act, 12) + right;
                lp.bottomMargin = dp(act, 10) + bottom;
                v.setLayoutParams(lp);
                return ins;
            }
        });
        bar.requestApplyInsets();
        return bar;
    }

    /** 主题或强调色变化后刷新 dock 底色、文字和选中态。 */
    public static void refresh(Activity act) {
        DockBar bar;
        synchronized (BARS) {
            bar = BARS.get(act);
        }
        if (bar != null) bar.refreshColors(act);
    }

    public static void syncToCurrent(Activity act, int current) {
        DockBar bar;
        synchronized (BARS) {
            bar = BARS.get(act);
        }
        if (bar != null) bar.setSelectedNow(current);
    }

    /** 独立页面模式：直接切到另一个 Activity，由目标页做水平滑入。 */
    static void go(final Activity act, int idx, final int current) {
        if (idx == current) return;
        boolean forward = idx > current;
        Nav.enterForward = forward;
        Nav.pendingEnterDir = forward ? 1 : -1;
        Nav.pendingFullSlide = true;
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
        act.startActivity(intent);
        act.overridePendingTransition(0, 0);
    }
}
