package com.phonemod;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;
import java.util.Arrays;

/** Microphone capture + speaker playback. 16 kHz, 16-bit, mono, 20 ms frames. */
public final class AudioEngine {
    private static final AudioFormat FORMAT = new AudioFormat(16000f, 16, 1, true, false);
    private static final int FRAME_BYTES = 640; // 20 ms

    private volatile boolean running;
    private volatile SourceDataLine speaker;
    private Thread micThread;

    public synchronized void start() {
        if (running) return;
        running = true;
        try {
            SourceDataLine s = AudioSystem.getSourceDataLine(FORMAT);
            s.open(FORMAT, 6400);
            s.start();
            speaker = s;
        } catch (Exception e) {
            speaker = null;
            CallManager.get().statusMsg = "Speaker unavailable";
        }
        micThread = new Thread(this::micLoop, "phonemod-mic");
        micThread.setDaemon(true);
        micThread.start();
    }

    private void micLoop() {
        TargetDataLine mic;
        try {
            mic = AudioSystem.getTargetDataLine(FORMAT);
            mic.open(FORMAT, FRAME_BYTES * 8);
            mic.start();
        } catch (Exception e) {
            CallManager.get().statusMsg = "Microphone unavailable";
            return;
        }
        byte[] buf = new byte[FRAME_BYTES];
        try {
            while (running) {
                int n = mic.read(buf, 0, buf.length);
                if (n <= 0 || CallManager.get().muted) continue;
                SignalingClient.get().sendMedia((byte) 1, Arrays.copyOf(buf, n));
            }
        } finally {
            mic.stop();
            mic.close();
        }
    }

    public void play(byte[] pcm) {
        SourceDataLine s = speaker;
        if (s == null || !CallManager.get().speaker) return;
        if (s.available() >= pcm.length) s.write(pcm, 0, pcm.length);
    }

    public synchronized void stop() {
        running = false;
        SourceDataLine s = speaker;
        speaker = null;
        if (s != null) {
            s.stop();
            s.close();
        }
    }
}
