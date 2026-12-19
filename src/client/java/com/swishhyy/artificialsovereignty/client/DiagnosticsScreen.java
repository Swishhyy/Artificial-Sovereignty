package com.swishhyy.artificialsovereignty.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import com.swishhyy.artificialsovereignty.network.AdminView;
import java.util.ArrayList;
import java.util.List;

final class DiagnosticsScreen extends Screen {
    private final AdminView view;
    private final AdminView.KingRow row;
    private List<String> lines = List.of();
    private int page;
    private int visible;
    DiagnosticsScreen(AdminView view, AdminView.KingRow row) {
        super(Component.literal(row.id() + " — diagnostics"));
        this.view = view;
        this.row = row;
    }

    @Override protected void init() {
        List<String> wrapped = new ArrayList<>();
        for (String source : (row.summary() + "\n\n" + view.status()).split("\\n")) {
            String remaining = source;
            while (!remaining.isBlank()) {
                String part = font.plainSubstrByWidth(remaining, Math.max(80, width - 30));
                if (part.isEmpty()) break;
                wrapped.add(part);
                remaining = remaining.substring(part.length());
            }
            if (source.isBlank()) wrapped.add("");
        }
        lines = List.copyOf(wrapped);
        visible = Math.max(1, (height - 60) / 12);
        int left = width / 2 - 145;
        addRenderableWidget(Button.builder(Component.literal("Prev"), b -> page = Math.max(0, page - 1)).bounds(left, height - 24, 65, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Next"), b -> page = Math.min(Math.max(0, (lines.size()-1)/visible), page+1)).bounds(left + 70, height - 24, 65, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Full report"), b -> {
            if (minecraft != null && minecraft.player != null) minecraft.player.connection.sendCommand("sovereignty inspect " + row.id());
            onClose();
        }).bounds(left + 140, height - 24, 85, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Back"), b -> minecraft.setScreenAndShow(new SovereigntyScreen(view))).bounds(left + 230, height - 24, 60, 20).build());
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        graphics.centeredText(font, title, width / 2, 10, 0xFFFFFFFF);
        for (int i = 0; i < visible && page * visible + i < lines.size(); i++)
            graphics.text(font, lines.get(page * visible + i), 15, 30 + i*12, 0xFFE0E0E0);
    }
}
