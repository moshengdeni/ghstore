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
        for (Activity a : list) {
            if (a == null || a == source || a.isFinishing()) continue;
            try {
                if (a.isDestroyed()) continue;
                a.recreate();
            } catch (Exception ignore) {
            }
        }
    }
}
