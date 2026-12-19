package com.swishhyy.artificialsovereignty.client;

import com.swishhyy.artificialsovereignty.client.gui.RowList;
import com.swishhyy.artificialsovereignty.players.PlayerView;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * A player's read-only view of one kingdom, opened with /kingdom screen: identity, ruler, laws, own
 * standing, citizenship, taxes, offers, contracts, petitions, warnings, diplomacy and conversation.
 * Everything shown came from the server already limited to what this player may see.
 */
final class KingdomScreen extends Screen {
    private static final int MARGIN = 15;
    private static final int TOP = 26;
    private static final int BUTTON_WIDTH = 80;
    private static final int BUTTON_HEIGHT = 20;
    private static final int MIN_WRAP_WIDTH = 80;
    private static final int HEADING_COLOR = 0xFFFFE080;
    private static final int TEXT_COLOR = 0xFFE0E0E0;
    private static final String INDENT = "  ";

    private record Line(String text, int color) {}

    private final PlayerView view;
    private List<Line> lines = List.of();
    private int scroll;
    private int visible;

    KingdomScreen(PlayerView view) {
        super(Component.literal(view.title() + " (" + view.kingdom() + ")"));
        this.view = view;
    }

    @Override protected void init() {
        int wrapWidth = Math.max(MIN_WRAP_WIDTH, width - 2 * MARGIN);
        List<Line> wrapped = new ArrayList<>();
        for (PlayerView.Section section : view.sections()) {
            wrapped.add(new Line(section.title(), HEADING_COLOR));
            for (String line : section.lines()) {
                String remaining = INDENT + line;
                while (!remaining.isEmpty()) {
                    String part = font.plainSubstrByWidth(remaining, wrapWidth);
                    if (part.length() <= INDENT.length()) break;
                    wrapped.add(new Line(part, TEXT_COLOR));
                    remaining = remaining.length() > part.length() ? INDENT + remaining.substring(part.length()) : "";
                }
            }
        }
        lines = List.copyOf(wrapped);
        visible = Math.max(1, (height - TOP - 2 * BUTTON_HEIGHT) / RowList.LINE_HEIGHT);
        scroll = Math.max(0, Math.min(scroll, lines.size() - visible));
        addRenderableWidget(Button.builder(Component.literal("Close"), b -> onClose())
            .bounds((width - BUTTON_WIDTH) / 2, height - BUTTON_HEIGHT - 4, BUTTON_WIDTH, BUTTON_HEIGHT).build());
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.max(0, Math.min(Math.max(0, lines.size() - visible), scroll - (int) Math.signum(scrollY)));
        return true;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        graphics.centeredText(font, font.plainSubstrByWidth(title.getString(), width - 2 * MARGIN), width / 2, 10, 0xFFFFFFFF);
        for (int i = 0; i < visible && scroll + i < lines.size(); i++) {
            Line line = lines.get(scroll + i);
            graphics.text(font, line.text(), MARGIN, TOP + i * RowList.LINE_HEIGHT, line.color());
        }
    }
}
