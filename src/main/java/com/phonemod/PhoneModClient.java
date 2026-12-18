package com.phonemod;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.InputUtil;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class PhoneModClient implements ClientModInitializer {
    public static final String MOD_ID = "phonemod";
    public static KeyBinding openPhoneKey;

    private static CallManager.State lastState = CallManager.State.IDLE;
    private static int ringTick;
    private static int netTick;

    @Override
    public void onInitializeClient() {
        // Shows up in Options > Controls > Key Binds under "Phone Mod" and can be rebound like any other key.
        openPhoneKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.phonemod.open_phone",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_P,
                KeyBinding.Category.create(Identifier.of(MOD_ID, "main"))
        ));

        Config.load();
        Contacts.load();

        // Connect to the phone server as soon as you join a world, so you can receive calls.
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> SignalingClient.get().connectIfNeeded());
        ClientTickEvents.END_CLIENT_TICK.register(PhoneModClient::tick);
    }

    private static void tick(MinecraftClient client) {
        CallManager call = CallManager.get();
        CallManager.State s = call.state();
        Screen cur = client.currentScreen;

        while (openPhoneKey.wasPressed()) {
            if (client.world != null && client.currentScreen == null) {
                client.setScreen(switch (s) {
                    case INCOMING -> new IncomingCallScreen();
                    case CALLING, IN_CALL -> new CallScreen();
                    default -> new PhoneScreen();
                });
                cur = client.currentScreen;
            }
        }

        // Switch screens when the call state changes.
        if (s != lastState) {
            if (s == CallManager.State.CALLING && cur instanceof PhoneScreen) {
                client.setScreen(new CallScreen());
            } else if (s == CallManager.State.IN_CALL && cur instanceof IncomingCallScreen) {
                client.setScreen(new CallScreen());
            } else if (s == CallManager.State.IDLE && (cur instanceof CallScreen || cur instanceof IncomingCallScreen)) {
                client.setScreen(new PhoneScreen());
            }
            lastState = s;
        }

        // Incoming call: pop up the answer screen (unless you're in some other menu) and ring.
        if (s == CallManager.State.INCOMING) {
            if (cur == null || cur instanceof PhoneScreen) {
                client.setScreen(new IncomingCallScreen());
            }
            if (ringTick++ % 40 == 0) {
                client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_NOTE_BLOCK_BELL, 1.4f));
            }
        } else {
            ringTick = 0;
        }

        VideoCapture.tick(client);

        // Reconnect every ~15 s if the connection dropped.
        if (client.world != null && ++netTick >= 300) {
            netTick = 0;
            SignalingClient.get().connectIfNeeded();
        }
    }
}
