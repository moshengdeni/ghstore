package cc.ghstore;

/** 纯 Java 版本号规范化与比较逻辑，便于单测和复用。 */
public class VersionLogic {
    public static String norm(String v) {
        if (v == null) return "";
        v = v.trim();
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("(\\d+(?:\\.\\d+)+)").matcher(v);
            if (m.find()) return m.group(1);
            m = java.util.regex.Pattern.compile("(\\d+)").matcher(v);
            if (m.find()) return m.group(1);
        } catch (Exception ignore) {
        }
        while (v.startsWith("v") || v.startsWith("V")) v = v.substring(1);
        int k = v.indexOf('-');
        if (k > 0) v = v.substring(0, k);
        return v;
    }

    static int num(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9].*", ""));
        } catch (Exception e) {
            return 0;
        }
    }

    /** a>b 返回 1，相等 0，a<b 返回 -1。 */
    public static int cmp(String a, String b) {
        String[] x = (a == null ? "" : a).split("\\.");
        String[] y = (b == null ? "" : b).split("\\.");
        int[] fx = formal(x), fy = formal(y);
        int base = cmpInt(fx[0], fy[0]);
        if (base == 0) base = cmpInt(fx[1], fy[1]);
        if (base != 0) return base;
        // 28.2001~28.2999 是 28.3 的测试版：测试版低于对应正式版。
        if (fx[2] != fy[2]) return fx[2] != 0 ? -1 : 1;
        int n = Math.max(x.length, y.length);
        for (int i = 0; i < n; i++) {
            int xi = i < x.length ? num(x[i]) : 0;
            int yi = i < y.length ? num(y[i]) : 0;
            if (xi != yi) return xi > yi ? 1 : -1;
        }
        return 0;
    }

    static int cmpInt(int a, int b) { return a > b ? 1 : (a < b ? -1 : 0); }

    /** 返回 [主版本, 对应正式版次版本, 是否测试版]。 */
    static int[] formal(String[] seg) {
        int major = seg.length > 0 ? num(seg[0]) : 0;
        int second = seg.length > 1 ? num(seg[1]) : 0;
        boolean test = seg.length > 1 && second >= 2000 && second < 3000;
        return new int[]{major, test ? second / 1000 + 1 : second, test ? 1 : 0};
    }
}
