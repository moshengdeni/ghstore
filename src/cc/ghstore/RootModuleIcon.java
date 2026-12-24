package cc.ghstore;

import android.app.Activity;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

/** 模块图标：图片走并发加载，加载中/失败时始终保留首字母占位。 */
public final class RootModuleIcon {
    private RootModuleIcon() {}

    public static View make(Activity act, RootModule m, int sizeDp) {
        int d = (int) act.getResources().getDisplayMetrics().density;
        int px = sizeDp * d;
        Palette p = Palette.of(act);
        FrameLayout wrap = new FrameLayout(act);
        wrap.setBackground(Glass.make(act, p.card, p.line, 8, false));
        wrap.setClipToOutline(true);

        TextView letter = new TextView(act);
        String name = m == null ? "" : (m.name == null ? "" : m.name);
        letter.setText(name.isEmpty() ? "M" : name.substring(0, 1));
        letter.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeDp <= 24 ? 12 : 16);
        letter.setTextColor(p.accent);
        letter.setTypeface(null, Typeface.BOLD);
        letter.setGravity(Gravity.CENTER);
        letter.setBackground(Glass.make(act, Glass.wash(p.accent), p.line, 8, false));
        wrap.addView(letter, new FrameLayout.LayoutParams(px, px));

        if (m != null && m.iconUrl != null && !m.iconUrl.isEmpty()) {
            ImageView image = new ImageView(act);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackground(null);
            ImageLoader.load(image, m.iconUrl, px, px);
            FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(px, px);
            wrap.addView(image, ip);
        }
        return wrap;
    }
}
