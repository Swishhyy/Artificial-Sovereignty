package com.swishhyy.artificialsovereignty.client;

import com.swishhyy.artificialsovereignty.client.gui.AdminPanelState;
import com.swishhyy.artificialsovereignty.client.gui.FieldEditorScreen;
import com.swishhyy.artificialsovereignty.client.gui.TemplateGraphScreen;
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
 * Paged operator panel. Every page is fetched from the server on demand and refreshed every few seconds; actions run
 * the existing permission-checked /sovereignty commands. Choices with several options open as a dropdown that
 * temporarily takes the list's place, so no widgets overlap at any GUI scale. Settings are edited in Mod Menu or the
 * config files, not here.
 */
final class SovereigntyScreen extends Screen {
    private static final int MARGIN = 10;
    private static final int MAX_WIDTH = 420;
    private static final int MIN_TAB_WIDTH = 64;
    private static final int ROW = 24;
    private static final int BUTTON_HEIGHT = 20;
    private static final int GAP = 3;
    private static final int TOP = 20;
    private static final int APPLY_WIDTH = 50;
    private static final int MAX_CATEGORY_WIDTH = 130;
    private static final int DONE_WIDTH = 120;
    private static final int TITLE_COLOR = 0xFFFFFFFF;
    private static final int STATUS_COLOR = 0xFFA0A0A0;
    private static final int MAX_DAY_DIGITS = 9;
    private static final String DROPDOWN_ARROW = " \u25BE";

    private record Action(String label, Runnable run, boolean active) {
        Action(String label, Runnable run) { this(label, run, true); }
    }

    /** One option of an open dropdown. */
    private record Choice(String label, Runnable pick) {}

    /** The open dropdown's options and the top of its list, or null when none is open. */
    private List<Choice> dropdown;
    private int dropdownTop;
    /** What the controls were built from; a refresh that changes only the rows keeps typed text and focus. */
    private String controlsKey = "";

    private final RowList list = new RowList();
    private int left;
    private int contentWidth;
    private String statusLine = "";

    SovereigntyScreen() {
        super(Component.literal("Artificial Sovereignty"));
    }

    /** A view arrived for some page; redraw when it is the one on screen. */
    void viewArrived(AdminView view) {
        if (AdminPage.parse(view.page()) != AdminPanelState.tab()) return;
        if (controlsKey.equals(controlsKey(view)) && dropdown == null) content(AdminPanelState.tab(), view);
        else rebuildWidgets();
    }

    private static String controlsKey(AdminView view) {
        if (view == null) return "";
        boolean paged = view.offset() > 0 || view.rows().size() < view.total();
        return view.king() + "|" + view.subject() + "|" + view.kingNames() + "|" + view.categories() + "|" + paged + "|" + view.offset();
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
        controlsKey = controlsKey(view);
        int y = tabs(TOP, tab);
        int offset = view == null ? 0 : view.offset();
        int shown = view == null ? 0 : view.rows().size();
        if (view != null && (offset > 0 || offset + shown < view.total())) {
            row(y, new Action("Previous page", () -> page(Math.max(0, offset - Math.max(1, shown))), offset > 0),
                new Action("Next page", () -> page(offset + shown), offset + shown < view.total()));
            y += ROW;
        }
        y = controls(y, tab, view);
        int bottom = height - ROW;
        list.layout(left, y + 2, contentWidth, bottom - RowList.LINE_HEIGHT - y - 4);
        if (dropdown != null) openDropdown(y + 2, bottom - 2);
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
            default -> { return y; }
        }
    }

    private int kingSelector(int y, AdminView view) {
        List<String> ids = view == null ? List.of() : view.kingIds();
        String king = AdminPanelState.king();
        List<Choice> choices = new ArrayList<>();
        for (String id : ids) choices.add(new Choice(kingName(view, id), () -> selectKing(id)));
        Button picker = dropdownButton(king.isEmpty() ? "No Kings configured" : kingName(view, king), choices,
            left, y, contentWidth);
        picker.active = ids.size() > 1;
        picker.setTooltip(Tooltip.create(Component.literal("Config ID: " + king)));
        return y + ROW;
    }

    private static String kingName(AdminView view, String id) {
        String name = view == null ? "" : view.kingNames().getOrDefault(id, "");
        return name.isEmpty() ? id : name;
    }

    /** A button that opens a list of choices in place of the panel's list; choosing closes it. */
    private Button dropdownButton(String label, List<Choice> choices, int x, int y, int buttonWidth) {
        Button button = Button.builder(Component.literal(font.plainSubstrByWidth(label, buttonWidth - 16) + DROPDOWN_ARROW), b -> {
            dropdown = dropdown == null ? choices : null;
            dropdownTop = y + ROW;
            rebuildWidgets();
        }).bounds(x, y, buttonWidth, BUTTON_HEIGHT).build();
        addRenderableWidget(button);
        return button;
    }

    private void openDropdown(int top, int bottom) {
        int y = Math.max(top, dropdownTop);
        for (Choice choice : dropdown) {
            if (y + BUTTON_HEIGHT > bottom) break;
            addRenderableWidget(Button.builder(Component.literal(font.plainSubstrByWidth(choice.label(), contentWidth - 8)), b -> {
                dropdown = null;
                choice.pick().run();
                rebuildWidgets();
            }).bounds(left, y, contentWidth, BUTTON_HEIGHT).build());
            y += BUTTON_HEIGHT + 1;
        }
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
        List<Choice> kinds = new ArrayList<>();
        for (String category : categories)
            kinds.add(new Choice(eventKind(category), () -> { AdminPanelState.journalCategory(category); page(0); }));
        dropdownButton(eventKind(AdminPanelState.journalCategory()), kinds, left + boxWidth + GAP, y, categoryWidth)
            .setTooltip(Tooltip.create(Component.literal("Show one kind of event")));
        Button more = Button.builder(Component.literal(AdminPanelState.journalMoreFilters() ? "Less" : "More"), b -> {
            AdminPanelState.toggleJournalMoreFilters();
            rebuildWidgets();
        }).bounds(left + contentWidth - 2 * APPLY_WIDTH - GAP, y, APPLY_WIDTH, BUTTON_HEIGHT).build();
        more.setTooltip(Tooltip.create(Component.literal("Importance, day range and citizen filters")));
        addRenderableWidget(more);
        addRenderableWidget(Button.builder(Component.literal("Apply"), b -> page(0))
            .bounds(left + contentWidth - APPLY_WIDTH, y, APPLY_WIDTH, BUTTON_HEIGHT).build());
    }

    private static String eventKind(String category) {
        return category.isEmpty() ? "All events" : com.swishhyy.artificialsovereignty.world.admin.JournalText.label(category);
    }

    /** Importance, day range and citizen filters; Apply on the row above sends them. */
    private void journalRange(int y) {
        int cell = (contentWidth - 3 * GAP) / 4;
        String importance = AdminPanelState.journalImportance();
        List<Choice> levels = new ArrayList<>();
        for (String level : AdminPanelState.IMPORTANCE)
            levels.add(new Choice(level.isEmpty() ? "Any importance" : level, () -> { AdminPanelState.journalImportance(level); page(0); }));
        dropdownButton(importance.isEmpty() ? "Any importance" : importance, levels, left, y, cell);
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

    private void showTemplate(String id) {
        AdminPanelState.template(id);
        list.scrollToTop();
        rebuildWidgets();
        AdminPanelState.request(0);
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
        if (rows.isEmpty()) list.message(emptyText(tab));
        else if (tab == AdminPage.JOURNAL) list.showConsole(rows, font);
        else list.show(rows, font);
        if (view.total() > 0)
            statusLine = "Rows " + (view.offset() + 1) + "-" + (view.offset() + view.rows().size()) + " of " + view.total()
                + (tab == AdminPage.TEMPLATES && view.subject().isEmpty() ? ". Click a job to inspect its behavior graph." : ". Click a row for full text.");
    }

    private static String emptyText(AdminPage tab) {
        return switch (tab) {
            case CITIZENS -> "This kingdom has no citizens yet.";
            case TEMPLATES -> "This King has not designed any jobs yet.";
            case BLUEPRINTS -> "This King has not designed any buildings yet.";
            case JOURNAL -> "No events match.";
            default -> "Nothing to show yet.";
        };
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
        dropdown = null;
        AdminPanelState.tab(page);
        list.scrollToTop();
        rebuildWidgets();
        AdminPanelState.request(0);
    }

    private void page(int offset) {
        list.scrollToTop();
        AdminPanelState.request(offset);
    }

    private void selectKing(String id) {
        AdminPanelState.king(id);
        AdminPanelState.template("");
        list.scrollToTop();
        rebuildWidgets();
        if (AdminPanelState.tab() != AdminPage.KINGS) AdminPanelState.request(0);
        rebuildWidgets();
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
        if (dropdown != null) {
            dropdown = null;
            rebuildWidgets();
            return true;
        }
        AdminView view = AdminPanelState.view(AdminPanelState.tab());
        if (AdminPanelState.tab() == AdminPage.TEMPLATES && AdminPanelState.template().isEmpty() && view != null && view.subject().isEmpty()) {
            String id = list.idAt(event.x(), event.y());
            if (id != null && !id.isEmpty()) {
                showTemplate(id);
                return true;
            }
        }
        String teleport = list.teleportAt(event.x(), event.y());
        if (teleport != null) {
            // Typed into the chat box, not sent: the operator reads it and presses Enter themselves.
            minecraft.setScreenAndShow(new net.minecraft.client.gui.screens.ChatScreen(teleport, false));
            return true;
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
        if (dropdown == null) list.extract(graphics, font, mouseX, mouseY);
        graphics.text(font, font.plainSubstrByWidth(statusLine, contentWidth), left, height - ROW - RowList.LINE_HEIGHT, STATUS_COLOR);
    }
}
