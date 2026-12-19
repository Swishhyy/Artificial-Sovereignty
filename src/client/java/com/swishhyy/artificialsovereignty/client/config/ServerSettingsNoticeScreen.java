package com.swishhyy.artificialsovereignty.client.config;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Shown instead of the local editor while a world is open: the running server (integrated or remote)
 * owns its settings in memory, so the client never writes files or reads server values here. The
 * operator panel button sends the existing permission-checked command; the server answers with its
 * redacted panel, or refuses.
 */
final class ServerSettingsNoticeScreen extends Screen {
    private static final int MARGIN = 15;
    private static final int MAX_WIDTH = 360;
    private static final int TOP = 30;
    private static final int BUTTON_WIDTH = 150;
    private static final int BUTTON_HEIGHT = 20;
    private static final int GAP = 4;
    private static final int TITLE_COLOR = 0xFFFFFFFF;
    private static final int TEXT_COLOR = 0xFFE0E0E0;
    private static final String PANEL_COMMAND = "sovereignty panel";
    private static final String EXPLANATION = "A world is open, so its server owns the Artificial Sovereignty settings. "
        + "Files edited here would be overwritten by the running server, so this screen does not edit them.\n\n"
        + "Use the operator panel instead: it needs operator permission on this server, every change is checked "
        + "there, and API keys never leave the server (only whether a key variable is set).\n\n"
        + "To edit the local files of this installation, leave the world and open this screen from the title screen's "
        + "Mods menu. Those files apply when a singleplayer world next starts.";

    private final Screen parent;

    ServerSettingsNoticeScreen(Screen parent) {
        super(Component.literal("Artificial Sovereignty settings"));
        this.parent = parent;
    }

    @Override protected void init() {
        int y = height - BUTTON_HEIGHT - MARGIN;
        Button panel = Button.builder(Component.literal("Open operator panel"), b -> {
            minecraft.setScreenAndShow(null);
            minecraft.player.connection.sendCommand(PANEL_COMMAND);
        }).bounds(width / 2 - BUTTON_WIDTH - GAP / 2, y, BUTTON_WIDTH, BUTTON_HEIGHT).build();
        panel.active = minecraft.player != null;
        addRenderableWidget(panel);
        addRenderableWidget(Button.builder(Component.literal("Back"), b -> onClose())
            .bounds(width / 2 + GAP / 2, y, BUTTON_WIDTH, BUTTON_HEIGHT).build());
    }

    @Override public void onClose() { minecraft.setScreenAndShow(parent); }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        graphics.centeredText(font, title, width / 2, 10, TITLE_COLOR);
        int textWidth = Math.min(width - 2 * MARGIN, MAX_WIDTH);
        graphics.textWithWordWrap(font, Component.literal(EXPLANATION), (width - textWidth) / 2, TOP, textWidth, TEXT_COLOR);
    }
}
