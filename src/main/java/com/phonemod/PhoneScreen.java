package com.phonemod;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.util.List;

/** The phone on the right side of the screen: contacts list + add-by-username. */
public class PhoneScreen extends Screen {
    public static final int PHONE_W = 130;
    public static final int PHONE_H = 230;
    private static final int PER_PAGE = 5;
    private static int page;

    private int px, py;
    private TextFieldWidget nameField;
    private String status = "";

    public PhoneScreen() {
        super(Text.literal("Phone"));
    }

    @Override
    protected void init() {
        px = this.width - PHONE_W - 20;
        py = (this.height - PHONE_H) / 2;

        nameField = new TextFieldWidget(this.textRenderer, px + 10, py + 32, 82, 18, Text.literal("Username"));
        nameField.setMaxLength(16);
        nameField.setPlaceholder(Text.literal("Username"));
        addDrawableChild(nameField);

        addDrawableChild(ButtonWidget.builder(Text.literal("Add"), b -> addContact())
                .dimensions(px + 96, py + 32, 24, 18).build());

        List<Contacts.Contact> all = Contacts.all();
        int pages = Math.max(1, (all.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.max(0, Math.min(page, pages - 1));

        for (int i = 0; i < PER_PAGE; i++) {
            int idx = page * PER_PAGE + i;
            if (idx >= all.size()) break;
            Contacts.Contact c = all.get(idx);
            int y = py + 58 + i * 22;
            addDrawableChild(ButtonWidget.builder(Text.literal("Call " + c.name()), b -> {
                CallManager.get().startCall(c);
                if (CallManager.get().state() == CallManager.State.IDLE) {
                    status = ""; // message is shown from CallManager.statusMsg
                }
            }).dimensions(px + 10, y, 86, 20).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("X"), b -> {
                Contacts.remove(c);
                clearAndInit();
            }).dimensions(px + 100, y, 20, 20).build());
        }

        if (pages > 1) {
            ButtonWidget prev = ButtonWidget.builder(Text.literal("<"), b -> { page--; clearAndInit(); })
                    .dimensions(px + 10, py + 172, 20, 14).build();
            ButtonWidget next = ButtonWidget.builder(Text.literal(">"), b -> { page++; clearAndInit(); })
                    .dimensions(px + 100, py + 172, 20, 14).build();
            prev.active = page > 0;
            next.active = page < pages - 1;
            addDrawableChild(prev);
            addDrawableChild(next);
        }
    }

    private void addContact() {
        String name = nameField.getText().trim();
        if (name.isEmpty()) return;
        status = "Looking up " + name + "...";
        MojangLookup.lookup(name).thenAccept(result -> MinecraftClient.getInstance().execute(() -> {
            if (result.isEmpty()) {
                status = "No such player";
            } else if (Contacts.add(result.get())) {
                status = "Added " + result.get().name();
                nameField.setText("");
                clearAndInit();
            } else {
                status = "Already in contacts";
            }
        }));
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Intentionally empty: keep the world sharp behind the phone, no dark/blur overlay.
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        UiUtil.rounded(ctx, px - 4, py - 4, px + PHONE_W + 4, py + PHONE_H + 4, 9, 0xFF0B0B0F);
        UiUtil.rounded(ctx, px, py, px + PHONE_W, py + PHONE_H, 6, 0xFF1E1E2A);
        UiUtil.rounded(ctx, px + PHONE_W / 2 - 14, py + 4, px + PHONE_W / 2 + 14, py + 8, 2, 0xFF000000);

        ctx.drawCenteredTextWithShadow(this.textRenderer, "Contacts", px + PHONE_W / 2, py + 14, 0xFFFFFFFF);
        if (Contacts.all().isEmpty()) {
            ctx.drawCenteredTextWithShadow(this.textRenderer, "No contacts yet", px + PHONE_W / 2, py + 100, 0xFF888888);
        }

        SignalingClient sig = SignalingClient.get();
        int dot = sig.isReady() ? 0xFF3DDC84 : 0xFFE5484D;
        ctx.fill(px + 10, py + PHONE_H - 30, px + 14, py + PHONE_H - 26, dot);
        ctx.drawTextWithShadow(this.textRenderer, sig.status, px + 18, py + PHONE_H - 32, 0xFFAAAAAA);

        String msg = !status.isEmpty() ? status : CallManager.get().statusMsg;
        ctx.drawCenteredTextWithShadow(this.textRenderer, msg, px + PHONE_W / 2, py + PHONE_H - 16, 0xFFE0E0E0);

        super.render(ctx, mouseX, mouseY, delta); // widgets on top of the phone
    }

    @Override
    public boolean shouldPause() { return false; }
}
