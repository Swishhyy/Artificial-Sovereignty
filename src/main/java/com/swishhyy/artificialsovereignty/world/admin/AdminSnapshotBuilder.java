package com.swishhyy.artificialsovereignty.world.admin;

import com.google.gson.Gson;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.network.AdminPage;
import com.swishhyy.artificialsovereignty.network.AdminView;
import com.swishhyy.artificialsovereignty.network.AdminView.Row;
import com.swishhyy.artificialsovereignty.performance.TickTimeSummary;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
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
    public static final int FIELD_CHARS = 300;
    public static final int DASHBOARD_EVENTS_PER_KING = 2;
    private static final double MILLIS_PER_SECOND = 1000.0;
    private static final Gson GSON = new Gson();

    private AdminSnapshotBuilder() {}

    public static AdminView build(AdminQuery query, AdminWorld world) {
        List<ModConfiguration.King> kings = world.configuration().kings().stream().limit(MAX_KINGS).toList();
        List<String> kingIds = kings.stream().map(ModConfiguration.King::id).toList();
        String king = kingIds.contains(query.king()) ? query.king() : kingIds.isEmpty() ? "" : kingIds.getFirst();
        KingdomState kingdom = world.kingdoms().get(king);
        List<String> categories = List.of();
        Map<String, Map<String, String>> settings = Map.of();
        List<Row> rows;
        int total;
        switch (query.page()) {
            case CITIZENS -> {
                List<CitizenState> workers = kingdom == null ? List.of() : kingdom.workers;
                rows = AdminPages.slice(workers, query.offset(), ROWS_PER_PAGE).stream().map(c -> citizen(c, world)).toList();
                total = workers.size();
            }
            case JOURNAL -> {
                var entries = JournalEntries.parse(kingdom == null ? "" : kingdom.history);
                categories = JournalEntries.categories(entries);
                var matching = JournalEntries.filter(entries, query.text(), query.category());
                rows = AdminPages.slice(matching, query.offset(), ROWS_PER_PAGE).stream()
                    .map(e -> row(e.category(), e.category(), Map.of("event", e.summary()), Map.of())).toList();
                total = matching.size();
            }
            default -> {
                List<Row> all = switch (query.page()) {
                    case DASHBOARD -> dashboard(kings, world);
                    case KINGS -> kings(kings, world.kingdoms());
                    case TEMPLATES -> kingdom == null ? List.of() : templates(kingdom);
                    case PERFORMANCE -> world.performanceReport().lines().map(line -> row("", line, Map.of(), Map.of())).toList();
                    case SETTINGS -> List.of();
                    default -> throw new IllegalStateException("Unhandled page " + query.page());
                };
                if (query.page() == AdminPage.SETTINGS) settings = settings(world.configuration());
                rows = AdminPages.slice(all, query.offset(), ROWS_PER_PAGE);
                total = all.size();
            }
        }
        return new AdminView(query.page().wireName(), king, kingIds, query.offset(), total, rows, categories, settings);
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
            rows.add(row(king.id(), "Provider " + king.id(), Map.of("health", world.providerHealth(king).replace('\n', ';')), Map.of()));
        }
        for (var king : kings) {
            KingdomState state = kingdoms.get(king.id());
            if (state == null) continue;
            for (var entry : JournalEntries.parse(state.history).stream().limit(DASHBOARD_EVENTS_PER_KING).toList())
                rows.add(row(king.id(), king.id() + " " + entry.category(), Map.of("event", entry.summary()), Map.of()));
        }
        return rows;
    }

    static List<Row> kings(List<ModConfiguration.King> kings, Map<String, KingdomState> kingdoms) {
        List<Row> rows = new ArrayList<>();
        for (var king : kings) {
            KingdomState state = kingdoms.get(king.id());
            var fields = new LinkedHashMap<String, String>();
            fields.put("enabled", Boolean.toString(king.enabled()));
            fields.put("status", status(state));
            if (state != null) {
                fields.put("objective", state.objective);
                fields.put("generation", Integer.toString(state.generation));
                fields.put("location", state.claimEstablished ? state.centerX + "," + state.centerZ + " " + state.kingDimension : "no claim");
                fields.put("requests", state.requests + " (" + state.failedRequests + " failed)" + (state.requestPending ? ", one pending" : ""));
                fields.put("citizens", Integer.toString(state.workers.size()));
                fields.put("templates", Integer.toString(state.templates.size()));
                if (state.providerUsage != null) fields.put("provider usage", state.providerUsage.describe(PANEL_USAGE_DAYS, PANEL_USAGE_REQUESTS));
            }
            var editable = new LinkedHashMap<String, String>();
            editable.put("provider", king.provider());
            editable.put("model", king.model());
            editable.put("endpoint", AdminText.redactEndpoint(king.endpoint()));
            editable.put("deathPolicy", king.deathPolicy());
            editable.put("startingVillagers", Integer.toString(king.startingVillagers()));
            editable.put("startingBread", Integer.toString(king.startingBread()));
            editable.put("starterBeds", Integer.toString(king.starterBeds()));
            rows.add(row(king.id(), king.id() + (king.enabled() ? " (enabled)" : " (disabled)"), fields, editable));
        }
        return rows;
    }

    private static String status(KingdomState state) {
        if (state == null) return "not started";
        if (state.collapsed) return "collapsed";
        if (state.successionPending) return "succession pending";
        return state.kingUuid == null ? "not spawned" : "spawned";
    }

    static Row citizen(CitizenState citizen, AdminWorld world) {
        String inventory = world.inventory(citizen.uuid);
        var fields = new LinkedHashMap<String, String>();
        fields.put("template", citizen.template == null ? "none" : citizen.template);
        fields.put("state", citizen.completed ? "stopped" : citizen.interpreter == null ? "idle" : citizen.interpreter.currentState());
        fields.put("hunger days", Integer.toString(citizen.hungerDays));
        fields.put("inventory", inventory == null ? "unloaded" : inventory);
        return row(citizen.uuid, citizen.title + " " + citizen.uuid, fields, Map.of());
    }

    static List<Row> templates(KingdomState kingdom) {
        List<Row> rows = new ArrayList<>();
        for (String id : kingdom.templates.keySet().stream().sorted().toList()) {
            var report = kingdom.reports.get(id);
            var fields = new LinkedHashMap<String, String>();
            fields.put("version", report == null ? "no report yet" : Integer.toString(report.revision()));
            fields.put("states", Integer.toString(kingdom.templates.get(id).states().size()));
            fields.put("assigned", Long.toString(kingdom.workers.stream().filter(w -> id.equals(w.template)).count()));
            fields.put("report", report == null ? "" : report.summary());
            rows.add(row(id, id, fields, Map.of()));
        }
        return rows;
    }

    /** Scalar global settings by scope, as the existing setting command accepts them. */
    static Map<String, Map<String, String>> settings(ModConfiguration configuration) {
        Map<String, Map<String, String>> scopes = new LinkedHashMap<>();
        scopes.put("rules", scalars(configuration.rules()));
        scopes.put("limits", scalars(configuration.limits()));
        scopes.put("world", scalars(configuration.world()));
        return scopes;
    }

    private static Map<String, String> scalars(Object source) {
        var fields = new LinkedHashMap<String, String>();
        for (var entry : GSON.toJsonTree(source).getAsJsonObject().entrySet())
            if (entry.getValue().isJsonPrimitive()) fields.put(entry.getKey(), AdminText.clip(entry.getValue().getAsString(), FIELD_CHARS));
        return fields;
    }

    private static Row row(String id, String title, Map<String, String> fields, Map<String, String> editable) {
        return new Row(AdminText.clip(id, FIELD_CHARS), AdminText.clip(title, FIELD_CHARS), clipped(fields), clipped(editable));
    }

    private static Map<String, String> clipped(Map<String, String> values) {
        var result = new LinkedHashMap<String, String>();
        values.forEach((key, value) -> result.put(AdminText.clip(key, FIELD_CHARS), AdminText.clip(value, FIELD_CHARS)));
        return result;
    }
}
