package com.swishhyy.artificialsovereignty.client.gui;

import com.swishhyy.artificialsovereignty.world.admin.AdminText;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Paged editor for named values. Saving sends the value to an existing server command, which
 * validates it and checks the operator's permission. Reopen the editor to see the values the server kept.
 */
public final class FieldEditorScreen extends Screen {
    private static final int MARGIN = 10;
    private static final int MAX_WIDTH = 360;
    private static final int ROW = 24;
    private static final int BUTTON_HEIGHT = 20;
    private static final int SAVE_WIDTH = 48;
    private static final int GAP = 3;
    private static final int TOP = 24;
    private static final int MAX_VALUE_CHARS = 256;
    private static final String KING_ID_PATTERN = "[a-zA-Z0-9_-]{1,40}";

    /** Optional footer that creates a new King through the server's addking command. */
    public record Creator(String hint, Consumer<String> create) {}

    private record Label(String text, int x, int y, int width) {}

    private final Screen parent;
    private final Map<String, String> values;
    private final BiConsumer<String, String> save;
    private final Creator creator;
    private final List<Label> labels = new ArrayList<>();
    private int page;

    public FieldEditorScreen(Screen parent, String title, Map<String, String> values, BiConsumer<String, String> save, Creator creator) {
        super(Component.literal(title));
        this.parent = parent;
        this.values = values;
        this.save = save;
        this.creator = creator;
    }

    @Override protected void init() {
        labels.clear();
        int contentWidth = Math.min(width - 2 * MARGIN, MAX_WIDTH);
        int left = (width - contentWidth) / 2;
        int labelWidth = contentWidth * 2 / 5;
        int boxWidth = contentWidth - labelWidth - SAVE_WIDTH - 2 * GAP;
        int footerRows = creator == null ? 1 : 2;
        int perPage = Math.max(1, (height - TOP - footerRows * ROW - MARGIN) / ROW);
        var entries = new ArrayList<>(values.entrySet());
        int pages = Math.max(1, (entries.size() + perPage - 1) / perPage);
        page = Math.max(0, Math.min(page, pages - 1));
        int y = TOP;
        for (int i = page * perPage; i < Math.min(entries.size(), (page + 1) * perPage); i++) {
            String name = entries.get(i).getKey();
            String original = entries.get(i).getValue();
            labels.add(new Label(name, left, y + 6, labelWidth - GAP));
            EditBox box = new EditBox(font, left + labelWidth, y, boxWidth, BUTTON_HEIGHT, Component.literal(name));
            box.setMaxLength(MAX_VALUE_CHARS);
            box.setValue(original);
            box.setTooltip(Tooltip.create(Component.literal(name + ": " + original)));
            addRenderableWidget(box);
            addRenderableWidget(Button.builder(Component.literal("Save"), b -> {
                String value = box.getValue();
                // Unchanged values are sent too (reverting an earlier save), and nothing is recorded as saved:
                // the server may reject the value, and the panel shows the server's state after a refresh.
                // A value still holding the redaction marker would overwrite the real secret-bearing value.
                if (value.isBlank() || value.contains(AdminText.REDACTED) || value.chars().anyMatch(Character::isISOControl)) return;
                save.accept(name, value);
            }).bounds(left + labelWidth + boxWidth + GAP, y, SAVE_WIDTH, BUTTON_HEIGHT).build());
            y += ROW;
        }
        int bottom = height - ROW;
        if (creator != null) {
            int addWidth = SAVE_WIDTH;
            EditBox id = new EditBox(font, left, bottom - ROW, contentWidth - addWidth - GAP, BUTTON_HEIGHT, Component.literal(creator.hint()));
            id.setHint(Component.literal(creator.hint()));
            id.setMaxLength(40);
            addRenderableWidget(id);
            addRenderableWidget(Button.builder(Component.literal("Add"), b -> {
                if (id.getValue().matches(KING_ID_PATTERN)) creator.create().accept(id.getValue());
            }).bounds(left + contentWidth - addWidth, bottom - ROW, addWidth, BUTTON_HEIGHT).build());
        }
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

    @Override public boolean isPauseScreen() { return false; }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        graphics.centeredText(font, title, width / 2, 8, 0xFFFFFFFF);
        for (Label label : labels) graphics.text(font, font.plainSubstrByWidth(label.text(), label.width()), label.x(), label.y(), 0xFFFFFFFF);
    }
}
