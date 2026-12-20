package com.swishhyy.artificialsovereignty.client.config;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Paged list of the models an endpoint offered; picking one fills the King's model in the draft. */
final class ModelPickerScreen extends Screen {
    private static final int MARGIN = 10;
    private static final int MAX_WIDTH = 360;
    private static final int ROW = 24;
    private static final int BUTTON_HEIGHT = 20;
    private static final int GAP = 3;
    private static final int TOP = 24;
    private static final int TITLE_COLOR = 0xFFFFFFFF;

    private final Screen parent;
    private final List<String> models;
    private final Consumer<String> pick;
    private int page;

    ModelPickerScreen(Screen parent, String title, List<String> models, Consumer<String> pick) {
        super(Component.literal(title));
        this.parent = parent;
        this.models = List.copyOf(models);
        this.pick = pick;
    }

    @Override protected void init() {
        int contentWidth = Math.min(width - 2 * MARGIN, MAX_WIDTH);
        int left = (width - contentWidth) / 2;
        int perPage = Math.max(1, (height - TOP - ROW - MARGIN) / ROW);
        int pages = Math.max(1, (models.size() + perPage - 1) / perPage);
        page = Math.max(0, Math.min(page, pages - 1));
        int y = TOP;
        for (int i = page * perPage; i < Math.min(models.size(), (page + 1) * perPage); i++) {
            String model = models.get(i);
            addRenderableWidget(Button.builder(Component.literal(model), b -> {
                pick.accept(model);
                onClose();
            }).bounds(left, y, contentWidth, BUTTON_HEIGHT).build());
            y += ROW;
        }
        int bottom = height - ROW;
        int third = (contentWidth - 2 * GAP) / 3;
        Button previous = Button.builder(Component.literal("Prev"), b -> { page--; rebuildWidgets(); })
            .bounds(left, bottom, third, BUTTON_HEIGHT).build();
        previous.active = page > 0;
        addRenderableWidget(previous);
        addRenderableWidget(Button.builder(Component.literal("Back"), b -> onClose())
            .bounds(left + third + GAP, bottom, third, BUTTON_HEIGHT).build());
        Button next = Button.builder(Component.literal("Next"), b -> { page++; rebuildWidgets(); })
            .bounds(left + 2 * (third + GAP), bottom, third, BUTTON_HEIGHT).build();
        next.active = page < pages - 1;
        addRenderableWidget(next);
    }

    @Override public void onClose() { minecraft.setScreenAndShow(parent); }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        graphics.centeredText(font, font.plainSubstrByWidth(title.getString(), width - 2 * MARGIN), width / 2, 8, TITLE_COLOR);
    }
}
