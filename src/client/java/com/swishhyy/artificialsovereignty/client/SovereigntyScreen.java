package com.swishhyy.artificialsovereignty.client;

import com.swishhyy.artificialsovereignty.network.AdminView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Native Minecraft administrator screen with paged, server-validated fields. */
final class SovereigntyScreen extends Screen {
    private static String lastTab = "Kings";
    private static String lastKing = "";
    private final AdminView view;
    private String tab = lastTab;
    private int kingIndex;
    private int page;
    private int left;
    private final List<Label> labels = new ArrayList<>();
    private record Label(String text, int y) {}

    SovereigntyScreen(AdminView view) {
        super(Component.literal("Artificial Sovereignty"));
        this.view = view;
        for (int i = 0; i < view.kings().size(); i++)
            if (view.kings().get(i).id().equals(lastKing)) kingIndex = i;
    }

    @Override protected void init() {
        labels.clear();
        left = (width - 300) / 2;
        int y = 24;
        String[] tabs = {"Kings", "Rules", "Limits", "World"};
        for (int i = 0; i < tabs.length; i++) {
            String candidate = tabs[i];
            addRenderableWidget(Button.builder(Component.literal(candidate), b -> {
                tab = candidate; lastTab = candidate; page = 0; rebuildWidgets();
            }).bounds(left + 75 * i, y, 72, 20).build());
        }
        y += 24;
        if (tab.equals("Kings")) {
            addRenderableWidget(Button.builder(Component.literal("Refresh"), b -> command("panel")).bounds(left, y, 72, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Review"), b -> command("review")).bounds(left + 75, y, 72, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Spawn"), b -> command("spawn")).bounds(left + 150, y, 72, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Reload"), b -> command("reload")).bounds(left + 225, y, 75, 20).build());
            y += 24;
            if (!view.kings().isEmpty()) {
                var king = view.kings().get(kingIndex);
                addRenderableWidget(Button.builder(Component.literal("<"), b -> selectKing(-1)).bounds(left, y, 24, 20).build());
                addRenderableWidget(Button.builder(Component.literal(king.id() + (king.enabled() ? " — enabled" : " — disabled")),
                    b -> editKing("enabled", Boolean.toString(!king.enabled()))).bounds(left + 27, y, 246, 20).build());
                addRenderableWidget(Button.builder(Component.literal(">"), b -> selectKing(1)).bounds(left + 276, y, 24, 20).build());
                y += 24;
                fields(king.fields(), y, true);
                addRenderableWidget(Button.builder(Component.literal("Inspect"), b -> minecraft.setScreenAndShow(new DiagnosticsScreen(view, king)))
                    .bounds(left, height - 48, 94, 20).build());
                EditBox newKing = new EditBox(font, left + 97, height - 48, 140, 20, Component.literal("New King ID"));
                newKing.setHint(Component.literal("New King ID")); newKing.setMaxLength(40); addRenderableWidget(newKing);
                addRenderableWidget(Button.builder(Component.literal("Add"), b -> {
                    if (newKing.getValue().matches("[a-zA-Z0-9_-]{1,40}")) command("addking " + newKing.getValue());
                }).bounds(left + 240, height - 48, 60, 20).build());
            } else {
                EditBox newKing = new EditBox(font, left, y, 230, 20, Component.literal("New King ID"));
                newKing.setHint(Component.literal("New King ID")); newKing.setMaxLength(40); addRenderableWidget(newKing);
                addRenderableWidget(Button.builder(Component.literal("Add"), b -> {
                    if (newKing.getValue().matches("[a-zA-Z0-9_-]{1,40}")) command("addking " + newKing.getValue());
                }).bounds(left + 234, y, 66, 20).build());
            }
        } else {
            fields(view.settings().getOrDefault(tab.toLowerCase(java.util.Locale.ROOT), Map.of()), y, false);
        }
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(left + 102, height - 24, 96, 20).build());
    }

    private void fields(Map<String, String> values, int y, boolean king) {
        var entries = new ArrayList<>(values.entrySet());
        int available = Math.max(1, (height - (king ? 76 : 48) - y) / 24);
        int pages = Math.max(1, (entries.size() + available - 1) / available);
        page = Math.max(0, Math.min(page, pages - 1));
        for (int i = page * available; i < Math.min(entries.size(), (page + 1) * available); i++) {
            var entry = entries.get(i);
            String label = entry.getKey();
            labels.add(new Label(label, y + 6));
            EditBox box = new EditBox(font, left + 139, y, 110, 20, Component.literal(label));
            box.setMaxLength(256); box.setValue(entry.getValue()); addRenderableWidget(box);
            addRenderableWidget(Button.builder(Component.literal("Save"), b -> {
                String value = box.getValue();
                if (value.isBlank() || value.contains("\n") || value.contains("\r")) return;
                if (king) editKing(label, value);
                else command("setting " + tab.toLowerCase(java.util.Locale.ROOT) + " " + label + " " + value);
            }).bounds(left + 252, y, 48, 20).build());
            y += 24;
        }
        int controlsY = height - (king ? 72 : 24);
        if (pages > 1) {
            addRenderableWidget(Button.builder(Component.literal("Prev"), b -> { page = Math.max(0, page - 1); rebuildWidgets(); })
                .bounds(left, controlsY, 95, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Next"), b -> { page = Math.min(pages - 1, page + 1); rebuildWidgets(); })
                .bounds(left + 205, controlsY, 95, 20).build());
        }
    }

    private void selectKing(int delta) {
        kingIndex = Math.floorMod(kingIndex + delta, view.kings().size());
        lastKing = view.kings().get(kingIndex).id();
        page = 0; rebuildWidgets();
    }

    private void editKing(String name, String value) {
        lastKing = view.kings().get(kingIndex).id();
        command("configure " + lastKing + " " + name + " " + value);
    }

    private void command(String command) {
        if (minecraft != null && minecraft.player != null) minecraft.player.connection.sendCommand("sovereignty " + command);
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        graphics.centeredText(font, title, width / 2, 8, 0xFFFFFFFF);
        for (Label label : labels) graphics.text(font, font.plainSubstrByWidth(label.text(), 136), left, label.y(), 0xFFFFFFFF);
    }
}
