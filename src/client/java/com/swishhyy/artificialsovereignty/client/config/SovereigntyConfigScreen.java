package com.swishhyy.artificialsovereignty.client.config;

import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.client.gui.RowList;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.llm.InferenceClient;
import com.swishhyy.artificialsovereignty.llm.RetryPolicy;
import com.swishhyy.artificialsovereignty.network.AdminView;
import com.swishhyy.artificialsovereignty.world.admin.LocalSettingsDraft;
import com.swishhyy.artificialsovereignty.world.admin.SettingsCategory;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Local settings editor (opened from Mod Menu) for this installation's config/artificial-sovereignty
 * files, used before a world is open. Edits stay in a {@link LocalSettingsDraft} until Save, which
 * validates every changed file and writes none if any is invalid. While a world is open the
 * {@link ServerSettingsNoticeScreen} is shown instead, because the running server owns its settings.
 */
public final class SovereigntyConfigScreen extends Screen {
    private static final int MARGIN = 10;
    private static final int MAX_WIDTH = 420;
    private static final int MIN_TAB_WIDTH = 72;
    private static final int ROW = 24;
    private static final int BUTTON_HEIGHT = 20;
    private static final int GAP = 3;
    private static final int TOP = 20;
    private static final int ARROW_WIDTH = 24;
    private static final int ADD_WIDTH = 60;
    private static final int TITLE_COLOR = 0xFFFFFFFF;
    private static final int HEADING_COLOR = 0xFFFFE080;
    private static final int LABEL_COLOR = 0xFFFFFFFF;
    private static final int STATUS_COLOR = 0xFFA0A0A0;
    private static final int ERROR_COLOR = 0xFFFF6060;
    private static final int VALID_TEXT_COLOR = 0xFFE0E0E0;
    private static final int KING_ID_CHARS = 40;
    private static final int STATUS_CHARS = 300;
    /** Connectivity test and model discovery timeout; they run on the HTTP client's threads, never the render thread. */
    private static final Duration PROBE_TIMEOUT = Duration.ofSeconds(10);
    private static final InferenceClient PROBE = new InferenceClient();
    /** Text fields whose valid values are a short fixed set; the screen cycles through them. */
    private static final Map<String, List<String>> CHOICES = Map.of(
        "provider", List.of("ollama", "openai", "openai_compatible", "anthropic", "gemini", "cli"),
        "deathPolicy", List.of("succession", "collapse"),
        "communication", List.of("instant", "messenger"),
        "membershipMode", List.of("invitation", "allow", "deny"));
    private static final Map<String, String> KING_FIELD_HELP = Map.of(
        "provider", "Model provider. CLI Kings also need a cliCommand, which is set in config.json only.",
        "model", "Model ID at the provider. Discover models lists what the endpoint offers.",
        "endpoint", "HTTP(S) base URL of the provider, without credentials or query.",
        "apiKeyEnvironmentVariable", "NAME of the environment variable holding the API key, never the key itself. "
            + "The key is read from the environment of the game or server process.",
        "enabled", "Disabled Kings make no requests.",
        "deathPolicy", "succession: an heir takes over; collapse: the kingdom ends.");

    private record Field(String key, String value, String defaultValue, String help, Consumer<String> set) {}

    private record Label(String text, int x, int y, int width, int color) {}

    private final Screen parent;
    private final LocalSettingsDraft draft;
    private final RowList diagnostics = new RowList();
    private final List<Label> labels = new ArrayList<>();
    /** Field keys whose box holds text the draft rejected; Save refuses while any is shown. */
    private final java.util.Set<String> rejected = new java.util.HashSet<>();
    private SettingsCategory category = SettingsCategory.GENERAL;
    private String king = "";
    private int page;
    private int left;
    private int contentWidth;
    private String status = "";
    private boolean statusError;
    private int probeTicket;

    private SovereigntyConfigScreen(Screen parent, LocalSettingsDraft draft) {
        super(Component.literal("Artificial Sovereignty settings"));
        this.parent = parent;
        this.draft = draft;
        List<String> ids = draft.kingIds();
        if (!ids.isEmpty()) king = ids.getFirst();
    }

    /** The local editor before a world is open; the server-authority notice while one is. */
    public static Screen create(Screen parent) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null || minecraft.getSingleplayerServer() != null) return new ServerSettingsNoticeScreen(parent);
        return new SovereigntyConfigScreen(parent, LocalSettingsDraft.load(configDirectory()));
    }

    private static Path configDirectory() {
        return FabricLoader.getInstance().getConfigDir().resolve(ArtificialSovereignty.MOD_ID);
    }

    @Override protected void init() {
        labels.clear();
        rejected.clear();
        contentWidth = Math.min(width - 2 * MARGIN, MAX_WIDTH);
        left = (width - contentWidth) / 2;
        int y = tabs(TOP);
        if (!category.kingFields().isEmpty()) y = kingControls(y);
        int bottom = height - ROW;
        int listBottom = bottom - RowList.LINE_HEIGHT - GAP;
        if (category == SettingsCategory.DIAGNOSTICS) {
            diagnostics.layout(left, y + 2, contentWidth, listBottom - y - 2);
            diagnostics.show(diagnosticRows());
        } else {
            fields(y, listBottom);
        }
        footer(bottom);
    }

    private int tabs(int y) {
        SettingsCategory[] categories = SettingsCategory.values();
        int perRow = Math.max(1, Math.min(categories.length, (contentWidth + GAP) / (MIN_TAB_WIDTH + GAP)));
        int tabWidth = (contentWidth - (perRow - 1) * GAP) / perRow;
        for (int i = 0; i < categories.length; i++) {
            SettingsCategory target = categories[i];
            Button tab = Button.builder(Component.literal(target.label()), b -> {
                category = target;
                page = 0;
                rebuildWidgets();
            }).bounds(left + (i % perRow) * (tabWidth + GAP), y + (i / perRow) * ROW, tabWidth, BUTTON_HEIGHT).build();
            tab.active = target != category;
            addRenderableWidget(tab);
        }
        return y + (categories.length + perRow - 1) / perRow * ROW;
    }

    /** King selector, then Add/Remove on the Kingdoms page or Test/Discover on the providers page. */
    private int kingControls(int y) {
        List<String> ids = draft.kingIds();
        if (!ids.contains(king)) king = ids.isEmpty() ? "" : ids.getFirst();
        Button previous = Button.builder(Component.literal("<"), b -> selectKing(ids, -1)).bounds(left, y, ARROW_WIDTH, BUTTON_HEIGHT).build();
        String name = king.isEmpty() ? "No Kings configured"
            : "King " + king + " (" + (ids.indexOf(king) + 1) + "/" + ids.size() + ")";
        Button label = Button.builder(Component.literal(name), b -> {})
            .bounds(left + ARROW_WIDTH + GAP, y, contentWidth - 2 * (ARROW_WIDTH + GAP), BUTTON_HEIGHT).build();
        Button next = Button.builder(Component.literal(">"), b -> selectKing(ids, 1))
            .bounds(left + contentWidth - ARROW_WIDTH, y, ARROW_WIDTH, BUTTON_HEIGHT).build();
        previous.active = next.active = ids.size() > 1;
        label.active = false;
        addRenderableWidget(previous);
        addRenderableWidget(label);
        addRenderableWidget(next);
        y += ROW;
        if (category == SettingsCategory.KINGDOMS) {
            int boxWidth = contentWidth - 2 * (ADD_WIDTH + GAP);
            EditBox id = new EditBox(font, left, y, boxWidth, BUTTON_HEIGHT, Component.literal("New King ID"));
            id.setHint(Component.literal("New King ID"));
            id.setMaxLength(KING_ID_CHARS);
            addRenderableWidget(id);
            Button add = Button.builder(Component.literal("Add"), b -> edit(() -> {
                draft.addKing(id.getValue().strip());
                king = id.getValue().strip();
            }, "Added disabled King " + id.getValue().strip() + "; configure its provider, then enable it."))
                .bounds(left + boxWidth + GAP, y, ADD_WIDTH, BUTTON_HEIGHT).build();
            add.setTooltip(Tooltip.create(Component.literal("Adds a disabled King with the example King's settings.")));
            addRenderableWidget(add);
            Button remove = Button.builder(Component.literal("Remove"), b -> {
                String removed = king;
                edit(() -> draft.removeKing(removed), "Removed King " + removed + " (not saved yet).");
            }).bounds(left + contentWidth - ADD_WIDTH, y, ADD_WIDTH, BUTTON_HEIGHT).build();
            remove.setTooltip(Tooltip.create(Component.literal("Removes the King from config.json. Worlds that already "
                + "hold its kingdom keep their saved state; disabling is the gentler choice.")));
            remove.active = !king.isEmpty();
            addRenderableWidget(remove);
        } else {
            int half = (contentWidth - GAP) / 2;
            Button test = Button.builder(Component.literal("Test connection"), b -> probe(false))
                .bounds(left, y, half, BUTTON_HEIGHT).build();
            test.setTooltip(Tooltip.create(Component.literal("Asks the configured endpoint for its model list "
                + "(no tokens are spent). Uses the unsaved values; CLI Kings are tested in a world.")));
            Button discover = Button.builder(Component.literal("Discover models"), b -> probe(true))
                .bounds(left + half + GAP, y, contentWidth - half - GAP, BUTTON_HEIGHT).build();
            discover.setTooltip(Tooltip.create(Component.literal("Lists the endpoint's models; pick one to set this King's model.")));
            test.active = discover.active = !king.isEmpty();
            addRenderableWidget(test);
            addRenderableWidget(discover);
        }
        return y + ROW;
    }

    private void selectKing(List<String> ids, int delta) {
        if (ids.isEmpty()) return;
        king = ids.get(Math.floorMod(Math.max(0, ids.indexOf(king)) + delta, ids.size()));
        page = 0;
        rebuildWidgets();
    }

    /** One row per heading or field, paged to the space left between the controls and the footer. */
    private void fields(int top, int bottom) {
        List<Object> rows = rows();
        int perPage = Math.max(1, (bottom - top - ROW) / ROW);
        int pages = Math.max(1, (rows.size() + perPage - 1) / perPage);
        page = Math.max(0, Math.min(page, pages - 1));
        int labelWidth = contentWidth * 2 / 5;
        int y = top;
        for (int i = page * perPage; i < Math.min(rows.size(), (page + 1) * perPage); i++) {
            if (rows.get(i) instanceof Field field) {
                labels.add(new Label(field.key(), left, y + 6, labelWidth - GAP, LABEL_COLOR));
                addRenderableWidget(valueWidget(field, left + labelWidth, y, contentWidth - labelWidth));
            } else if (rows.get(i) instanceof Label heading) {
                labels.add(new Label(heading.text(), left, y + 8, contentWidth, heading.color()));
            }
            y += ROW;
        }
        if (pages > 1) {
            int half = (contentWidth - GAP) / 2;
            Button previous = Button.builder(Component.literal("Previous page"), b -> { page--; rebuildWidgets(); })
                .bounds(left, y, half, BUTTON_HEIGHT).build();
            previous.active = page > 0;
            Button next = Button.builder(Component.literal("Next page (" + (page + 1) + "/" + pages + ")"), b -> { page++; rebuildWidgets(); })
                .bounds(left + half + GAP, y, contentWidth - half - GAP, BUTTON_HEIGHT).build();
            next.active = page < pages - 1;
            addRenderableWidget(previous);
            addRenderableWidget(next);
        }
    }

    /** Headings (as {@link Label}) and {@link Field}s of the current page, in display order. */
    private List<Object> rows() {
        List<Object> rows = new ArrayList<>();
        if (!category.kingFields().isEmpty() && !king.isEmpty() && draft.loadError(SettingsCategory.CONFIG_SCOPE) == null) {
            rows.add(heading("King " + king + " (config.json)", SettingsCategory.CONFIG_SCOPE));
            String id = king;
            for (var entry : draft.kingValues(id, category.kingFields()).entrySet()) {
                String help = KING_FIELD_HELP.getOrDefault(entry.getKey(), "");
                if (entry.getKey().equals("apiKeyEnvironmentVariable"))
                    help += " In this game's environment it is " + draft.keyStatus(id) + ".";
                rows.add(new Field("king." + id + "." + entry.getKey(), entry.getValue(), null, help,
                    value -> draft.setKing(id, entry.getKey(), value)));
            }
        }
        for (SettingsCategory.Section section : category.sections()) {
            rows.add(heading(section.label() + " (" + draft.fileName(section.scopeName()) + ")", section.scopeName()));
            Map<String, String> defaults = draft.defaults(section);
            for (var entry : draft.values(section).entrySet())
                rows.add(new Field(section.scopeName() + "." + section.member() + "." + entry.getKey(), entry.getValue(),
                    defaults.get(entry.getKey()), "", value -> draft.set(section, entry.getKey(), value)));
        }
        if (category == SettingsCategory.GENERAL) rows.addFirst(new Label("Files: " + configDirectory(), 0, 0, 0, STATUS_COLOR));
        return rows;
    }

    private Label heading(String text, String scope) {
        String problem = draft.problem(scope);
        return problem == null ? new Label(text, 0, 0, 0, HEADING_COLOR) : new Label(text + ": " + problem, 0, 0, 0, ERROR_COLOR);
    }

    private net.minecraft.client.gui.components.AbstractWidget valueWidget(Field field, int x, int y, int widgetWidth) {
        String name = field.key().substring(field.key().lastIndexOf('.') + 1);
        String tooltip = name + (field.defaultValue() == null ? "" : " (default " + field.defaultValue() + ")")
            + (field.help().isEmpty() ? "" : ". " + field.help());
        List<String> choices = field.value().equals("true") || field.value().equals("false") ? List.of("true", "false") : CHOICES.get(name);
        if (choices != null) {
            Button cycle = Button.builder(Component.literal(field.value()), b -> {
                String next = choices.get((Math.max(0, choices.indexOf(field.value())) + 1) % choices.size());
                edit(() -> field.set().accept(next), "");
            }).bounds(x, y, widgetWidth, BUTTON_HEIGHT).build();
            cycle.setTooltip(Tooltip.create(Component.literal(tooltip + " Choices: " + String.join(", ", choices) + ".")));
            return cycle;
        }
        EditBox box = new EditBox(font, x, y, widgetWidth, BUTTON_HEIGHT, Component.literal(name));
        box.setMaxLength(LocalSettingsDraft.MAX_VALUE_CHARS);
        box.setValue(field.value());
        box.setTooltip(Tooltip.create(Component.literal(tooltip)));
        box.setResponder(text -> {
            try {
                field.set().accept(text);
                rejected.remove(field.key());
                box.setTextColor(VALID_TEXT_COLOR);
                showProblem(field.key());
            } catch (IllegalArgumentException invalid) {
                rejected.add(field.key());
                box.setTextColor(ERROR_COLOR);
                status(name + ": " + invalid.getMessage(), true);
            }
        });
        return box;
    }

    /** After an accepted value, reports whether its file as a whole is still invalid (for example a min above a max). */
    private void showProblem(String fieldKey) {
        String scope = fieldKey.startsWith("king.") ? SettingsCategory.CONFIG_SCOPE : fieldKey.substring(0, fieldKey.indexOf('.'));
        String problem = draft.problem(scope);
        status(problem == null ? "" : draft.fileName(scope) + ": " + problem, problem != null);
    }

    private void footer(int y) {
        int third = (contentWidth - 2 * GAP) / 3;
        Button reset = Button.builder(Component.literal("Reset to defaults"), b -> resetCategory())
            .bounds(left, y, third, BUTTON_HEIGHT).build();
        reset.active = !category.sections().isEmpty();
        reset.setTooltip(Tooltip.create(Component.literal("Restores this page's single values to their defaults in the draft. "
            + "Kings, lists and maps in the files are kept. Nothing is written until Save.")));
        Button cancel = Button.builder(Component.literal("Cancel"), b -> onClose())
            .bounds(left + third + GAP, y, third, BUTTON_HEIGHT).build();
        cancel.setTooltip(Tooltip.create(Component.literal("Closes without writing unsaved changes.")));
        Button save = Button.builder(Component.literal("Save"), b -> save())
            .bounds(left + 2 * (third + GAP), y, contentWidth - 2 * (third + GAP), BUTTON_HEIGHT).build();
        save.setTooltip(Tooltip.create(Component.literal("Validates and writes the changed files. "
            + "They apply when a world next starts; a world's own serverconfig copy overrides them.")));
        addRenderableWidget(reset);
        addRenderableWidget(cancel);
        addRenderableWidget(save);
    }

    private void resetCategory() {
        List<String> skipped = new ArrayList<>();
        for (SettingsCategory.Section section : category.sections()) {
            try {
                draft.reset(section);
            } catch (IllegalArgumentException readOnly) {
                skipped.add(section.label());
            }
        }
        status(skipped.isEmpty() ? "Defaults restored on this page (not saved yet)."
            : "Defaults restored except unreadable " + String.join(", ", skipped) + ".", !skipped.isEmpty());
        rebuildWidgets();
    }

    private void save() {
        if (!rejected.isEmpty()) {
            status("Fix the fields shown in red first; nothing was written.", true);
            return;
        }
        List<String> problems;
        try {
            problems = draft.save();
        } catch (IOException failure) {
            ArtificialSovereignty.LOGGER.error("Could not write Artificial Sovereignty settings", failure);
            status("Could not write the settings: " + failure.getMessage(), true);
            return;
        }
        if (!problems.isEmpty()) {
            status("Nothing was written. " + String.join(" | ", problems), true);
            return;
        }
        ArtificialSovereignty.LOGGER.info("Artificial Sovereignty settings saved from the configuration screen");
        onClose();
    }

    /** Runs a draft change, then redraws; an invalid change is reported and leaves the draft as it was. */
    private void edit(Runnable change, String success) {
        try {
            change.run();
            status(success, false);
        } catch (IllegalArgumentException invalid) {
            status(invalid.getMessage(), true);
        }
        rebuildWidgets();
    }

    /** Lists the endpoint's models off the render thread; a stale answer (screen closed, newer probe) is dropped. */
    private void probe(boolean pick) {
        ModConfiguration.King target;
        try {
            target = draft.validatedKing(king);
        } catch (IllegalArgumentException invalid) {
            status("Fix config.json first: " + invalid.getMessage(), true);
            return;
        }
        if (target.provider().equals("cli")) {
            status("CLI Kings cannot be tested from here; use /sovereignty provider " + target.id() + " test in a world.", true);
            return;
        }
        int ticket = ++probeTicket;
        long started = System.nanoTime();
        status("Contacting " + target.endpoint() + " ...", false);
        PROBE.listModels(target, PROBE_TIMEOUT).whenComplete((models, failure) -> minecraft.execute(() -> {
            if (ticket != probeTicket) return;
            long millis = (System.nanoTime() - started) / 1_000_000L;
            if (failure != null) {
                status("No answer after " + millis + " ms: " + RetryPolicy.errorClass(failure) + " "
                    + RetryPolicy.unwrap(failure).getMessage(), true);
                return;
            }
            status(target.endpoint() + " answered in " + millis + " ms with " + models.size() + " models.", false);
            if (pick && !models.isEmpty())
                minecraft.setScreenAndShow(new ModelPickerScreen(this, "Models for King " + target.id(), models,
                    model -> edit(() -> draft.setKing(target.id(), "model", model), "Model set to " + model + " (not saved yet).")));
        }));
    }

    private List<AdminView.Row> diagnosticRows() {
        List<AdminView.Row> rows = new ArrayList<>();
        rows.add(new AdminView.Row("files", "Local configuration", Map.of(
            "directory", configDirectory().toString(),
            "applies", "when a singleplayer world starts; a world's serverconfig/artificial-sovereignty copy overrides a file"), Map.of()));
        for (String scope : draft.scopeNames()) {
            String problem = draft.problem(scope);
            rows.add(new AdminView.Row(scope, draft.fileName(scope), Map.of("status", draft.loadError(scope) != null
                ? "unreadable (read-only here): " + problem
                : problem != null ? "invalid draft: " + problem : "ok"), Map.of()));
        }
        if (draft.loadError(SettingsCategory.CONFIG_SCOPE) == null) for (String id : draft.kingIds()) {
            var fields = new LinkedHashMap<>(draft.kingValues(id, List.of("enabled", "provider", "model", "endpoint", "apiKeyEnvironmentVariable")));
            fields.put("key in this game's environment", draft.keyStatus(id));
            rows.add(new AdminView.Row(id, "King " + id, fields, Map.of()));
        }
        return rows;
    }

    private void status(String text, boolean error) {
        status = text == null ? "" : text.length() > STATUS_CHARS ? text.substring(0, STATUS_CHARS) + "..." : text;
        statusError = error;
    }

    @Override public void removed() {
        probeTicket++;
        super.removed();
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (category != SettingsCategory.DIAGNOSTICS || !diagnostics.contains(mouseX, mouseY))
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        diagnostics.scrollBy(-(int) Math.signum(scrollY));
        return true;
    }

    @Override public void onClose() { minecraft.setScreenAndShow(parent); }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        graphics.centeredText(font, title, width / 2, 6, TITLE_COLOR);
        for (Label label : labels)
            graphics.text(font, font.plainSubstrByWidth(label.text(), label.width()), label.x(), label.y(), label.color());
        if (category == SettingsCategory.DIAGNOSTICS) {
            int mouseX = (int) minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
            int mouseY = (int) minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
            diagnostics.extract(graphics, font, mouseX, mouseY);
        }
        graphics.text(font, font.plainSubstrByWidth(status, contentWidth), left, height - ROW - RowList.LINE_HEIGHT,
            statusError ? ERROR_COLOR : STATUS_COLOR);
    }
}
