import cc.ghstore.VersionLogic;

public class VersionLogicTest {
    static void eq(String a, String b) {
        if (a == null ? b != null : !a.equals(b)) throw new AssertionError("expected " + b + " got " + a);
    }
    static void must(int a, int b) { if (a != b) throw new AssertionError("expected " + b + " got " + a); }
    public static void main(String[] args) {
        eq(VersionLogic.norm("v1.2.3"), "1.2.3");
        eq(VersionLogic.norm("release-v2.10.0"), "2.10.0");
        eq(VersionLogic.norm("2024.01.02-beta"), "2024.01.02");
        eq(VersionLogic.norm("1.0.0"), "1.0.0");
        must(VersionLogic.cmp("1.2.3", "1.2.2"), 1);
        must(VersionLogic.cmp("1.2", "1.2.0"), 0);
        must(VersionLogic.cmp("1.2.10", "1.2.9"), 1);
        must(VersionLogic.cmp("2.0", "10.0"), -1);
        must(VersionLogic.cmp("1.2.3", "1.2.3"), 0);
        must(VersionLogic.cmp("28.3", "28.2052"), 1);
        must(VersionLogic.cmp("28.2052", "28.3"), -1);
        must(VersionLogic.cmp("28.2053", "28.2052"), 1);
        must(VersionLogic.cmp("28.4", "28.2053"), 1);

        System.out.println("VersionLogicTest OK");
    }
}
