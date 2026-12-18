package com.phonemod;

import net.minecraft.client.gui.DrawContext;

public final class UiUtil {
    private UiUtil() {}

    /** Filled rectangle with rounded corners (radius r, in GUI pixels). */
    public static void rounded(DrawContext ctx, int x1, int y1, int x2, int y2, int r, int color) {
        r = Math.max(0, Math.min(r, Math.min((x2 - x1) / 2, (y2 - y1) / 2)));
        ctx.fill(x1, y1 + r, x2, y2 - r, color);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = (int) Math.round(r - Math.sqrt(r * r - dy * dy));
            ctx.fill(x1 + inset, y1 + i, x2 - inset, y1 + i + 1, color);
            ctx.fill(x1 + inset, y2 - 1 - i, x2 - inset, y2 - i, color);
        }
    }
}
