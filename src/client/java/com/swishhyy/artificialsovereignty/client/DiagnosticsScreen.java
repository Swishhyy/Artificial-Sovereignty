package com.swishhyy.artificialsovereignty.client;

import com.swishhyy.artificialsovereignty.client.gui.RowList;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Full, wrapped text of one panel row, for values too long for the list. */
final class DiagnosticsScreen extends Screen {
    private static final int MARGIN = 15;
    private static final int TOP = 26;
    private static final int BUTTON_WIDTH = 80;
    private static final int BUTTON_HEIGHT = 20;
    private static final int MIN_WRAP_WIDTH = 80;
    private final Screen parent;
    private final String text;
    private List<String> lines = List.of();
    private int scroll;
    private int visible;

    DiagnosticsScreen(Screen parent, String title, String text) {
        super(Component.literal(title));
        this.parent = parent;
        this.text = text;
    }

    @Override protected void init() {
        List<String> wrapped = new ArrayList<>();
        for (String source : text.split("\n")) {
            String remaining = source;
            while (!remaining.isEmpty()) {
                String part = font.plainSubstrByWidth(remaining, Math.max(MIN_WRAP_WIDTH, width - 2 * MARGIN));
                if (part.isEmpty()) break;
                wrapped.add(part);
                remaining = remaining.substring(part.length());
            }
            if (source.isEmpty()) wrapped.add("");
        }
        lines = List.copyOf(wrapped);
        visible = Math.max(1, (height - TOP - 2 * BUTTON_HEIGHT) / RowList.LINE_HEIGHT);
        scroll = Math.max(0, Math.min(scroll, lines.size() - visible));
        addRenderableWidget(Button.builder(Component.literal("Back"), b -> onClose())
            .bounds((width - BUTTON_WIDTH) / 2, height - BUTTON_HEIGHT - 4, BUTTON_WIDTH, BUTTON_HEIGHT).build());
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.max(0, Math.min(Math.max(0, lines.size() - visible), scroll - (int) Math.signum(scrollY)));
        return true;
    }

    @Override public void onClose() { minecraft.setScreenAndShow(parent); }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        graphics.centeredText(font, font.plainSubstrByWidth(title.getString(), width - 2 * MARGIN), width / 2, 10, 0xFFFFFFFF);
        for (int i = 0; i < visible && scroll + i < lines.size(); i++)
            graphics.text(font, lines.get(scroll + i), MARGIN, TOP + i * RowList.LINE_HEIGHT, 0xFFE0E0E0);
    }
}
