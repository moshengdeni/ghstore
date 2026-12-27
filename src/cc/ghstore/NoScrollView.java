package cc.ghstore;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.ScrollView;

/** 页面滚动容器：不显示右侧滚动条。 */
public class NoScrollView extends ScrollView {
    public NoScrollView(Context c) { super(c); setVerticalScrollBarEnabled(false); }
    public NoScrollView(Context c, AttributeSet a) { super(c, a); setVerticalScrollBarEnabled(false); }
    public NoScrollView(Context c, AttributeSet a, int d) { super(c, a, d); setVerticalScrollBarEnabled(false); }
}
