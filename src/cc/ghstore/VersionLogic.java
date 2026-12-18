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
        int n = Math.max(x.length, y.length);
        for (int i = 0; i < n; i++) {
            int xi = i < x.length ? num(x[i]) : 0;
            int yi = i < y.length ? num(y[i]) : 0;
            if (xi != yi) return xi > yi ? 1 : -1;
        }
        return 0;
    }
}
