package com.phonemod;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Grabs the game view ~5 times a second, shrinks it to 96x54 and sends it as a small JPEG.
 * The tiny size keeps bandwidth low (a few KB per frame) and gives the call a pixelated, Minecraft look.
 */
public final class VideoCapture {
    public static final int W = 96;
    public static final int H = 54;
    private static final long INTERVAL_MS = 200;

    private static final AtomicBoolean BUSY = new AtomicBoolean();
    private static long last;

    private VideoCapture() {}

    /** Call from the client tick (render thread). */
    public static void tick(MinecraftClient mc) {
        CallManager call = CallManager.get();
        if (call.state() != CallManager.State.IN_CALL || !call.cameraOn || mc.world == null) return;
        long now = System.currentTimeMillis();
        if (now - last < INTERVAL_MS || !BUSY.compareAndSet(false, true)) return;
        last = now;

        // When our own phone UI is open on the right side, leave that part of the picture out.
        boolean cropPhone = mc.currentScreen instanceof CallScreen;
        double scale = mc.getWindow().getScaleFactor();
        try {
            ScreenshotRecorder.takeScreenshot(mc.getFramebuffer(), image -> {
                try {
                    process(image, cropPhone, scale);
                } catch (Throwable ignored) {
                } finally {
                    image.close();
                    BUSY.set(false);
                }
            });
        } catch (Throwable t) {
            BUSY.set(false);
        }
    }

    private static void process(NativeImage image, boolean cropPhone, double scale) throws Exception {
        int fw = image.getWidth();
        int fh = image.getHeight();
        int cw = cropPhone ? Math.max(1, fw - (int) ((CallScreen.PHONE_W + 28) * scale)) : fw;

        int[] pixels = new int[W * H];
        BufferedImage small = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < H; y++) {
            int sy = Math.min(fh - 1, y * fh / H);
            for (int x = 0; x < W; x++) {
                int sx = Math.min(cw - 1, x * cw / W);
                int rgb = image.getColorArgb(sx, sy) & 0xFFFFFF;
                pixels[y * W + x] = rgb;
                small.setRGB(x, y, rgb);
            }
        }
        CallManager.get().localFrame = pixels;
        SignalingClient.get().sendMedia((byte) 2, encodeJpeg(small));
    }

    private static byte[] encodeJpeg(BufferedImage img) throws Exception {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try {
            ImageWriteParam p = writer.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(0.55f);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
                writer.setOutput(ios);
                writer.write(null, new IIOImage(img, null, null), p);
            }
            return out.toByteArray();
        } finally {
            writer.dispose();
        }
    }
}
