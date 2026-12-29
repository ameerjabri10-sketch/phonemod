package me.hg;

import java.util.List;

/** The voted gear level: 0 basic, 1 normal, 2 OP. */
final class Gear {
    static final int NORMAL = 1;
    static final List<String> NAMES = List.of("basic", "normal", "OP");

    private Gear() {}

    /** Moves a weapon or armor piece down or up a level. Everything else, like iron blocks, is left alone. */
    static String tier(String item, int gear) {
        if (!item.matches("[A-Z]+_(SWORD|AXE|HELMET|CHESTPLATE|LEGGINGS|BOOTS)")) return item;
        if (gear == 0) return item.replaceFirst("^DIAMOND_(SWORD|AXE)", "STONE_$1")
                .replaceFirst("^IRON_(SWORD|AXE)", "WOODEN_$1")
                .replaceFirst("^DIAMOND_", "CHAINMAIL_")
                .replaceFirst("^IRON_", "LEATHER_");
        if (gear == 2) return item.replaceFirst("^IRON_", "DIAMOND_")
                .replaceFirst("^(WOODEN|STONE|LEATHER|CHAINMAIL)_", "IRON_");
        return item;
    }
}
