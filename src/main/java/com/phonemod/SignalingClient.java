package com.phonemod;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.session.Session;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** WebSocket connection to the Phone Mod server (JDK built-in client, no extra libraries). */
public final class SignalingClient {
    private static final SignalingClient INSTANCE = new SignalingClient();
    public static SignalingClient get() { return INSTANCE; }

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final Gson GSON = new Gson();

    private volatile WebSocket ws;
    private volatile boolean authed;
    private volatile boolean connecting;
    private final AtomicInteger pending = new AtomicInteger();
    private CompletableFuture<Void> tail = CompletableFuture.completedFuture(null);

    /** Short text for the phone UI. */
    public volatile String status = "Offline";

    private SignalingClient() {}

    public boolean isReady() { return authed && ws != null; }

    public synchronized void connectIfNeeded() {
        if (ws != null || connecting) return;
        if (Config.serverUrl == null || Config.serverUrl.isBlank()) {
            status = "Set serverUrl in config/phonemod.json";
            return;
        }
        connecting = true;
        status = "Connecting...";
        try {
            HTTP.newWebSocketBuilder()
                    .connectTimeout(Duration.ofSeconds(8))
                    .buildAsync(URI.create(Config.serverUrl), new Listener())
                    .whenComplete((w, t) -> {
                        connecting = false;
                        if (t != null) {
                            ws = null;
                            authed = false;
                            status = "Offline (can't reach server)";
                        }
                    });
        } catch (Exception e) {
            connecting = false;
            status = "Bad serverUrl in config";
        }
    }

    public void disconnect() {
        WebSocket w = ws;
        if (w != null) w.sendClose(WebSocket.NORMAL_CLOSURE, "bye");
    }

    // ---------------- sending ----------------

    public void sendJson(JsonObject o) {
        WebSocket w = ws;
        if (w == null) return;
        String text = GSON.toJson(o);
        enqueue(() -> w.sendText(text, true));
    }

    /** type 1 = audio, type 2 = video. Frames are dropped if the connection is backed up. */
    public void sendMedia(byte type, byte[] payload) {
        WebSocket w = ws;
        if (w == null || !authed || pending.get() > 6) return;
        byte[] data = new byte[payload.length + 1];
        data[0] = type;
        System.arraycopy(payload, 0, data, 1, payload.length);
        enqueue(() -> w.sendBinary(ByteBuffer.wrap(data), true));
    }

    // java.net.http.WebSocket allows only one send at a time, so sends are chained.
    private synchronized void enqueue(Supplier<CompletableFuture<WebSocket>> send) {
        pending.incrementAndGet();
        tail = tail.thenCompose(v -> {
            try {
                return send.get().handle((r, t) -> (Void) null);
            } catch (Exception e) {
                return CompletableFuture.<Void>completedFuture(null);
            }
        }).exceptionally(t -> null).whenComplete((v, t) -> pending.decrementAndGet());
    }

    // ---------------- receiving ----------------

    private final class Listener implements WebSocket.Listener {
        private final StringBuilder text = new StringBuilder();
        private final ByteArrayOutputStream bin = new ByteArrayOutputStream();

        @Override
        public void onOpen(WebSocket w) {
            ws = w;
            w.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket w, CharSequence data, boolean last) {
            text.append(data);
            if (last) {
                String s = text.toString();
                text.setLength(0);
                try { handleText(w, s); } catch (Exception e) { System.err.println("[phonemod] " + e); }
            }
            w.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onBinary(WebSocket w, ByteBuffer data, boolean last) {
            byte[] chunk = new byte[data.remaining()];
            data.get(chunk);
            bin.write(chunk, 0, chunk.length);
            if (last) {
                byte[] all = bin.toByteArray();
                bin.reset();
                try { handleBinary(all); } catch (Exception e) { /* drop bad frame */ }
            }
            w.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket w, int code, String reason) {
            closed(w);
            return null;
        }

        @Override
        public void onError(WebSocket w, Throwable error) {
            closed(w);
        }
    }

    private void closed(WebSocket w) {
        if (ws != w) return;
        ws = null;
        authed = false;
        status = "Offline";
        CallManager.get().onDisconnected();
    }

    private void handleText(WebSocket w, String raw) {
        JsonObject o = JsonParser.parseString(raw).getAsJsonObject();
        CallManager call = CallManager.get();
        switch (o.get("type").getAsString()) {
            case "challenge" -> {
                String serverId = o.get("serverId").getAsString();
                Thread t = new Thread(() -> login(serverId), "phonemod-login");
                t.setDaemon(true);
                t.start();
            }
            case "ready" -> {
                authed = true;
                status = "Online";
            }
            case "error" -> {
                status = o.has("message") ? o.get("message").getAsString() : "Server error";
            }
            case "incoming" -> call.onIncoming(o.get("uuid").getAsString(), o.get("name").getAsString());
            case "ringing" -> call.onRinging();
            case "connected" -> call.onConnected(o.get("uuid").getAsString(), o.get("name").getAsString());
            case "ended" -> call.onEnded(o.has("reason") ? o.get("reason").getAsString() : "hangup");
            case "unavailable" -> call.onUnavailable(o.has("reason") ? o.get("reason").getAsString() : "offline");
            case "peer_state" -> call.onPeerState(o.get("muted").getAsBoolean(), o.get("cameraOn").getAsBoolean());
            default -> { }
        }
    }

    private void handleBinary(byte[] b) {
        if (b.length < 2) return;
        byte[] payload = new byte[b.length - 1];
        System.arraycopy(b, 1, payload, 0, payload.length);
        if (b[0] == 1) CallManager.get().onAudio(payload);
        else if (b[0] == 2) CallManager.get().onVideo(payload);
    }

    /** Proves to the server that we really are this Minecraft account (same mechanism as joining a server). */
    private void login(String serverId) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            Session session = mc.getSession();
            UUID id = session.getUuidOrNull();
            if (id != null) {
                try {
                    mc.getApiServices().sessionService().joinServer(id, session.getAccessToken(), serverId);
                } catch (Exception e) {
                    status = "Minecraft login failed";
                }
            }
            JsonObject o = new JsonObject();
            o.addProperty("type", "login");
            o.addProperty("name", session.getUsername());
            o.addProperty("uuid", id != null ? id.toString() : "");
            sendJson(o);
        } catch (Exception e) {
            status = "Login error";
        }
    }
}
