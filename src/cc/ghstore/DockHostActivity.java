package cc.ghstore;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.ActivityGroup;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.content.pm.PackageInfo;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.HorizontalScrollView;
import android.view.animation.DecelerateInterpolator;

import java.util.HashMap;

/** dock 四页位于同一个水平平面，视口水平平移显示对应页面；dock 是唯一常驻 UI。 */
public class DockHostActivity extends ActivityGroup {

    static final int PAGES = 6;
    public static final int PAGE_RANK = 5;
    static DockHostActivity activeHost;
    static final long PAGE_MS = Motion.PAGE_MS;
    final HashMap<Integer, View> pages = new HashMap<Integer, View>();
    FrameLayout viewport;
    FrameLayout hostInner;
    LinearLayout hostDock;
    int current = -1;
    int restorePage = Dock.HOME;
    boolean hostResumed = false;
    boolean noticeChecked = false;
    boolean themeDirty = false;
    boolean switching = false;

    int versionCode() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? (int) pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        activeHost = this;
        // 键盘不能压缩/平移宿主窗口，否则 dock 会被一起顶起
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED);
        getWindow().setBackgroundDrawable(new ColorDrawable(Palette.of(this).bg));
        FrameLayout shell = new FrameLayout(this);
        hostInner = new FrameLayout(this);
        FrameLayout inner = hostInner;
        inner.setBackground(Glass.hostBg(this, "home"));
        shell.addView(inner, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        viewport = new FrameLayout(this);
        viewport.setClipChildren(false);
        inner.addView(viewport, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        Bars.full(this, inner);
        hostDock = Dock.overlay(shell, this, Dock.HOME, new Dock.OnSelect() {
            public void onSelect(int idx) {
                switchTo(idx, true);
            }
        });
        setContentView(shell);
        RootModuleActivity.preloadAsync(this);
        // 输入法弹出时隐藏 dock，避免 dock 被顶到键盘上方跟着移动
        shell.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            public WindowInsets onApplyWindowInsets(View v, WindowInsets ins) {
                boolean ime;
                int top;
                if (Build.VERSION.SDK_INT >= 30) {
                    ime = ins.isVisible(WindowInsets.Type.ime())
                            || ins.getInsets(WindowInsets.Type.ime()).bottom > 0;
                    top = ins.getInsets(WindowInsets.Type.systemBars()
                            | WindowInsets.Type.displayCutout()).top;
                } else {
                    ime = ins.getSystemWindowInsetBottom() - ins.getStableInsetBottom() > 120;
                    top = ins.getSystemWindowInsetTop();
                }
                if (hostDock != null) hostDock.setVisibility(ime ? View.GONE : View.VISIBLE);
                return ins;
            }
        });
        shell.requestApplyInsets();
        int startPage = getIntent() == null ? Dock.HOME : getIntent().getIntExtra("start_page", Dock.HOME);
        if (startPage < 0 || startPage >= PAGES) startPage = Dock.HOME;
        switchTo(startPage, false);
        if (getIntent() != null && getIntent().getBooleanExtra("intro", false)) {
            hostDock.setAlpha(0f);
            hostDock.setTranslationY(76 * getResources().getDisplayMetrics().density);
            hostDock.animate().translationY(0f).alpha(1f)
                    .setStartDelay(140).setDuration(340)
                    .setInterpolator(new DecelerateInterpolator()).start();
        }
    }

    /** 原位刷新宿主配色，不重建窗口；其他旧页面丢弃，下次进入时用新配色重建。 */
    void applyTheme(boolean keepCurrent) {
        if (isFinishing()) return;
        Palette np = Palette.of(this);
        // 窗口自身背景必须同步更新，否则状态栏/系统栏区域会露出旧主题的深色底，形成顶部黑条
        try {
            getWindow().setBackgroundDrawable(new ColorDrawable(np.bg));
            getWindow().setStatusBarColor(0x00000000);
            getWindow().setNavigationBarColor(0x00000000);
        } catch (Exception ignore) {
        }
        if (hostInner != null) {
            hostInner.setBackground(Glass.hostBg(this, "home"));
            // 重新挂接系统栏内边距监听并重新派发 insets，确保顶部安全区域始终生效
            Bars.full(this, hostInner);
        }
        Dock.refresh(this);
        Bars.applyIconFlags(this);
        if (keepCurrent) {
            // 不在这里销毁页面，避免 LocalActivityManager 操作影响宿主窗口 insets；
            // 离开当前页时再丢弃旧配色页面
            themeDirty = true;
        } else {
            int idx = current < 0 ? Dock.HOME : current;
            restorePage = idx;
            java.util.ArrayList<Integer> keys = new java.util.ArrayList<Integer>(pages.keySet());
            for (Integer k : keys) if (k != null) destroyPage(k);
            pages.clear();
            current = -1;
            themeDirty = false;
            if (hostResumed) {
                current = -1;
                switchTo(idx, false);
            }
        }
    }

    void destroyPage(int idx) {
        View p = pages.remove(idx);
        if (p != null && p.getParent() == viewport) viewport.removeView(p);
        try {
            getLocalActivityManager().destroyActivity(pageId(idx), true);
        } catch (Exception ignore) {
        }
    }

    public static DockHostActivity hostFor(Activity child) {
        if (child != null && child.getParent() instanceof DockHostActivity) {
            return (DockHostActivity) child.getParent();
        }
        DockHostActivity h = activeHost;
        return (h != null && !h.isFinishing()) ? h : null;
    }

    Class<?> pageClass(int idx) {
        if (idx == Dock.DOWNLOAD) return DownloadActivity.class;
        if (idx == Dock.FAVORITE) return FavoritesActivity.class;
        if (idx == Dock.SETTINGS) return SettingsActivity.class;
        if (idx == Dock.ROOT) return RootModuleActivity.class;
        return MainActivity.class;
    }

    String pageId(int idx) {
        if (idx == Dock.DOWNLOAD) return "download";
        if (idx == Dock.FAVORITE) return "favorite";
        if (idx == Dock.SETTINGS) return "settings";
        if (idx == Dock.ROOT) return "root";
        if (idx == PAGE_RANK) return "rank";
        return "home";
    }

    void ensurePage(int idx) {
        if (pages.containsKey(idx)) return;
        Intent in = new Intent(this, pageClass(idx));
        in.putExtra("embedded_no_dock", true);
        if (idx == PAGE_RANK) in.putExtra("rank_mode", true);
        if (idx == Dock.HOME && getIntent() != null
                && getIntent().getBooleanExtra("intro", false)) {
            in.putExtra("intro", true);
        }
        Window w = getLocalActivityManager().startActivity(pageId(idx), in);
        if (w == null) return;
        View decor = w.getDecorView();
        if (decor == null) return;
        decor.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        decor.setVisibility(View.GONE);
        decor.setTranslationX(0f);
        viewport.addView(decor);
        pages.put(idx, decor);
    }

    void resumePage(int idx) {
        Intent in = new Intent(this, pageClass(idx));
        in.putExtra("embedded_no_dock", true);
        if (idx == PAGE_RANK) in.putExtra("rank_mode", true);
        getLocalActivityManager().startActivity(pageId(idx), in);
    }

    void settle(int idx) {
        for (Integer k : pages.keySet()) {
            View p = pages.get(k);
            if (p == null) continue;
            p.animate().cancel();
            p.setTranslationX(0f);
            p.setAlpha(1f);
            p.setScaleX(1f);
            p.setScaleY(1f);
            p.setVisibility(k == idx ? View.VISIBLE : View.GONE);
            if (p.getLayerType() != View.LAYER_TYPE_NONE) p.setLayerType(View.LAYER_TYPE_NONE, null);
        }
        current = idx;
    }

    /** 切换页面前停止各页面中的滚动惯性，避免旧页面滚动继续，也不把滚动效果带到目标页。 */
    void stopScrollEffects(View v) {
        if (v == null) return;
        if (v instanceof ScrollView) {
            ScrollView sv = (ScrollView) v;
            ScrollStop.abort(sv);
        } else if (v instanceof HorizontalScrollView) {
            HorizontalScrollView hv = (HorizontalScrollView) v;
            hv.smoothScrollTo(hv.getScrollX(), hv.getScrollY());
            hv.stopNestedScroll();
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) stopScrollEffects(g.getChildAt(i));
        }
    }

    void switchTo(final int idx, boolean animate) {
        if (idx < 0 || idx >= PAGES || idx == current || switching) return;
        View currentView = pages.get(current);
        if (currentView != null) stopScrollEffects(currentView);
        View nextView = pages.get(idx);
        if (nextView != null) stopScrollEffects(nextView);
        if (themeDirty && current >= 0) {
            java.util.ArrayList<Integer> keys = new java.util.ArrayList<Integer>(pages.keySet());
            for (Integer k : keys) {
                if (k != null && k != current) destroyPage(k);
            }
            themeDirty = false;
        }
        final int from = current;
        // dock 选中态在点击瞬间改变；dock 自身不做动画
        Dock.syncToCurrent(this, idx == PAGE_RANK ? Dock.HOME : idx);
        boolean existed = pages.containsKey(idx);
        ensurePage(idx);
        if (!pages.containsKey(idx)) return;
        if (from < 0 || !animate || viewport.getWidth() == 0 || !pages.containsKey(from)
                || Motion.reduced(this)) {
            settle(idx);
            return;
        }
        resumePage(idx);
        // 推荐 ↔ 星榜：旧页面保留当前已加载内容，新页面重新加载自己的模块
        if (existed && ((from == Dock.HOME && idx == PAGE_RANK)
                || (from == PAGE_RANK && idx == Dock.HOME))) {
            android.app.Activity ta = getLocalActivityManager().getActivity(pageId(idx));
            if (ta instanceof MainActivity) ((MainActivity) ta).reloadCurrentTabForEntry();
        }
        final View target = pages.get(idx);
        final View old = pages.get(from);
        if (target == null || old == null) return;
        switching = true;
        final int w = viewport.getWidth();
        final int dir = idx > from ? 1 : -1;
        // 中间穿插的页面直接隐藏，不参与平移；只保留旧页和目标页
        for (Integer k : pages.keySet()) {
            View p = pages.get(k);
            if (p == null) continue;
            if (k != from && k != idx) {
                p.animate().cancel();
                p.setTranslationX(0f);
                p.setVisibility(View.GONE);
            }
        }
        old.animate().cancel();
        old.setVisibility(View.VISIBLE);
        old.setTranslationX(0f);
        old.setAlpha(1f);
        old.setScaleX(1f);
        old.setScaleY(1f);
        old.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        target.animate().cancel();
        target.setVisibility(View.VISIBLE);
        target.setTranslationX(dir * w);
        target.setAlpha(0f);
        target.setScaleX(0.97f);
        target.setScaleY(0.97f);
        target.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        current = idx;
        viewport.post(new Runnable() {
            public void run() {
                ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
                va.setDuration(PAGE_MS);
                va.setInterpolator(Motion.STANDARD);
                va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                    public void onAnimationUpdate(ValueAnimator a) {
                        float f = (Float) a.getAnimatedValue();
                        old.setTranslationX(-dir * f * w);
                        target.setTranslationX(dir * (1f - f) * w);
                        old.setAlpha(1f - 0.35f * f);
                        old.setScaleX(1f - 0.02f * f);
                        old.setScaleY(1f - 0.02f * f);
                        target.setAlpha(f);
                        target.setScaleX(0.97f + 0.03f * f);
                        target.setScaleY(0.97f + 0.03f * f);
                    }
                });
                va.addListener(new AnimatorListenerAdapter() {
                    boolean canceled = false;
                    @Override public void onAnimationCancel(Animator a) {
                        canceled = true;
                    }
                    @Override public void onAnimationEnd(Animator a) {
                        switching = false;
                        if (!canceled) settle(idx);
                    }
                });
                va.start();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        hostResumed = true;
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED);
        if (current < 0) {
            int idx = restorePage;
            restorePage = Dock.HOME;
            switchTo(idx, false);
        }
        if (current >= 0) Dock.syncToCurrent(this, current == PAGE_RANK ? Dock.HOME : current);
        Dock.refresh(this);
        MessageNotifier.checkAsync(this);
        if (!noticeChecked) {
            noticeChecked = true;
            RemoteNotice.checkAsync(this, 1400);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        hostResumed = false;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (activeHost == this) activeHost = null;
    }

    @Override
    public void onBackPressed() {
        if (current != Dock.HOME) {
            switchTo(Dock.HOME, true);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        Activity cur = getLocalActivityManager().getCurrentActivity();
        if (cur instanceof SettingsActivity) {
            ((SettingsActivity) cur).onActivityResult(requestCode, resultCode, data);
        } else if (cur instanceof DownloadActivity) {
            ((DownloadActivity) cur).onActivityResult(requestCode, resultCode, data);
        } else if (cur instanceof MainActivity) {
            ((MainActivity) cur).onActivityResult(requestCode, resultCode, data);
        }
    }
}
