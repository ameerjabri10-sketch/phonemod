package me.hg;

import java.util.HashSet;
import java.util.Set;

final class LegendaryCrafts {
    enum Decision { ALLOW, ALREADY_CRAFTED, USE_EMPTY_CURSOR }

    private final Set<String> crafted = new HashSet<>();

    Decision check(String name, boolean shiftClick, boolean pickup, boolean cursorEmpty) {
        if (crafted.contains(name)) return Decision.ALREADY_CRAFTED;
        if (shiftClick || !pickup || !cursorEmpty) return Decision.USE_EMPTY_CURSOR;
        return Decision.ALLOW;
    }

    boolean contains(String name) { return crafted.contains(name); }

    boolean record(String name) { return crafted.add(name); }

    void reset() { crafted.clear(); }
}
