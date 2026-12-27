package cc.ghstore;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;

/**
 * 全面屏适配：内容铺满整屏（含状态栏 / 刘海 / 手势条区域），
 * 窗口透明系统栏 + 自己按 insets 给根布局加内边距，避免被遮挡。
 */
public class Bars {

    public static void full(Activity a, final View root) {
        try {
            Window w = a.getWindow();
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= 28) {
                WindowManager.LayoutParams lp = w.getAttributes();
                lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                w.setAttributes(lp);
            }
            if (Build.VERSION.SDK_INT >= 29) {
                w.setNavigationBarContrastEnforced(false);
                w.setStatusBarContrastEnforced(false);
            }
            if (Build.VERSION.SDK_INT >= 30) {
                w.setDecorFitsSystemWindows(false);
            } else {
                View dv = w.getDecorView();
                dv.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            }
            applyIconFlags(a);

            root.setFitsSystemWindows(false);
            // 安全区内边距只用于布局静态内容；页面切换动画可以画进系统栏区域，
            // 否则动画经过四边时会被父容器裁切，看起来像一圈背景色遮挡框。
            if (root instanceof ViewGroup) {
                ((ViewGroup) root).setClipChildren(false);
                ((ViewGroup) root).setClipToPadding(false);
            }
            root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                public WindowInsets onApplyWindowInsets(View v, WindowInsets ins) {
                    int top, bottom, left, right;
                    if (Build.VERSION.SDK_INT >= 30) {
                        android.graphics.Insets i = ins.getInsets(
                                WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()
                                        | WindowInsets.Type.ime());
                        top = i.top;
                        bottom = i.bottom;
                        left = i.left;
                        right = i.right;
                    } else {
                        top = ins.getSystemWindowInsetTop();
                        bottom = ins.getSystemWindowInsetBottom();
                        left = ins.getSystemWindowInsetLeft();
                        right = ins.getSystemWindowInsetRight();
                    }
                    // 上下保留安全区；左右不预留背景带，避免页面两侧被透明裁切。
                    v.setPadding(0, top, 0, bottom);
                    return ins;
                }
            });
            root.requestApplyInsets();
        } catch (Exception ignore) {
        }
    }

    /**
     * 内嵌页面使用：禁用子 Activity 自己的窗口 decor 适配，避免它再次预留一条状态栏高度，
     * 露出黑色子窗口背景；系统栏内边距统一由 DockHostActivity 提供。
     */
    public static void embedded(Activity a) {
        try {
            Window w = a.getWindow();
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= 30) {
                w.setDecorFitsSystemWindows(false);
            } else {
                View dv = w.getDecorView();
                dv.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            }
        } catch (Exception ignore) {
        }
    }

    public static void applyIconFlags(Activity a) {
        try {
            boolean light = Prefs.light(a);
            if (Build.VERSION.SDK_INT >= 30) {
                android.view.WindowInsetsController ic = a.getWindow().getInsetsController();
                if (ic != null) {
                    int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    ic.setSystemBarsAppearance(light ? mask : 0, mask);
                }
            }
            View dv = a.getWindow().getDecorView();
            int flags = dv.getSystemUiVisibility();
            flags |= View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (light) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            } else {
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= 26) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            dv.setSystemUiVisibility(flags);
        } catch (Exception ignore) {
        }
    }
}
