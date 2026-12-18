package cc.ghstore;

import android.content.Context;

/** 当前主题（亮/暗 + 强调色）取色器。 */
public class Palette {

    public int bg, card, line, text, sub, dim, accent, ok, warn, err, gold, chip;
    /** 强调色上的文字颜色（亮色强调色用深字，暗色强调色用白字）。 */
    public int onAccent;
    public boolean light;
    public boolean glass;

    public static final int[] ACCENTS = {
            0xFF2F81F7, 0xFF3FB950, 0xFFA371F7, 0xFFF0883E,
            0xFFDB61A2, 0xFF39C5CF, 0xFFE3B341, 0xFFF85149
    };
    public static final String[] ACCENT_NAMES = {
            "蓝", "绿", "紫", "橙", "粉", "青", "金", "红"
    };

    public static Palette of(Context c) {
        Palette p = new Palette();
        p.light = Prefs.light(c);
        p.glass = Prefs.frosted(c);
        p.accent = Prefs.accentColor(c);
        p.onAccent = contrast(p.accent);
        if (p.glass) {
            if (p.light) {
                // 亮色毛玻璃：背景与亮色普通模式完全一致，只改卡片材质（背景略深于白色卡片）
                p.bg = 0xFFEDF1F6;
                p.card = 0xCCFFFFFF;
                p.line = 0xFFD8DEE6;
                p.text = 0xFF1F2328;
                p.sub = 0xFF57606A;
                p.dim = 0xFF8C959F;
                p.ok = 0xFF1A7F37;
                p.warn = 0xFF9A6700;
                p.err = 0xFFCF222E;
                p.gold = 0xFF9A6700;
                p.chip = 0xFFEFF2F5;
            } else {
                // 暗色毛玻璃：背景与暗色普通模式完全一致，只改卡片材质
                p.bg = 0xFF0D1117;
                p.card = 0xCC1B212B;
                p.line = 0x33FFFFFF;
                p.text = 0xFFE6EDF3;
                p.sub = 0xFF8B949E;
                p.dim = 0xFF6E7681;
                p.ok = 0xFF3FB950;
                p.warn = 0xFFD29922;
                p.err = 0xFFF85149;
                p.gold = 0xFFE3B341;
                p.chip = 0xFF21262D;
            }
        } else if (p.light) {
            p.bg = 0xFFEDF1F6;
            p.card = 0xFFFFFFFF;
            p.line = 0xFFD0D7DE;
            p.text = 0xFF1F2328;
            p.sub = 0xFF57606A;
            p.dim = 0xFF8C959F;
            p.ok = 0xFF1A7F37;
            p.warn = 0xFF9A6700;
            p.err = 0xFFCF222E;
            p.gold = 0xFF9A6700;
            p.chip = 0xFFEFF2F5;
        } else {
            p.bg = 0xFF0D1117;
            p.card = 0xFF161B22;
            p.line = 0xFF30363D;
            p.text = 0xFFE6EDF3;
            p.sub = 0xFF8B949E;
            p.dim = 0xFF6E7681;
            p.ok = 0xFF3FB950;
            p.warn = 0xFFD29922;
            p.err = 0xFFF85149;
            p.gold = 0xFFE3B341;
            p.chip = 0xFF21262D;
        }
        return p;
    }

    public static int contrast(int color) {
        int r = android.graphics.Color.red(color);
        int g = android.graphics.Color.green(color);
        int b = android.graphics.Color.blue(color);
        double lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0;
        return lum > 0.62 ? 0xFF0D1117 : 0xFFFFFFFF;
    }

    /** 主题签名，用于检测设置页改了亮暗/强调色后让其它页面重建。 */
    public static String sig(android.content.Context c) {
        String mode = (Prefs.frosted(c) ? "F" : "") + (Prefs.themeMode(c) == 0 ? "L" : "D");
        return mode + Prefs.accentColor(c);
    }
}
