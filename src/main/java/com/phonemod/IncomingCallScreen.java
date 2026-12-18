package com.phonemod;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** Shown when someone is calling you. */
public class IncomingCallScreen extends Screen {
    private int px, py;

    public IncomingCallScreen() {
        super(Text.literal("Incoming call"));
    }

    @Override
    protected void init() {
        px = this.width - PhoneScreen.PHONE_W - 20;
        py = (this.height - PhoneScreen.PHONE_H) / 2;
        int bw = 52;
        addDrawableChild(ButtonWidget.builder(Text.literal("Accept").formatted(Formatting.GREEN),
                b -> CallManager.get().accept()).dimensions(px + 10, py + 150, bw, 22).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Decline").formatted(Formatting.RED),
                b -> CallManager.get().decline()).dimensions(px + 68, py + 150, bw, 22).build());
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {}

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        int w = PhoneScreen.PHONE_W, h = PhoneScreen.PHONE_H;
        UiUtil.rounded(ctx, px - 4, py - 4, px + w + 4, py + h + 4, 9, 0xFF0B0B0F);
        UiUtil.rounded(ctx, px, py, px + w, py + h, 6, 0xFF14202B);
        UiUtil.rounded(ctx, px + w / 2 - 14, py + 4, px + w / 2 + 14, py + 8, 2, 0xFF000000);

        ctx.drawCenteredTextWithShadow(this.textRenderer, "Incoming call", px + w / 2, py + 40, 0xFF9FB4C4);
        ctx.drawCenteredTextWithShadow(this.textRenderer, CallManager.get().peerName(), px + w / 2, py + 70, 0xFFFFFFFF);
        ctx.drawCenteredTextWithShadow(this.textRenderer, "conexion", px + w / 2, py + 100, 0xFF9FB4C4);

        super.render(ctx, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() { return false; }
}
