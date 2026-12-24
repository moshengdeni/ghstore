package cc.ghstore;

import android.widget.ScrollView;

import java.lang.reflect.Field;

/** 可靠停止 ScrollView 的惯性滚动：直接取消内部 OverScroller，而不是再启动一个平滑滚动。 */
public final class ScrollStop {
    private ScrollStop() {}

    public static void abort(ScrollView sv) {
        if (sv == null) return;
        try {
            Field f = ScrollView.class.getDeclaredField("mScroller");
            f.setAccessible(true);
            Object sc = f.get(sv);
            if (sc != null) {
                try {
                    sc.getClass().getMethod("abortAnimation").invoke(sc);
                } catch (Exception ignore) {
                }
            }
        } catch (Exception ignore) {
        }
        try { sv.stopNestedScroll(); } catch (Exception ignore) {}
    }
}
