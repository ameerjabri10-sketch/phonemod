package com.phonemod;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** In-call UI: video feed, name, timer and the control buttons. */
public class CallScreen extends Screen {
    public static final int PHONE_W = PhoneScreen.PHONE_W;
    public static final int PHONE_H = PhoneScreen.PHONE_H;

    private int px, py;

    public CallScreen() {
        super(Text.literal("Call"));
    }

    @Override
    protected void init() {
        px = this.width - PHONE_W - 20;
        py = (this.height - PHONE_H) / 2;
        CallManager call = CallManager.get();

        int bx = px + 10, by = py + 120, bw = 52, bh = 20, gap = 6;

        addDrawableChild(ButtonWidget.builder(label("Mute", call.muted), b -> {
            call.setMuted(!call.muted);
            b.setMessage(label("Mute", call.muted));
        }).dimensions(bx, by, bw, bh).build());

        addDrawableChild(ButtonWidget.builder(label("Speaker", call.speaker), b -> {
            call.speaker = !call.speaker;
            b.setMessage(label("Speaker", call.speaker));
        }).dimensions(bx + bw + gap, by, bw, bh).build());

        addDrawableChild(ButtonWidget.builder(label("Camera", call.cameraOn), b -> {
            call.setCameraOn(!call.cameraOn);
            b.setMessage(label("Camera", call.cameraOn));
        }).dimensions(bx, by + bh + gap, bw, bh).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Flip"), b -> call.flipCamera())
                .dimensions(bx + bw + gap, by + bh + gap, bw, bh).build());

        // Close the phone but keep the call running (press the phone key to bring it back).
        addDrawableChild(ButtonWidget.builder(Text.literal("Hide"), b -> MinecraftClient.getInstance().setScreen(null))
                .dimensions(bx, by + (bh + gap) * 2, bw, bh).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("End").formatted(Formatting.RED), b -> call.hangup())
                .dimensions(bx + bw + gap, by + (bh + gap) * 2, bw, bh).build());
    }

    private static Text label(String name, boolean on) {
        return Text.literal(name + (on ? ": on" : ": off"));
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {}

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        CallManager call = CallManager.get();
        UiUtil.rounded(ctx, px - 4, py - 4, px + PHONE_W + 4, py + PHONE_H + 4, 9, 0xFF0B0B0F);
        UiUtil.rounded(ctx, px, py, px + PHONE_W, py + PHONE_H, 6, 0xFF14202B);
        UiUtil.rounded(ctx, px + PHONE_W / 2 - 14, py + 4, px + PHONE_W / 2 + 14, py + 8, 2, 0xFF000000);

        long s = call.elapsedSeconds();
        String stateText = call.state() == CallManager.State.CALLING
                ? "Calling" + ".".repeat((int) ((System.currentTimeMillis() / 400) % 4))
                : String.format("%02d:%02d", s / 60, s % 60);

        ctx.drawCenteredTextWithShadow(this.textRenderer, "conexion", px + PHONE_W / 2, py + 12, 0xFFFFFFFF);
        ctx.drawCenteredTextWithShadow(this.textRenderer, call.peerName(), px + PHONE_W / 2, py + 28, 0xFFFFFFFF);
        ctx.drawCenteredTextWithShadow(this.textRenderer, stateText + (call.peerMuted ? "  (muted)" : ""),
                px + PHONE_W / 2, py + 41, 0xFF9FB4C4);

        // --- video area (96x54, one GUI pixel per video pixel) ---
        int vx = px + (PHONE_W - VideoCapture.W) / 2;
        int vy = py + 58;
        ctx.fill(vx - 1, vy - 1, vx + VideoCapture.W + 1, vy + VideoCapture.H + 1, 0xFF05080B);

        int[] remote = call.remoteFrame;
        if (call.state() == CallManager.State.IN_CALL && call.peerCameraOn && remote != null) {
            drawFrame(ctx, remote, vx, vy, 1);
        } else {
            String t = call.state() == CallManager.State.IN_CALL
                    ? (call.peerCameraOn ? "..." : "camera off") : "";
            ctx.drawCenteredTextWithShadow(this.textRenderer, t, px + PHONE_W / 2, vy + 23, 0xFF556677);
        }

        // own picture-in-picture, bottom-right of the video area
        int[] local = call.localFrame;
        if (local != null && call.cameraOn) {
            int pw = 32, ph = 18;
            int ox = vx + VideoCapture.W - pw - 2, oy = vy + VideoCapture.H - ph - 2;
            ctx.fill(ox - 1, oy - 1, ox + pw + 1, oy + ph + 1, 0xFFFFFFFF);
            drawFrameScaled(ctx, local, ox, oy);
        }

        super.render(ctx, mouseX, mouseY, delta);
    }

    /** Draws a W x H frame; neighbouring pixels of the same color are merged into one rectangle. */
    private static void drawFrame(DrawContext ctx, int[] f, int x0, int y0, int scale) {
        int W = VideoCapture.W, H = VideoCapture.H;
        for (int y = 0; y < H; y++) {
            int x = 0;
            while (x < W) {
                int c = f[y * W + x];
                int run = 1;
                while (x + run < W && f[y * W + x + run] == c) run++;
                ctx.fill(x0 + x * scale, y0 + y * scale, x0 + (x + run) * scale, y0 + (y + 1) * scale, 0xFF000000 | c);
                x += run;
            }
        }
    }

    /** Own view, shrunk 3x (every third pixel) into a 32x18 box. */
    private static void drawFrameScaled(DrawContext ctx, int[] f, int x0, int y0) {
        int W = VideoCapture.W;
        for (int y = 0; y < 18; y++) {
            for (int x = 0; x < 32; x++) {
                int c = f[(y * 3 + 1) * W + (x * 3 + 1)];
                ctx.fill(x0 + x, y0 + y, x0 + x + 1, y0 + y + 1, 0xFF000000 | c);
            }
        }
    }

    @Override
    public boolean shouldPause() { return false; }
}
