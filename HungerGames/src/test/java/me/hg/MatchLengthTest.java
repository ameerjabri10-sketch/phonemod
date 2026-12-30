package me.hg;

public final class MatchLengthTest {
    public static void main(String[] args) {
        check(MatchLength.SHORT.scale(720) == 360);
        check(MatchLength.MEDIUM.scale(720) == 720);
        check(MatchLength.LONG.scale(720) == 1080);
        check(MatchLength.SHORT.scale(0) == 0);
        check(MatchLength.SHORT.scale(1) == 1);
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("Unexpected match length scaling");
    }
}
