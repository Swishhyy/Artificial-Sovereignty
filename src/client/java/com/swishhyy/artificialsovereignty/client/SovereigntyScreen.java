package com.swishhyy.artificialsovereignty.client;

import com.swishhyy.artificialsovereignty.network.AdminView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Small native Minecraft admin panel. All edits are validated again by the server. */
final class SovereigntyScreen extends Screen {
    private final AdminView view;
    private int index;
    private EditBox model;
    private EditBox endpoint;
    private EditBox provider;
    private EditBox deathPolicy;
    private int left;

    SovereigntyScreen(AdminView view) {
        super(Component.literal("Artificial Sovereignty"));
        this.view = view;
    }

    @Override protected void init() {
        left = width / 2 - 145;
        int y = 28;
        addRenderableWidget(Button.builder(Component.literal("Refresh"), b -> command("panel")).bounds(left, y, 70, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Review"), b -> command("review")).bounds(left + 74, y, 70, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Spawn"), b -> command("spawn")).bounds(left + 148, y, 70, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Reload"), b -> command("reload")).bounds(left + 222, y, 70, 20).build());
        if (view.kings().isEmpty()) return;
        var king = view.kings().get(index);
        y += 24;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> select(-1)).bounds(left, y, 26, 20).build());
        addRenderableWidget(Button.builder(Component.literal(king.id() + (king.enabled() ? " — enabled" : " — disabled")),
            b -> edit("enabled", Boolean.toString(!king.enabled()))).bounds(left + 30, y, 232, 20).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> select(1)).bounds(left + 266, y, 26, 20).build());
        model = field("Model", king.model(), y + 24, "model");
        provider = field("Provider", king.provider(), y + 48, "provider");
        endpoint = field("Endpoint", king.endpoint(), y + 72, "endpoint");
        deathPolicy = field("Death policy", king.deathPolicy(), y + 96, "deathPolicy");
        addRenderableWidget(Button.builder(Component.literal("Inspect citizen states in chat"), b -> {
            command("inspect " + king.id()); onClose();
        }).bounds(left, y + 120, 292, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(left, height - 24, 292, 20).build());
    }

    private EditBox field(String label, String initial, int y, String name) {
        EditBox box = new EditBox(font, left + 76, y, 164, 20, Component.literal(label));
        box.setMaxLength(256);
        box.setValue(initial == null ? "" : initial);
        addRenderableWidget(box);
        addRenderableWidget(Button.builder(Component.literal("Save"), b -> edit(name, box.getValue())).bounds(left + 244, y, 48, 20).build());
        return box;
    }

    private void select(int delta) {
        index = Math.floorMod(index + delta, view.kings().size());
        rebuildWidgets();
    }

    private void edit(String name, String value) {
        if (!value.isBlank() && !value.contains("\n") && !value.contains("\r"))
            command("configure " + view.kings().get(index).id() + " " + name + " " + value);
    }

    private void command(String command) {
        if (minecraft != null && minecraft.player != null) minecraft.player.connection.sendCommand("sovereignty " + command);
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, 12, 0xFFFFFFFF);
        if (!view.kings().isEmpty()) {
            graphics.text(font, "Model", left, 82, 0xFFFFFFFF);
            graphics.text(font, "Provider", left, 106, 0xFFFFFFFF);
            graphics.text(font, "Endpoint", left, 130, 0xFFFFFFFF);
            graphics.text(font, "Death policy", left, 154, 0xFFFFFFFF);
            if (height > 250) graphics.text(font, "See Inspect for live assignments and request usage.", left, 202, 0xFFCCCCCC);
        }
    }
}
