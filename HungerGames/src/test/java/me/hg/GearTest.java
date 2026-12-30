package me.hg;

public final class GearTest {
    public static void main(String[] args) {
        check("DIAMOND_SWORD", 0, "STONE_SWORD");
        check("IRON_CHESTPLATE", 0, "LEATHER_CHESTPLATE");
        check("DIAMOND_HELMET", 0, "CHAINMAIL_HELMET");
        check("IRON_CHESTPLATE", 1, "IRON_CHESTPLATE");
        check("LEATHER_BOOTS", 2, "DIAMOND_BOOTS");
        check("CHAINMAIL_CHESTPLATE", 2, "DIAMOND_CHESTPLATE");
        check("IRON_SWORD", 2, "DIAMOND_SWORD");
        check("IRON_BLOCK", 2, "IRON_BLOCK");
        check("RAW_IRON", 0, "RAW_IRON");
    }

    private static void check(String item, int gear, String expected) {
        String actual = Gear.tier(item, gear);
        if (!actual.equals(expected)) throw new AssertionError(item + " at " + gear + " gave " + actual);
    }
}
