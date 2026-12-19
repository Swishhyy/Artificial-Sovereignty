package com.swishhyy.artificialsovereignty.client.gui;

import com.swishhyy.artificialsovereignty.network.AdminView;
import com.swishhyy.artificialsovereignty.world.admin.TemplateGraph;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Draws one template's states as boxes in columns by distance from the initial state, with
 * orthogonal edge lines coloured by kind. Hovering a state shows its action, edges, worker count and
 * failures. The mouse wheel scrolls a tall graph; the arrow buttons scroll a wide one.
 */
public final class TemplateGraphScreen extends Screen {
    private static final int MARGIN = 10;
    private static final int TOP = 24;
    private static final int COLUMN_WIDTH = 96;
    private static final int COLUMN_GAP = 24;
    private static final int BOX_HEIGHT = 14;
    private static final int SLOT_HEIGHT = 22;
    private static final int TEXT_PADDING = 3;
    private static final int BUTTON_WIDTH = 100;
    private static final int BUTTON_HEIGHT = 20;
    private static final int SCROLL_STEP = 40;
    private static final int TOOLTIP_WIDTH = 240;
    private static final int TITLE_COLOR = 0xFFFFFFFF;
    private static final int BOX_COLOR = 0xC0202020;
    private static final int BOX_BORDER = 0xFFA0A0A0;
    private static final int BUSY_BORDER = 0xFF60D0FF;
    private static final int FAILING_BORDER = 0xFFFF6060;
    private static final int TEXT_COLOR = 0xFFE0E0E0;
    private static final int SUCCESS_COLOR = 0xFF60C060;
    private static final int FAILURE_COLOR = 0xFFD05050;
    private static final int TIMEOUT_COLOR = 0xFFE0A040;
    private static final int CONDITION_COLOR = 0xFF6090F0;
    private static final String LEGEND = "Edges: green success, red failure, orange timeout, blue condition. Blue box: workers here; red box: failures.";

    private record Box(TemplateGraph.Node node, int x, int y) {}

    private final Screen parent;
    private final TemplateGraph graph;
    private final String note;
    private final List<Box> boxes = new ArrayList<>();
    private int scrollX;
    private int scrollY;

    public TemplateGraphScreen(Screen parent, String template, AdminView view) {
        super(Component.literal("Template " + template));
        this.parent = parent;
        this.graph = TemplateGraph.of(view.rows());
        int shown = graph.nodes().size();
        int states = Math.max(0, view.total() - 1);
        this.note = shown < states ? "Showing " + shown + " of " + states + " states; the rest did not fit one page." : "";
    }

    @Override protected void init() {
        layout();
        int y = height - BUTTON_HEIGHT - 4;
        int center = (width - BUTTON_WIDTH) / 2;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> scroll(-SCROLL_STEP, 0))
            .bounds(center - BUTTON_HEIGHT - 4, y, BUTTON_HEIGHT, BUTTON_HEIGHT).build());
        addRenderableWidget(Button.builder(Component.literal("Back"), b -> onClose()).bounds(center, y, BUTTON_WIDTH, BUTTON_HEIGHT).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> scroll(SCROLL_STEP, 0))
            .bounds(center + BUTTON_WIDTH + 4, y, BUTTON_HEIGHT, BUTTON_HEIGHT).build());
    }

    private void layout() {
        boxes.clear();
        for (TemplateGraph.Node node : graph.nodes())
            boxes.add(new Box(node, MARGIN + node.column() * (COLUMN_WIDTH + COLUMN_GAP) - scrollX,
                TOP + 12 + node.slot() * SLOT_HEIGHT - scrollY));
    }

    @Override public void onClose() { minecraft.setScreenAndShow(parent); }

    @Override public boolean isPauseScreen() { return false; }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        scroll((int) -Math.signum(horizontal) * SCROLL_STEP, (int) -Math.signum(vertical) * SCROLL_STEP);
        return true;
    }

    private void scroll(int dx, int dy) {
        int contentWidth = graph.columns() * (COLUMN_WIDTH + COLUMN_GAP) + 2 * MARGIN;
        int tallest = graph.nodes().stream().mapToInt(TemplateGraph.Node::slot).max().orElse(0) + 1;
        int contentHeight = TOP + 12 + tallest * SLOT_HEIGHT + BUTTON_HEIGHT + 8;
        scrollX = Math.max(0, Math.min(Math.max(0, contentWidth - width), scrollX + dx));
        scrollY = Math.max(0, Math.min(Math.max(0, contentHeight - height), scrollY + dy));
        layout();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        graphics.centeredText(font, title, width / 2, 6, TITLE_COLOR);
        graphics.text(font, font.plainSubstrByWidth(note.isEmpty() ? LEGEND : note, width - 2 * MARGIN), MARGIN, TOP - 6, TEXT_COLOR);
        graphics.enableScissor(0, TOP + 4, width, height - BUTTON_HEIGHT - 8);
        Map<String, Box> byId = new HashMap<>();
        for (Box box : boxes) byId.put(box.node().id(), box);
        for (TemplateGraph.Edge edge : graph.edges()) {
            Box from = byId.get(edge.from());
            Box to = byId.get(edge.to());
            if (from != null && to != null) edge(graphics, from, to, color(edge.label()));
        }
        int mouseX = (int) minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
        int mouseY = (int) minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
        Box hovered = null;
        for (Box box : boxes) {
            graphics.fill(box.x(), box.y(), box.x() + COLUMN_WIDTH, box.y() + BOX_HEIGHT, BOX_COLOR);
            graphics.outline(box.x(), box.y(), COLUMN_WIDTH, BOX_HEIGHT, border(box.node()));
            graphics.text(font, font.plainSubstrByWidth(box.node().id(), COLUMN_WIDTH - 2 * TEXT_PADDING),
                box.x() + TEXT_PADDING, box.y() + TEXT_PADDING, TEXT_COLOR);
            if (mouseX >= box.x() && mouseX < box.x() + COLUMN_WIDTH && mouseY >= box.y() && mouseY < box.y() + BOX_HEIGHT) hovered = box;
        }
        graphics.disableScissor();
        if (hovered != null) graphics.setTooltipForNextFrame(font, font.split(Component.literal(detail(hovered.node())), TOOLTIP_WIDTH), mouseX, mouseY);
    }

    /** Right side of the source, across the gap, then to the left side of the target. */
    private static void edge(GuiGraphicsExtractor graphics, Box from, Box to, int color) {
        int startX = from.x() + COLUMN_WIDTH;
        int startY = from.y() + BOX_HEIGHT / 2;
        int endX = to.x();
        int endY = to.y() + BOX_HEIGHT / 2;
        int bendX = startX + COLUMN_GAP / 2;
        graphics.horizontalLine(startX, bendX, startY, color);
        graphics.verticalLine(bendX, Math.min(startY, endY), Math.max(startY, endY), color);
        if (endX >= bendX) {
            graphics.horizontalLine(bendX, endX, endY, color);
        } else {
            // A back edge: run along the top of the target's row and drop into it from the left.
            int leftX = endX - COLUMN_GAP / 3;
            graphics.horizontalLine(leftX, bendX, endY - BOX_HEIGHT / 2 - 2, color);
            graphics.verticalLine(leftX, endY - BOX_HEIGHT / 2 - 2, endY, color);
            graphics.horizontalLine(leftX, endX, endY, color);
        }
    }

    private static int color(String label) {
        return switch (label) {
            case "success" -> SUCCESS_COLOR;
            case "failure" -> FAILURE_COLOR;
            case "timeout" -> TIMEOUT_COLOR;
            default -> CONDITION_COLOR;
        };
    }

    private static int border(TemplateGraph.Node node) {
        if (node.fields().containsKey("failures this revision")) return FAILING_BORDER;
        return "0".equals(node.fields().getOrDefault("workers here", "0")) ? BOX_BORDER : BUSY_BORDER;
    }

    private static String detail(TemplateGraph.Node node) {
        StringBuilder text = new StringBuilder(node.title());
        node.fields().forEach((key, value) -> text.append('\n').append(key).append(": ").append(value));
        return text.toString();
    }
}
