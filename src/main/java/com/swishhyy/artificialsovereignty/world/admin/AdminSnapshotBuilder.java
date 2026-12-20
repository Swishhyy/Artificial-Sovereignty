package com.swishhyy.artificialsovereignty.world.admin;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.memory.MemoryEvent;
import com.swishhyy.artificialsovereignty.network.AdminPage;
import com.swishhyy.artificialsovereignty.network.AdminView;
import com.swishhyy.artificialsovereignty.network.AdminView.Row;
import com.swishhyy.artificialsovereignty.performance.TickTimeSummary;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.succession.SuccessionSettings;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds one redacted, bounded panel page. Reads only; never mutates kingdom state. Provider
 * credentials (API key environment variable names) and CLI commands are never read.
 */
public final class AdminSnapshotBuilder {
    private static final int PANEL_USAGE_DAYS = 7, PANEL_USAGE_REQUESTS = 5;
    public static final int MAX_KINGS = 32;
    public static final int ROWS_PER_PAGE = 20;
    public static final int GRAPH_ROWS_PER_PAGE = 1 + com.swishhyy.artificialsovereignty.behavior.BehaviorMachine.MAX_STATES;
    public static final int FIELD_CHARS = 300;
    public static final int DASHBOARD_EVENTS_PER_KING = 2;
    private static final double MILLIS_PER_SECOND = 1000.0;

    private AdminSnapshotBuilder() {}

    public static AdminView build(AdminQuery query, AdminWorld world) {
        List<ModConfiguration.King> kings = world.configuration().kings().stream().limit(MAX_KINGS).toList();
        List<String> kingIds = kings.stream().map(ModConfiguration.King::id).toList();
        String king = kingIds.contains(query.king()) ? query.king() : kingIds.isEmpty() ? "" : kingIds.getFirst();
        KingdomState kingdom = world.kingdoms().get(king);
        List<String> categories = List.of();
        Map<String, String> settings = kingNames(kings, world);
        List<Row> all;
        switch (query.page()) {
            case CITIZENS -> {
                List<CitizenState> workers = kingdom == null ? List.of() : kingdom.workers;
                List<Row> rows = AdminPages.slice(workers, query.offset(), ROWS_PER_PAGE).stream()
                    .map(c -> CitizenRows.row(king, c, kingdom, world)).toList();
                return view(query, king, kingIds, workers.size(), rows, categories, settings);
            }
            case JOURNAL -> {
                var events = kingdom == null ? List.<MemoryEvent>of() : JournalEntries.of(kingdom.eventMemory().events());
                categories = JournalEntries.categories(events);
                all = JournalEntries.filter(events, JournalEntries.Filter.of(query)).stream().map(AdminSnapshotBuilder::event).toList();
            }
            case DASHBOARD -> all = dashboard(kings, world);
            case KINGS -> all = kings(kings, world);
            case PROVIDERS -> all = ProviderRows.rows(kings, world);
            case CIVILIZATION -> all = kingdom == null ? List.of() : CivilizationRows.rows(king, kingdom, world);
            case TEMPLATES -> all = kingdom == null ? List.of()
                : query.subject().isEmpty() ? templates(kingdom) : TemplateInspector.rows(kingdom, query.subject());
            case BLUEPRINTS -> all = kingdom == null ? List.of() : BlueprintRows.rows(kingdom.blueprints);
            case PERFORMANCE -> all = world.performanceReport().lines().map(line -> row("", line, Map.of(), Map.of())).toList();
            default -> throw new IllegalStateException("Unhandled page " + query.page());
        }
        // A template graph is sent in one piece where it fits, so the client can draw it whole.
        int pageSize = query.page() == AdminPage.TEMPLATES && !query.subject().isEmpty() ? GRAPH_ROWS_PER_PAGE : ROWS_PER_PAGE;
        return view(query, king, kingIds, all.size(), AdminPages.slice(all, query.offset(), pageSize), categories, settings);
    }

    private static AdminView view(AdminQuery query, String king, List<String> kingIds, int total, List<Row> rows,
                                  List<String> categories, Map<String, String> settings) {
        return new AdminView(query.page().wireName(), king, query.subject(), kingIds, query.offset(), total, rows, categories, settings);
    }

    private static Row event(MemoryEvent event) {
        var fields = new LinkedHashMap<String, String>();
        fields.put("day", event.day() == MemoryEvent.UNKNOWN_DAY ? "?" : Long.toString(event.day()));
        fields.put("importance", event.importance().name().toLowerCase(Locale.ROOT));
        fields.put("event", event.summary());
        return row(event.category(), event.category(), fields, Map.of());
    }

    static List<Row> dashboard(List<ModConfiguration.King> kings, AdminWorld world) {
        var kingdoms = world.kingdoms();
        TickTimeSummary ticks = TickTimeSummary.of(world.serverTickNanos());
        double tps = ticks.averageMs() <= 0 ? world.tickRate() : Math.min(world.tickRate(), MILLIS_PER_SECOND / ticks.averageMs());
        var overview = new LinkedHashMap<String, String>();
        overview.put("kingdoms", kingdoms.values().stream().filter(k -> !k.collapsed).count() + " active of " + kingdoms.size());
        overview.put("population", Integer.toString(world.population()));
        overview.put("server MSPT", String.format(Locale.ROOT, "avg %.2f / p95 %.2f ms over %d ticks", ticks.averageMs(), ticks.p95Ms(), ticks.samples()));
        overview.put("TPS", String.format(Locale.ROOT, "~%.1f (target %.1f)", tps, world.tickRate()));
        overview.put("pending King requests", Long.toString(kingdoms.values().stream().filter(k -> k.requestPending).count()));
        overview.put("integrity", world.integrity());
        List<Row> rows = new ArrayList<>();
        rows.add(row("overview", "Overview", overview, Map.of()));
        for (var king : kings) {
            if (!king.enabled()) continue;
            rows.add(row(king.id(), kingName(king.id(), kingdoms.get(king.id())) + ": model", Map.of("health", world.providerHealth(king).replace('\n', ';')), Map.of()));
        }
        for (var king : kings) {
            KingdomState state = kingdoms.get(king.id());
            if (state == null) continue;
            for (var event : JournalEntries.of(state.eventMemory().events()).stream().limit(DASHBOARD_EVENTS_PER_KING).toList())
                rows.add(row(king.id(), kingName(king.id(), state) + ": " + JournalText.label(event.category()),
                    Map.of("day " + (event.day() == MemoryEvent.UNKNOWN_DAY ? "?" : Long.toString(event.day())), JournalText.brief(event.summary())), Map.of()));
        }
        return rows;
    }

    static List<Row> kings(List<ModConfiguration.King> kings, AdminWorld world) {
        List<Row> rows = new ArrayList<>();
        for (var king : kings) {
            KingdomState state = world.kingdoms().get(king.id());
            var fields = new LinkedHashMap<String, String>();
            fields.put("status", (king.enabled() ? "" : "disabled, ") + status(state));
            if (state != null) {
                fields.put("objective", state.objective == null || state.objective.isBlank() ? "none yet" : state.objective);
                if (state.generation > 1) fields.put("generation", Integer.toString(state.generation));
                var body = state.kingUuid == null ? null : world.citizenEntity(state.kingUuid);
                if (body != null && body.containsKey("position")) fields.put("location", body.get("position"));
                fields.put("settlement", state.claimEstablished ? "at " + state.centerX + ", " + state.centerZ + " (" + state.kingDimension + ")" : "not founded yet");
                fields.put("decisions", state.requests + " asked, " + state.failedRequests + " rejected" + (state.requestPending ? ", one being decided now" : ""));
                fields.put("citizens", Integer.toString(state.workers.size()));
                fields.put("jobs", Integer.toString(state.templates.size()));
                if (state.providerUsage != null) fields.put("provider usage", state.providerUsage.describe(PANEL_USAGE_DAYS, PANEL_USAGE_REQUESTS));
                if (state.successionPending) fields.put("interregnum", state.succession().waitedTicks + " ticks waited");
            }
            if (king.deathPolicy().equals("succession")) fields.put("succession rules", succession(world.succession(king.id())));
            var editable = new LinkedHashMap<String, String>();
            editable.put("provider", king.provider());
            editable.put("model", king.model());
            editable.put("endpoint", AdminText.redactEndpoint(king.endpoint()));
            editable.put("deathPolicy", king.deathPolicy());
            editable.put("startingVillagers", Integer.toString(king.startingVillagers()));
            editable.put("startingBread", Integer.toString(king.startingBread()));
            editable.put("starterBeds", Integer.toString(king.starterBeds()));
            rows.add(row(king.id(), kingName(king.id(), state) + " [" + king.id() + "]", fields, editable));
        }
        return rows;
    }

    private static String succession(SuccessionSettings settings) {
        return settings.mode().replace('_', ' ') + "; memory " + settings.memory() + "; keeps government: " + (settings.inheritGovernment() ? "yes" : "no")
            + "; keeps jobs: " + (settings.inheritTemplates() ? "yes" : "no");
    }

    private static String status(KingdomState state) {
        if (state == null) return "not started yet";
        if (state.collapsed) return "collapsed";
        if (state.successionPending) return "waiting for a successor";
        return state.kingUuid == null ? "not spawned yet" : "alive";
    }

    static List<Row> templates(KingdomState kingdom) {
        List<Row> rows = new ArrayList<>();
        for (String id : kingdom.templates.keySet().stream().sorted().toList()) {
            var report = kingdom.reports.get(id);
            var fields = new LinkedHashMap<String, String>();
            fields.put("version", report == null ? "no report yet" : Integer.toString(report.revision()));
            fields.put("states", Integer.toString(kingdom.templates.get(id).states().size()));
            fields.put("assigned", Long.toString(kingdom.workers.stream().filter(w -> id.equals(w.template)).count()));
            fields.put("workers by state", AdminText.pairs(TemplateInspector.activeStates(kingdom.workers, id)));
            fields.put("kept versions", AdminText.list(kingdom.templateHistory().versions(id).stream().map(v -> "v" + v.number()).toList()));
            fields.put("report", report == null ? "" : report.summary());
            rows.add(row(id, id, fields, Map.of()));
        }
        return rows;
    }

    /** "King Torwen of The Open Hearth", "Fallen King Torwen", or the ID with why there is no King yet. */
    static Map<String, String> kingNames(List<ModConfiguration.King> kings, AdminWorld world) {
        var names = new LinkedHashMap<String, String>();
        for (var king : kings) names.put(king.id(), kingName(king.id(), world.kingdoms().get(king.id())));
        return names;
    }

    static String kingName(String id, KingdomState state) {
        if (state == null || state.kingUuid == null) return id + " (" + status(state) + ")";
        return com.swishhyy.artificialsovereignty.identity.NameTags.king(
            com.swishhyy.artificialsovereignty.world.identity.TagText.realm(id, state),
            com.swishhyy.artificialsovereignty.world.identity.KingNames.of(state));
    }

    static Row row(String id, String title, Map<String, String> fields, Map<String, String> editable) {
        return new Row(AdminText.clip(id, FIELD_CHARS), AdminText.clip(title, FIELD_CHARS), clipped(fields), clipped(editable));
    }

    /** Long text as consecutive fields of at most {@link #FIELD_CHARS} characters, keeping at most {@code max} characters. */
    static void chunked(Map<String, String> fields, String label, String text, int max) {
        String value = text == null ? "" : text.strip();
        if (value.isEmpty()) return;
        if (value.length() > max) value = value.substring(0, max - 3) + "...";
        for (int start = 0, part = 1; start < value.length(); start += FIELD_CHARS, part++)
            fields.put(part == 1 ? label : label + " " + part, value.substring(start, Math.min(value.length(), start + FIELD_CHARS)));
    }

    private static Map<String, String> clipped(Map<String, String> values) {
        var result = new LinkedHashMap<String, String>();
        values.forEach((key, value) -> result.put(AdminText.clip(key, FIELD_CHARS), AdminText.clip(value, FIELD_CHARS)));
        return result;
    }
}
