package com.phonemod;

import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;

/** State of the current call, plus the actions the UI can trigger. */
public final class CallManager {
    public enum State { IDLE, CALLING, INCOMING, IN_CALL }

    private static final CallManager INSTANCE = new CallManager();
    public static CallManager get() { return INSTANCE; }

    private volatile State state = State.IDLE;
    private volatile String peerUuid = "";
    private volatile String peerName = "";
    private volatile long startedAt;

    public volatile boolean muted;
    public volatile boolean speaker = true;
    public volatile boolean cameraOn = true;
    /** true = third-person "selfie" view, false = normal first-person view. */
    public volatile boolean frontCamera;
    public volatile boolean peerMuted;
    public volatile boolean peerCameraOn = true;

    /** Last message to show on the phone (call ended, declined, ...). */
    public volatile String statusMsg = "";

    /** 96x54 RGB frames: what the other person sends us, and what we send them. */
    public volatile int[] remoteFrame;
    public volatile int[] localFrame;

    private final AudioEngine audio = new AudioEngine();

    private CallManager() {}

    public State state() { return state; }
    public boolean isInCall() { return state != State.IDLE; }
    public String peerName() { return peerName; }
    public long elapsedSeconds() { return Math.max(0, (System.currentTimeMillis() - startedAt) / 1000); }

    // ------------- actions from the UI -------------

    public void startCall(Contacts.Contact c) {
        if (state != State.IDLE) return;
        SignalingClient sig = SignalingClient.get();
        if (!sig.isReady()) {
            statusMsg = "Not connected to the phone server";
            sig.connectIfNeeded();
            return;
        }
        resetSettings();
        statusMsg = "";
        peerUuid = c.uuid();
        peerName = c.name();
        state = State.CALLING;
        JsonObject o = new JsonObject();
        o.addProperty("type", "call");
        o.addProperty("to", c.uuid());
        sig.sendJson(o);
    }

    public void accept() {
        if (state != State.INCOMING) return;
        sendType("accept");
    }

    public void decline() {
        if (state != State.INCOMING) return;
        sendType("decline");
        endLocal("");
    }

    public void hangup() {
        if (state == State.IDLE) return;
        sendType("hangup");
        endLocal("Call ended");
    }

    public void setMuted(boolean v) { muted = v; sendState(); }

    public void setCameraOn(boolean v) {
        cameraOn = v;
        if (!v) localFrame = null;
        sendState();
    }

    public void flipCamera() {
        frontCamera = !frontCamera;
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.execute(() -> mc.options.setPerspective(frontCamera ? Perspective.THIRD_PERSON_FRONT : Perspective.FIRST_PERSON));
    }

    // ------------- events from the server -------------

    public void onIncoming(String uuid, String name) {
        boolean known = Contacts.hasUuid(uuid);
        if (state != State.IDLE || (Config.onlyContacts && !known)) {
            sendType("decline");
            return;
        }
        resetSettings();
        statusMsg = "";
        peerUuid = uuid;
        peerName = name;
        state = State.INCOMING;
    }

    public void onRinging() { /* UI already shows "Calling..." */ }

    public void onConnected(String uuid, String name) {
        peerUuid = uuid;
        peerName = name;
        startedAt = System.currentTimeMillis();
        state = State.IN_CALL;
        audio.start();
        sendState();
    }

    public void onEnded(String reason) {
        String msg = switch (reason) {
            case "declined" -> "Call declined";
            case "no_answer" -> "No answer";
            case "cancelled" -> "Missed call";
            case "disconnected" -> "Connection lost";
            default -> "Call ended";
        };
        endLocal(msg);
    }

    public void onUnavailable(String reason) {
        endLocal("busy".equals(reason) ? peerName + " is busy" : peerName + " is offline");
    }

    public void onDisconnected() {
        if (state != State.IDLE) endLocal("Connection lost");
    }

    public void onPeerState(boolean m, boolean cam) {
        peerMuted = m;
        peerCameraOn = cam;
        if (!cam) remoteFrame = null;
    }

    public void onAudio(byte[] pcm) {
        if (state == State.IN_CALL) audio.play(pcm);
    }

    public void onVideo(byte[] jpeg) {
        if (state != State.IN_CALL) return;
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(jpeg));
            if (img == null || img.getWidth() != VideoCapture.W || img.getHeight() != VideoCapture.H) return;
            int[] f = new int[VideoCapture.W * VideoCapture.H];
            for (int y = 0; y < VideoCapture.H; y++) {
                for (int x = 0; x < VideoCapture.W; x++) {
                    f[y * VideoCapture.W + x] = img.getRGB(x, y) & 0xF8F8F8; // fewer shades = longer same-color runs when drawing
                }
            }
            remoteFrame = f;
        } catch (Exception ignored) {
        }
    }

    // ------------- internals -------------

    private void resetSettings() {
        muted = false;
        speaker = true;
        cameraOn = true;
        peerMuted = false;
        peerCameraOn = true;
        remoteFrame = null;
        localFrame = null;
    }

    private void endLocal(String msg) {
        audio.stop();
        state = State.IDLE;
        statusMsg = msg;
        remoteFrame = null;
        localFrame = null;
        if (frontCamera) {
            frontCamera = false;
            MinecraftClient mc = MinecraftClient.getInstance();
            mc.execute(() -> mc.options.setPerspective(Perspective.FIRST_PERSON));
        }
    }

    private void sendType(String type) {
        JsonObject o = new JsonObject();
        o.addProperty("type", type);
        SignalingClient.get().sendJson(o);
    }

    private void sendState() {
        if (state != State.IN_CALL) return;
        JsonObject o = new JsonObject();
        o.addProperty("type", "state");
        o.addProperty("muted", muted);
        o.addProperty("cameraOn", cameraOn);
        SignalingClient.get().sendJson(o);
    }
}
