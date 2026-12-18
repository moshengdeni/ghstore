package cc.ghstore;

import android.content.Context;

/** 设计变量：尺寸档位、间距档位、圆角档位与归一化工具。 */
public final class Design {
    // 图标 / 头像容器尺寸档位（dp）
    public static final int SIZE_16 = 16;
    public static final int SIZE_24 = 24;
    public static final int SIZE_32 = 32;
    public static final int SIZE_40 = 40;

    // 间距档位（dp，4/8 的倍数）
    public static final int SPACE_4 = 4;
    public static final int SPACE_8 = 8;
    public static final int SPACE_12 = 12;
    public static final int SPACE_16 = 16;
    public static final int SPACE_24 = 24;
    public static final int SPACE_32 = 32;
    public static final int SPACE_40 = 40;
    public static final int SPACE_48 = 48;

    // 圆角档位（dp）；超大值视为胶囊
    public static final float RADIUS_SM = 8f;
    public static final float RADIUS_MD = 12f;
    public static final float RADIUS_LG = 16f;
    public static final float RADIUS_XL = 24f;
    public static final float RADIUS_PILL = 999f;

    private static final int[] SIZES = {SIZE_16, SIZE_24, SIZE_32, SIZE_40};
    private static final int[] SPACES = {0, SPACE_4, SPACE_8, SPACE_12, SPACE_16, SPACE_24, SPACE_32, SPACE_40, SPACE_48};
    private static final float[] RADII = {RADIUS_SM, RADIUS_MD, RADIUS_LG, RADIUS_XL};

    private Design() {}

    public static int dp(Context c, int dp) {
        return (int) (dp * c.getResources().getDisplayMetrics().density);
    }

    /** 把图标/头像容器尺寸归到 16/24/32/40 最近档位。 */
    public static int size(int dp) {
        return nearest(dp, SIZES);
    }

    /** 把间距归到 4/8 倍数最近档位。 */
    public static int space(int dp) {
        return nearest(dp, SPACES);
    }

    /** 把圆角归到 8/12/16/24 最近档位；0 与胶囊保持不变。 */
    public static float radius(float dp) {
        if (dp <= 0f) return 0f;
        if (dp >= 100f) return dp;
        int best = 0;
        float diff = Float.MAX_VALUE;
        for (int i = 0; i < RADII.length; i++) {
            float d = Math.abs(RADII[i] - dp);
            if (d < diff) { diff = d; best = i; }
        }
        return RADII[best];
    }

    /** 同心嵌套圆角：内圆角 = max(0, 外圆角 - 内边距)。 */
    public static int innerRadius(int outerRadiusDp, int paddingDp) {
        return Math.max(0, outerRadiusDp - paddingDp);
    }

    static int nearest(int v, int[] steps) {
        int best = steps[0];
        int diff = Integer.MAX_VALUE;
        for (int s : steps) {
            int d = Math.abs(s - v);
            if (d < diff) { diff = d; best = s; }
        }
        return best;
    }
}
