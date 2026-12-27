package cc.ghstore;

import android.app.Activity;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.InputMethodManager;

/** 搜索完成后点击搜索框以外区域，收起搜索焦点和软键盘。 */
public final class SearchDismiss {
    private SearchDismiss() {}

    public static void onTouch(Activity act, View search, MotionEvent ev) {
        if (act == null || search == null || ev == null) return;
        if (ev.getActionMasked() != MotionEvent.ACTION_DOWN) return;
        View focused = act.getCurrentFocus();
        if (focused != search) return;
        Rect r = new Rect();
        if (!search.getGlobalVisibleRect(r)) return;
        if (r.contains((int) ev.getRawX(), (int) ev.getRawY())) return;
        search.clearFocus();
        act.getWindow().getDecorView().clearFocus();
        InputMethodManager imm = (InputMethodManager) act.getSystemService(Activity.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
    }
}
