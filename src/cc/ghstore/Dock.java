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

    public static final int HOME = 0, ROOT = 1, DOWNLOAD = 2, FAVORITE = 3, SETTINGS = 4;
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
        final TextView[] items = new TextView[5];
        TextView unreadBadge;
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
            String[] labels = {"主页", "模块", "下载", "收藏", "我的"};
            for (int i = 0; i < 5; i++) {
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
                        if (idx == 4) MessageNotifier.markAllReadAsync(act);
                        if (onSelect != null) onSelect.onSelect(idx);
                    }
                });
                items[i] = item;
                FrameLayout holder = new FrameLayout(act);
                holder.addView(item, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
                if (i == 4) {
                    TextView badge = new TextView(act);
                    badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
                    badge.setTextColor(0xFFFFFFFF);
                    badge.setTypeface(null, android.graphics.Typeface.BOLD);
                    badge.setGravity(Gravity.CENTER);
                    badge.setMinWidth(dp(act, 16));
                    badge.setMinHeight(dp(act, 16));
                    badge.setPadding(dp(act, 4), 0, dp(act, 4), 0);
                    badge.setBackground(Glass.make(act, 0xFFF85149, 0, 999, false));
                    FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
                    blp.gravity = Gravity.TOP | Gravity.END;
                    blp.topMargin = dp(act, 3);
                    blp.rightMargin = dp(act, 9);
                    holder.addView(badge, blp);
                    unreadBadge = badge;
                }
                addView(holder, new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            }
            refreshBadge(act);
            setSelectedNow(current);
        }

        void setSelectedNow(int selected) {
            current = selected;
            for (int i = 0; i < 5; i++) {
                boolean on = i == selected;
                items[i].setTextColor(on ? p.onAccent : p.sub);
                items[i].setTypeface(null, on ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
                items[i].setBackground(on ? Glass.make(getContext(), p.accent, 0, 999, false) : null);
            }
        }

        void refreshBadge(Activity act) {
            if (unreadBadge == null) return;
            int n = Prefs.messageUnread(act);
            if (n > 0) {
                unreadBadge.setText(n > 99 ? "99+" : String.valueOf(n));
                unreadBadge.setVisibility(View.VISIBLE);
            } else {
                unreadBadge.setVisibility(View.GONE);
            }
        }

        void refreshColors(Activity act) {
            p = Palette.of(act);
            setBackground(Glass.dockBg(act));
            refreshBadge(act);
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
        final DockBar bar = new DockBar(act, current, onSelect);
        synchronized (BARS) {
            BARS.put(act, bar);
        }
        // 外层透明容器：本身拦截触摸，阻止 dock 周边透明区域穿透到底部卡片。
        final LinearLayout wrap = new LinearLayout(act);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setClickable(true);
        wrap.setFocusable(false);
        wrap.setPadding(dp(act, 12), dp(act, 14), dp(act, 12), dp(act, 10));
        wrap.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, android.view.MotionEvent e) { return true; }
        });
        wrap.addView(bar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.BOTTOM;
        container.addView(wrap, blp);
        wrap.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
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
                wrap.setPadding(dp(act, 12) + left, dp(act, 14),
                        dp(act, 12) + right, dp(act, 10) + bottom);
                return ins;
            }
        });
        wrap.requestApplyInsets();
        return wrap;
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
        } else if (idx == ROOT) {
            intent = new Intent(act, RootModuleActivity.class);
        } else {
            intent = new Intent(act, MainActivity.class);
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        act.startActivity(intent);
        act.overridePendingTransition(0, 0);
    }
}
