package cc.ghstore;

import android.app.Activity;
import android.app.Application;

import java.util.ArrayList;
import java.util.WeakHashMap;

/** 主题（亮/暗、毛玻璃、强调色）切换时，立刻刷新所有还在内存里的页面。 */
public class ThemeSync {
    static final WeakHashMap<Activity, Boolean> LIVE = new WeakHashMap<Activity, Boolean>();
    static String appliedSig = null;

    static void init(Application app) {
        try {
            appliedSig = Palette.sig(app);
        } catch (Exception ignore) {
        }
    }

    static void add(Activity a) {
        if (a != null) LIVE.put(a, Boolean.TRUE);
    }

    static void remove(Activity a) {
        if (a != null) LIVE.remove(a);
    }

    /** 主题签名变化时，重建除调用页以外的所有存活页面；签名没变则什么都不做。 */
    public static void refreshOthers(Activity source) {
        String sig;
        try {
            sig = Palette.sig(source);
        } catch (Exception e) {
            return;
        }
        if (sig.equals(appliedSig)) return;
        appliedSig = sig;
        ArrayList<Activity> list = new ArrayList<Activity>(LIVE.keySet());
        // 内嵌页面与宿主不能各自 recreate，否则顶部 insets 会丢失或重叠。
        // 由宿主统一用新主题重新加载，并保留当前分页。
        DockHostActivity parentHost = null;
        if (Dock.isEmbedded(source)) {
            if (source.getParent() instanceof DockHostActivity) {
                parentHost = (DockHostActivity) source.getParent();
            } else {
                // getParent 偶尔为空时从存活页面中定位唯一宿主
                for (Activity a : list) {
                    if (a instanceof DockHostActivity && !a.isFinishing()) {
                        parentHost = (DockHostActivity) a;
                        break;
                    }
                }
            }
            if (parentHost != null) {
                try {
                    // 当前页（设置页）已经在重建自己；宿主只换色并丢弃其它旧配色页面
                    parentHost.applyTheme(true);
                } catch (Exception ignore) {
                }
            }
        }
        for (Activity a : list) {
            if (a == null || a == source || a.isFinishing()) continue;
            try {
                if (a.isDestroyed()) continue;
                if (a instanceof DockHostActivity) {
                    if (a != parentHost) ((DockHostActivity) a).applyTheme(false);
                } else if (Dock.isEmbedded(a)) {
                    // 内嵌页面跟随宿主处理，不再单独 recreate
                    continue;
                } else {
                    a.recreate();
                }
            } catch (Exception ignore) {
            }
        }
    }
}
