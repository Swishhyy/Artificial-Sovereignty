package com.swishhyy.artificialsovereignty.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Paged list of entries with a Remove button each and an Add box underneath, for protected areas and
 * allowed dimensions. Text is checked against {@code addPattern} before it is sent; the server
 * command validates it again and checks the operator's permission.
 */
public final class ListEditorScreen extends Screen {
    private static final int MARGIN = 10;
    private static final int MAX_WIDTH = 360;
    private static final int ROW = 24;
    private static final int BUTTON_HEIGHT = 20;
    private static final int BUTTON_WIDTH = 60;
    private static final int GAP = 3;
    private static final int TOP = 24;
    private static final int MAX_INPUT_CHARS = 96;
    private static final int TEXT_COLOR = 0xFFFFFFFF;

    /** An optional extra footer action, such as "Allow all". */
    public record Extra(String label, Runnable run) {}

    private record Label(String text, int x, int y, int width) {}

    private final Screen parent;
    private final Map<String, String> entries;
    private final Consumer<String> remove;
    private final String addHint;
    private final Pattern addPattern;
    private final Consumer<String> add;
    private final Extra extra;
    private final List<Label> labels = new ArrayList<>();
    private String status = "";
    private int page;

    public ListEditorScreen(Screen parent, String title, Map<String, String> entries, Consumer<String> remove,
                            String addHint, Pattern addPattern, Consumer<String> add, Extra extra) {
        super(Component.literal(title));
        this.parent = parent;
        this.entries = entries;
        this.remove = remove;
        this.addHint = addHint;
        this.addPattern = addPattern;
        this.add = add;
        this.extra = extra;
    }

    @Override protected void init() {
        labels.clear();
        int contentWidth = Math.min(width - 2 * MARGIN, MAX_WIDTH);
        int left = (width - contentWidth) / 2;
        int perPage = Math.max(1, (height - TOP - 3 * ROW - MARGIN) / ROW);
        var shown = new ArrayList<>(entries.entrySet());
        int pages = Math.max(1, (shown.size() + perPage - 1) / perPage);
        page = Math.max(0, Math.min(page, pages - 1));
        int y = TOP;
        for (int i = page * perPage; i < Math.min(shown.size(), (page + 1) * perPage); i++) {
            String key = shown.get(i).getKey();
            labels.add(new Label(shown.get(i).getValue(), left, y + 6, contentWidth - BUTTON_WIDTH - GAP));
            addRenderableWidget(Button.builder(Component.literal("Remove"), b -> {
                remove.accept(key);
                onClose();
            }).bounds(left + contentWidth - BUTTON_WIDTH, y, BUTTON_WIDTH, BUTTON_HEIGHT).build());
            y += ROW;
        }
        if (shown.isEmpty()) labels.add(new Label("None.", left, y + 6, contentWidth));
        int bottom = height - ROW;
        EditBox input = new EditBox(font, left, bottom - ROW, contentWidth - BUTTON_WIDTH - GAP, BUTTON_HEIGHT, Component.literal(addHint));
        input.setHint(Component.literal(addHint));
        input.setMaxLength(MAX_INPUT_CHARS);
        addRenderableWidget(input);
        addRenderableWidget(Button.builder(Component.literal("Add"), b -> {
            String text = input.getValue().strip();
            if (!addPattern.matcher(text).matches()) {
                status = "Expected: " + addHint;
                return;
            }
            add.accept(text);
            onClose();
        }).bounds(left + contentWidth - BUTTON_WIDTH, bottom - ROW, BUTTON_WIDTH, BUTTON_HEIGHT).build());
        int buttons = extra == null ? 3 : 4;
        int buttonWidth = (contentWidth - (buttons - 1) * GAP) / buttons;
        List<Button> footer = new ArrayList<>();
        Button previous = Button.builder(Component.literal("Prev"), b -> { page--; rebuildWidgets(); }).build();
        previous.active = page > 0;
        footer.add(previous);
        footer.add(Button.builder(Component.literal("Back"), b -> onClose()).build());
        if (extra != null) footer.add(Button.builder(Component.literal(extra.label()), b -> { extra.run().run(); onClose(); }).build());
        Button next = Button.builder(Component.literal("Next"), b -> { page++; rebuildWidgets(); }).build();
        next.active = page < pages - 1;
        footer.add(next);
        for (int i = 0; i < footer.size(); i++) {
            Button button = footer.get(i);
            button.setRectangle(buttonWidth, BUTTON_HEIGHT, left + i * (buttonWidth + GAP), bottom);
            addRenderableWidget(button);
        }
    }

    @Override public void onClose() { minecraft.setScreenAndShow(parent); }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        graphics.centeredText(font, title, width / 2, 8, TEXT_COLOR);
        for (Label label : labels) graphics.text(font, font.plainSubstrByWidth(label.text(), label.width()), label.x(), label.y(), TEXT_COLOR);
        if (!status.isEmpty()) graphics.text(font, font.plainSubstrByWidth(status, width - 2 * MARGIN), MARGIN, height - 2 * ROW - 12, TEXT_COLOR);
    }
}
