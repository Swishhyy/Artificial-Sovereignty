package com.swishhyy.artificialsovereignty.client;

import com.swishhyy.artificialsovereignty.client.gui.AdminPanelState;
import com.swishhyy.artificialsovereignty.client.gui.FieldEditorScreen;
import com.swishhyy.artificialsovereignty.client.gui.ListEditorScreen;
import com.swishhyy.artificialsovereignty.client.gui.TemplateGraphScreen;
import com.swishhyy.artificialsovereignty.client.gui.RowList;
import com.swishhyy.artificialsovereignty.network.AdminPage;
import com.swishhyy.artificialsovereignty.network.AdminView;
import com.swishhyy.artificialsovereignty.world.admin.AdminSnapshotBuilder;
import com.swishhyy.artificialsovereignty.world.admin.SettingsScopes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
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
    private static final int SETTINGS_PER_ROW = 4;
    private static final int MAX_DAY_DIGITS = 9;
    private static final Pattern DIMENSION = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Pattern PROTECTED_AREA = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+ -?\\d{1,8} -?\\d{1,8} \\d{1,5}");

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
                String id = AdminPanelState.king();
                row(y, new Action(enabled ? "Disable" : "Enable",
                        () -> command("configure " + id + " enabled " + !enabled), king != null),
                    new Action("Edit / add", () -> minecraft.setScreenAndShow(kingEditor(king))),
                    new Action("Review", () -> command("review " + id), enabled),
                    new Action("Review all", () -> command("review")),
                    new Action("Inspect", () -> switchTab(AdminPage.CIVILIZATION), king != null));
                return y + ROW;
            }
            case PROVIDERS -> {
                y = kingSelector(y, view);
                String id = AdminPanelState.king();
                row(y, new Action("Test connection", () -> command("provider " + id + " test"), !id.isEmpty()),
                    new Action("Health to chat", () -> command("provider " + id + " health"), !id.isEmpty()));
                return y + ROW;
            }
            case CITIZENS, CIVILIZATION, BLUEPRINTS -> { return kingSelector(y, view); }
            case TEMPLATES -> {
                y = kingSelector(y, view);
                String template = AdminPanelState.template();
                if (template.isEmpty()) return y;
                boolean ready = view != null && template.equals(view.subject());
                row(y, new Action("All jobs", () -> showTemplate("")),
                    new Action("Draw graph", () -> minecraft.setScreenAndShow(new TemplateGraphScreen(this, template, view)), ready));
                return y + ROW;
            }
            case JOURNAL -> {
                y = kingSelector(y, view);
                journalFilters(y, view);
                if (!AdminPanelState.journalMoreFilters()) return y + ROW;
                journalRange(y + ROW);
                return y + 2 * ROW;
            }
            case SETTINGS -> { return settingsControls(y, view == null ? Map.of() : view.settings()); }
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
        int boxWidth = contentWidth - categoryWidth - 2 * APPLY_WIDTH - 3 * GAP;
        EditBox text = new EditBox(font, left, y, boxWidth, BUTTON_HEIGHT, Component.literal("Filter text"));
        text.setMaxLength(com.swishhyy.artificialsovereignty.network.AdminRequest.MAX_TEXT_CHARS);
        text.setValue(AdminPanelState.journalText());
        text.setHint(Component.literal("Search events"));
        text.setResponder(AdminPanelState::journalText);
        addRenderableWidget(text);
        String category = AdminPanelState.journalCategory();
        Button cycle = Button.builder(Component.literal(category.isEmpty() ? "All events"
                : com.swishhyy.artificialsovereignty.world.admin.JournalText.label(category)), b -> {
            int index = Math.max(0, categories.indexOf(AdminPanelState.journalCategory()));
            AdminPanelState.journalCategory(categories.get((index + 1) % categories.size()));
            page(0);
        }).bounds(left + boxWidth + GAP, y, categoryWidth, BUTTON_HEIGHT).build();
        cycle.setTooltip(Tooltip.create(Component.literal("Click to show one kind of event: " + (category.isEmpty() ? "all" : category))));
        addRenderableWidget(cycle);
        Button more = Button.builder(Component.literal(AdminPanelState.journalMoreFilters() ? "Less" : "More"), b -> {
            AdminPanelState.toggleJournalMoreFilters();
            rebuildWidgets();
        }).bounds(left + contentWidth - 2 * APPLY_WIDTH - GAP, y, APPLY_WIDTH, BUTTON_HEIGHT).build();
        more.setTooltip(Tooltip.create(Component.literal("Importance, day range and citizen filters")));
        addRenderableWidget(more);
        addRenderableWidget(Button.builder(Component.literal("Apply"), b -> page(0))
            .bounds(left + contentWidth - APPLY_WIDTH, y, APPLY_WIDTH, BUTTON_HEIGHT).build());
    }

    /** Importance, day range and citizen filters; Apply on the row above sends them. */
    private void journalRange(int y) {
        int cell = (contentWidth - 3 * GAP) / 4;
        String importance = AdminPanelState.journalImportance();
        addRenderableWidget(Button.builder(Component.literal(importance.isEmpty() ? "Any importance" : importance), b -> {
            AdminPanelState.cycleJournalImportance();
            page(0);
            rebuildWidgets();
        }).bounds(left, y, cell, BUTTON_HEIGHT).build());
        EditBox from = dayBox(left + cell + GAP, y, cell, "From day", AdminPanelState.journalFromDay());
        EditBox to = dayBox(left + 2 * (cell + GAP), y, cell, "To day", AdminPanelState.journalToDay());
        from.setResponder(text -> AdminPanelState.journalDays(text, to.getValue()));
        to.setResponder(text -> AdminPanelState.journalDays(from.getValue(), text));
        EditBox citizen = new EditBox(font, left + 3 * (cell + GAP), y, contentWidth - 3 * (cell + GAP), BUTTON_HEIGHT, Component.literal("Citizen UUID"));
        citizen.setMaxLength(com.swishhyy.artificialsovereignty.network.AdminRequest.MAX_SUBJECT_CHARS);
        citizen.setValue(AdminPanelState.journalCitizen());
        citizen.setHint(Component.literal("Citizen UUID"));
        citizen.setResponder(text -> AdminPanelState.journalCitizen(text.replaceAll("[^a-zA-Z0-9_-]", "")));
        addRenderableWidget(citizen);
    }

    private EditBox dayBox(int x, int y, int boxWidth, String hint, int day) {
        EditBox box = new EditBox(font, x, y, boxWidth, BUTTON_HEIGHT, Component.literal(hint));
        box.setMaxLength(MAX_DAY_DIGITS);
        box.setValue(day == AdminPanelState.NO_DAY ? "" : Integer.toString(day));
        box.setHint(Component.literal(hint));
        addRenderableWidget(box);
        return box;
    }

    /** One button per settings scope (config.json sections and the other files), then the list editors. */
    private int settingsControls(int y, Map<String, Map<String, String>> settings) {
        List<Action> actions = new ArrayList<>();
        actions.add(settingsAction("Rules", "rules", settings));
        actions.add(settingsAction("Limits", "limits", settings));
        actions.add(settingsAction("World", "world", settings));
        for (var scope : SettingsScopes.FILES) actions.add(settingsAction(capitalized(scope.name()), scope.name(), settings));
        Map<String, String> areas = new LinkedHashMap<>(settings.getOrDefault(AdminSnapshotBuilder.PROTECTED_AREAS, Map.of()));
        areas.remove("more");
        actions.add(new Action("Protected areas", () -> minecraft.setScreenAndShow(new ListEditorScreen(this, "Protected areas", areas,
            index -> command("protect remove " + index), "minecraft:overworld <x> <z> <radius>", PROTECTED_AREA,
            text -> command("protect add " + text), null)), settings.containsKey(AdminSnapshotBuilder.PROTECTED_AREAS)));
        String allowed = settings.getOrDefault(AdminSnapshotBuilder.DIMENSIONS, Map.of()).getOrDefault("allowedDimensions", "all");
        Map<String, String> dimensions = new LinkedHashMap<>();
        if (!allowed.equals("all")) for (String dimension : allowed.split(" ")) dimensions.put(dimension, dimension);
        actions.add(new Action("Dimensions", () -> minecraft.setScreenAndShow(new ListEditorScreen(this,
            dimensions.isEmpty() ? "Dimensions: all allowed; adding one allows only listed ones" : "Allowed dimensions", dimensions,
            dimension -> command("dimension deny " + dimension), "minecraft:the_nether", DIMENSION,
            dimension -> command("dimension allow " + dimension), new ListEditorScreen.Extra("Allow all", () -> command("dimension all")))),
            settings.containsKey(AdminSnapshotBuilder.DIMENSIONS)));
        for (int i = 0; i < actions.size(); i += SETTINGS_PER_ROW) {
            row(y, actions.subList(i, Math.min(actions.size(), i + SETTINGS_PER_ROW)).toArray(Action[]::new));
            y += ROW;
        }
        return y;
    }

    private static String capitalized(String name) {
        return name.isEmpty() ? name : Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    private void showTemplate(String id) {
        AdminPanelState.template(id);
        list.scrollToTop();
        rebuildWidgets();
        AdminPanelState.request(0);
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
        if (tab == AdminPage.TEMPLATES && !AdminPanelState.template().equals(view.subject())) {
            list.message("Loading...");
            return;
        }
        if (tab == AdminPage.SETTINGS) {
            rows = new ArrayList<>();
            for (var scope : view.settings().entrySet())
                rows.add(new AdminView.Row(scope.getKey(), scope.getKey(), scope.getValue() == null ? Map.of() : scope.getValue(), Map.of()));
        }
        if (rows.isEmpty()) list.message("Nothing to show.");
        else if (tab == AdminPage.JOURNAL) list.showConsole(rows, font);
        else list.show(rows);
        if (view.total() > 0 && tab != AdminPage.SETTINGS)
            statusLine = "Rows " + (view.offset() + 1) + "-" + (view.offset() + view.rows().size()) + " of " + view.total()
                + (tab == AdminPage.TEMPLATES && view.subject().isEmpty() ? ". Click a job to inspect its behavior graph." : ". Click a row for full text.");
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
        AdminPanelState.template("");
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
        AdminView view = AdminPanelState.view(AdminPanelState.tab());
        if (AdminPanelState.tab() == AdminPage.TEMPLATES && AdminPanelState.template().isEmpty() && view != null && view.subject().isEmpty()) {
            String id = list.idAt(event.x(), event.y());
            if (id != null && !id.isEmpty()) {
                showTemplate(id);
                return true;
            }
        }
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
