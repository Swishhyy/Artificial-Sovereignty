package com.swishhyy.artificialsovereignty.client;

import com.swishhyy.artificialsovereignty.client.gui.AdminPanelState;
import com.swishhyy.artificialsovereignty.client.gui.FieldEditorScreen;
import com.swishhyy.artificialsovereignty.client.gui.RowList;
import com.swishhyy.artificialsovereignty.network.AdminPage;
import com.swishhyy.artificialsovereignty.network.AdminView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Paged operator panel. Every page is fetched from the server on demand; actions run the existing
 * permission-checked /sovereignty commands. Rows wrap into tab rows and a scrolling list so no
 * widgets overlap at any GUI scale.
 */
final class SovereigntyScreen extends Screen {
    private static final int MARGIN = 10;
    private static final int MAX_WIDTH = 420;
    private static final int MIN_TAB_WIDTH = 64;
    private static final int ROW = 24;
    private static final int BUTTON_HEIGHT = 20;
    private static final int GAP = 3;
    private static final int TOP = 20;
    private static final int ARROW_WIDTH = 24;
    private static final int APPLY_WIDTH = 50;
    private static final int MAX_CATEGORY_WIDTH = 110;
    private static final int DONE_WIDTH = 120;
    private static final int TITLE_COLOR = 0xFFFFFFFF;
    private static final int STATUS_COLOR = 0xFFA0A0A0;

    private record Action(String label, Runnable run, boolean active) {
        Action(String label, Runnable run) { this(label, run, true); }
    }

    private final RowList list = new RowList();
    private int left;
    private int contentWidth;
    private String statusLine = "";

    SovereigntyScreen() {
        super(Component.literal("Artificial Sovereignty"));
    }

    /** A view arrived for some page; redraw when it is the one on screen. */
    void viewArrived(AdminView view) {
        if (AdminPage.parse(view.page()) == AdminPanelState.tab()) rebuildWidgets();
    }

    @Override public void added() {
        AdminView current = AdminPanelState.view(AdminPanelState.tab());
        AdminPanelState.request(current == null ? 0 : current.offset());
    }

    @Override protected void init() {
        contentWidth = Math.min(width - 2 * MARGIN, MAX_WIDTH);
        left = (width - contentWidth) / 2;
        AdminPage tab = AdminPanelState.tab();
        AdminView view = AdminPanelState.view(tab);
        int y = tabs(TOP, tab);
        int offset = view == null ? 0 : view.offset();
        int shown = view == null ? 0 : view.rows().size();
        int auto = AdminPanelState.autoRefreshSeconds();
        row(y, new Action("Refresh", () -> AdminPanelState.request(offset)),
            new Action(auto == 0 ? "Auto: off" : "Auto: " + auto + "s", () -> { AdminPanelState.cycleAutoRefresh(); rebuildWidgets(); }),
            new Action("Prev", () -> page(Math.max(0, offset - Math.max(1, shown))), offset > 0),
            new Action("Next", () -> page(offset + shown), view != null && offset + shown < view.total()));
        y += ROW;
        y = controls(y, tab, view);
        int bottom = height - ROW;
        list.layout(left, y + 2, contentWidth, bottom - RowList.LINE_HEIGHT - y - 4);
        content(tab, view);
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
            .bounds((width - Math.min(contentWidth, DONE_WIDTH)) / 2, bottom, Math.min(contentWidth, DONE_WIDTH), BUTTON_HEIGHT).build());
    }

    private int tabs(int y, AdminPage current) {
        AdminPage[] pages = AdminPage.values();
        int perRow = Math.max(1, Math.min(pages.length, (contentWidth + GAP) / (MIN_TAB_WIDTH + GAP)));
        int tabWidth = (contentWidth - (perRow - 1) * GAP) / perRow;
        for (int i = 0; i < pages.length; i++) {
            AdminPage page = pages[i];
            Button button = Button.builder(Component.literal(page.label()), b -> switchTab(page))
                .bounds(left + (i % perRow) * (tabWidth + GAP), y + (i / perRow) * ROW, tabWidth, BUTTON_HEIGHT).build();
            button.active = page != current;
            addRenderableWidget(button);
        }
        return y + (pages.length + perRow - 1) / perRow * ROW;
    }

    private int controls(int y, AdminPage tab, AdminView view) {
        switch (tab) {
            case KINGS -> {
                y = kingSelector(y, view);
                AdminView.Row king = selectedKing(view);
                boolean enabled = king != null && "true".equals(king.fields().get("enabled"));
                row(y, new Action(enabled ? "Disable" : "Enable",
                        () -> command("configure " + AdminPanelState.king() + " enabled " + !enabled), king != null),
                    new Action("Edit / add", () -> minecraft.setScreenAndShow(kingEditor(king))),
                    new Action("Review all", () -> command("review")));
                return y + ROW;
            }
            case CITIZENS, TEMPLATES -> { return kingSelector(y, view); }
            case JOURNAL -> {
                y = kingSelector(y, view);
                journalFilters(y, view);
                return y + ROW;
            }
            case SETTINGS -> {
                Map<String, Map<String, String>> settings = view == null ? Map.of() : view.settings();
                row(y, settingsAction("Rules", "rules", settings), settingsAction("Limits", "limits", settings),
                    settingsAction("World", "world", settings));
                return y + ROW;
            }
            default -> { return y; }
        }
    }

    private int kingSelector(int y, AdminView view) {
        List<String> ids = view == null ? List.of() : view.kingIds();
        String king = AdminPanelState.king();
        Button previous = Button.builder(Component.literal("<"), b -> selectKing(ids, -1)).bounds(left, y, ARROW_WIDTH, BUTTON_HEIGHT).build();
        Button label = Button.builder(Component.literal(king.isEmpty() ? "No Kings configured" : "King " + king), b -> {})
            .bounds(left + ARROW_WIDTH + GAP, y, contentWidth - 2 * (ARROW_WIDTH + GAP), BUTTON_HEIGHT).build();
        Button next = Button.builder(Component.literal(">"), b -> selectKing(ids, 1))
            .bounds(left + contentWidth - ARROW_WIDTH, y, ARROW_WIDTH, BUTTON_HEIGHT).build();
        previous.active = next.active = ids.size() > 1;
        label.active = false;
        label.setTooltip(Tooltip.create(Component.literal(king)));
        addRenderableWidget(previous);
        addRenderableWidget(label);
        addRenderableWidget(next);
        return y + ROW;
    }

    private void journalFilters(int y, AdminView view) {
        List<String> categories = new ArrayList<>();
        categories.add("");
        if (view != null) categories.addAll(view.categories());
        int categoryWidth = Math.min(MAX_CATEGORY_WIDTH, contentWidth / 3);
        int boxWidth = contentWidth - categoryWidth - APPLY_WIDTH - 2 * GAP;
        EditBox text = new EditBox(font, left, y, boxWidth, BUTTON_HEIGHT, Component.literal("Filter text"));
        text.setMaxLength(com.swishhyy.artificialsovereignty.network.AdminRequest.MAX_TEXT_CHARS);
        text.setValue(AdminPanelState.journalText());
        text.setHint(Component.literal("Filter text"));
        text.setResponder(AdminPanelState::journalText);
        addRenderableWidget(text);
        String category = AdminPanelState.journalCategory();
        Button cycle = Button.builder(Component.literal(category.isEmpty() ? "All categories" : category), b -> {
            int index = Math.max(0, categories.indexOf(AdminPanelState.journalCategory()));
            AdminPanelState.journalCategory(categories.get((index + 1) % categories.size()));
            page(0);
        }).bounds(left + boxWidth + GAP, y, categoryWidth, BUTTON_HEIGHT).build();
        cycle.setTooltip(Tooltip.create(Component.literal("Category: " + (category.isEmpty() ? "all" : category))));
        addRenderableWidget(cycle);
        addRenderableWidget(Button.builder(Component.literal("Apply"), b -> page(0))
            .bounds(left + contentWidth - APPLY_WIDTH, y, APPLY_WIDTH, BUTTON_HEIGHT).build());
    }

    private Action settingsAction(String label, String scope, Map<String, Map<String, String>> settings) {
        Map<String, String> values = settings.get(scope);
        return new Action(label, () -> minecraft.setScreenAndShow(new FieldEditorScreen(this, label + " settings",
            new LinkedHashMap<>(values), (field, value) -> command("setting " + scope + " " + field + " " + value), null)),
            values != null);
    }

    private Screen kingEditor(AdminView.Row king) {
        var creator = new FieldEditorScreen.Creator("New King ID", id -> command("addking " + id));
        Map<String, String> values = king == null ? new LinkedHashMap<>() : new LinkedHashMap<>(king.editable());
        String id = AdminPanelState.king();
        return new FieldEditorScreen(this, king == null ? "Add a King" : "King " + id, values,
            (field, value) -> command("configure " + id + " " + field + " " + value), creator);
    }

    private AdminView.Row selectedKing(AdminView view) {
        if (view == null) return null;
        return view.rows().stream().filter(r -> r.id().equals(AdminPanelState.king())).findFirst().orElse(null);
    }

    private void content(AdminPage tab, AdminView view) {
        statusLine = "";
        if (view == null) {
            list.message("Loading...");
            return;
        }
        List<AdminView.Row> rows = view.rows();
        if (tab == AdminPage.SETTINGS) {
            rows = new ArrayList<>();
            for (var scope : view.settings().entrySet())
                rows.add(new AdminView.Row(scope.getKey(), scope.getKey(), scope.getValue() == null ? Map.of() : scope.getValue(), Map.of()));
        }
        if (rows.isEmpty()) list.message("Nothing to show.");
        else list.show(rows);
        if (view.total() > 0 && tab != AdminPage.SETTINGS)
            statusLine = "Rows " + (view.offset() + 1) + "-" + (view.offset() + view.rows().size()) + " of " + view.total()
                + ". Click a row for full text.";
    }

    private void row(int y, Action... actions) {
        int buttonWidth = (contentWidth - (actions.length - 1) * GAP) / actions.length;
        for (int i = 0; i < actions.length; i++) {
            Action action = actions[i];
            Button button = Button.builder(Component.literal(action.label()), b -> action.run().run())
                .bounds(left + i * (buttonWidth + GAP), y, buttonWidth, BUTTON_HEIGHT).build();
            button.active = action.active();
            addRenderableWidget(button);
        }
    }

    private void switchTab(AdminPage page) {
        AdminPanelState.tab(page);
        list.scrollToTop();
        rebuildWidgets();
        AdminPanelState.request(0);
    }

    private void page(int offset) {
        list.scrollToTop();
        AdminPanelState.request(offset);
    }

    private void selectKing(List<String> ids, int delta) {
        if (ids.isEmpty()) return;
        int index = Math.max(0, ids.indexOf(AdminPanelState.king()));
        AdminPanelState.king(ids.get(Math.floorMod(index + delta, ids.size())));
        list.scrollToTop();
        rebuildWidgets();
        if (AdminPanelState.tab() != AdminPage.KINGS) AdminPanelState.request(0);
    }

    /** Runs an existing operator command, which re-checks permission, then refreshes the open page. */
    private void command(String command) {
        if (minecraft.player == null) return;
        minecraft.player.connection.sendCommand("sovereignty " + command);
        AdminView view = AdminPanelState.view(AdminPanelState.tab());
        AdminPanelState.request(view == null ? 0 : view.offset());
    }

    @Override public void tick() {
        super.tick();
        AdminPanelState.tick();
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        String detail = list.detailAt(event.x(), event.y());
        if (detail == null) return false;
        minecraft.setScreenAndShow(new DiagnosticsScreen(this, detail.lines().findFirst().orElse(""), detail));
        return true;
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!list.contains(mouseX, mouseY)) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        list.scrollBy(-(int) Math.signum(scrollY));
        return true;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        graphics.centeredText(font, title, width / 2, 6, TITLE_COLOR);
        int mouseX = (int) minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
        int mouseY = (int) minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
        list.extract(graphics, font, mouseX, mouseY);
        graphics.text(font, font.plainSubstrByWidth(statusLine, contentWidth), left, height - ROW - RowList.LINE_HEIGHT, STATUS_COLOR);
    }
}
