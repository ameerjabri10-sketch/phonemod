package me.hg;

public final class LegendaryCraftsTest {
    public static void main(String[] args) {
        LegendaryCrafts crafts = new LegendaryCrafts();
        check(crafts.check("THOR", false, true, true) == LegendaryCrafts.Decision.ALLOW);
        check(crafts.check("THOR", true, true, true) == LegendaryCrafts.Decision.USE_EMPTY_CURSOR);
        check(crafts.check("THOR", false, false, true) == LegendaryCrafts.Decision.USE_EMPTY_CURSOR);
        check(crafts.check("THOR", false, true, false) == LegendaryCrafts.Decision.USE_EMPTY_CURSOR);
        check(crafts.record("THOR"));
        check(!crafts.record("THOR"));
        check(crafts.check("THOR", false, true, true) == LegendaryCrafts.Decision.ALREADY_CRAFTED);
        check(crafts.check("ENDER_BOW", false, true, true) == LegendaryCrafts.Decision.ALLOW);
        crafts.reset();
        check(crafts.check("THOR", false, true, true) == LegendaryCrafts.Decision.ALLOW);
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("Legendary crafting rule failed");
    }
}
