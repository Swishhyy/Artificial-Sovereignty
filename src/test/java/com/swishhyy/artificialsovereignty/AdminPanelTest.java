package com.swishhyy.artificialsovereignty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.config.WorldAccessSettings;
import com.swishhyy.artificialsovereignty.llm.ProviderSettings;
import com.swishhyy.artificialsovereignty.memory.KingdomMemory;
import com.swishhyy.artificialsovereignty.world.succession.SuccessionSettings;
import com.swishhyy.artificialsovereignty.network.AdminPage;
import com.swishhyy.artificialsovereignty.network.AdminView;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.admin.AdminPages;
import com.swishhyy.artificialsovereignty.world.admin.AdminQuery;
import com.swishhyy.artificialsovereignty.world.admin.AdminRequestLimiter;
import com.swishhyy.artificialsovereignty.world.admin.AdminSnapshotBuilder;
import com.swishhyy.artificialsovereignty.world.admin.AdminText;
import com.swishhyy.artificialsovereignty.world.admin.AdminWorld;
import com.swishhyy.artificialsovereignty.world.admin.JournalEntries;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AdminPanelTest {
    private static final String SECRET_ENV = "SECRET_PROVIDER_KEY_VAR";
    private static final String CLI_ARG = "--token=hunter2";

    private static final class FakeWorld implements AdminWorld {
        final Map<String, KingdomState> kingdoms = new LinkedHashMap<>();
        final List<String> inventoryLookups = new ArrayList<>();
        final ModConfiguration configuration;

        FakeWorld(ModConfiguration.King... kings) {
            var defaults = ModConfiguration.defaults();
            configuration = new ModConfiguration(defaults.rules(), defaults.limits(), List.of(kings), defaults.world());
        }

        @Override public ModConfiguration configuration() { return configuration; }
        @Override public Map<String, KingdomState> kingdoms() { return kingdoms; }
        @Override public int population() { return 7; }
        @Override public long[] serverTickNanos() { return new long[] {50_000_000L, 50_000_000L}; }
        @Override public float tickRate() { return 20f; }
        @Override public String providerHealth(ModConfiguration.King king) { return "primary ok\nno fallback configured"; }
        @Override public String performanceReport() { return "Artificial Sovereignty performance:\nServer MSPT avg 1.00"; }
        @Override public Map<String, String> citizenEntity(String uuid) {
            inventoryLookups.add(uuid);
            return uuid.endsWith("0") ? null : Map.of("name", "Farmer", "health", "20.0/20.0", "equipment", "none",
                "inventory", "{minecraft:bread=3}");
        }
        @Override public Map<String, String> civilization(String kingId) { return Map.of("food", "bread 3"); }
        @Override public ProviderSettings providerSettings() {
            var fallback = new ProviderSettings.ProviderReference("cli", "m", null, SECRET_ENV, List.of("/usr/bin/tool", CLI_ARG));
            return new ProviderSettings(null, null, null, null, null, null, Map.of("north", new ProviderSettings.KingPolicy(5, 0, fallback)));
        }
        @Override public boolean environmentVariableSet(String name) { return true; }
        @Override public long providerDay() { return 0; }
        @Override public SuccessionSettings succession(String kingId) { return SuccessionSettings.defaults(); }
        @Override public Map<String, Map<String, String>> settingsFiles() { return Map.of("housing", Map.of("roofHeight", "4")); }
        @Override public WorldAccessSettings worldAccess() { return WorldAccessSettings.defaults(); }
    }

    private static ModConfiguration.King king(String id, boolean enabled, String endpoint) {
        return new ModConfiguration.King(id, enabled, "openai", "gpt", endpoint, SECRET_ENV, List.of("/usr/bin/tool", CLI_ARG),
            2, 10, "succession");
    }

    private static AdminView build(FakeWorld world, String page, String king, int offset, String text, String category) {
        return AdminSnapshotBuilder.build(AdminQuery.of(page, king, offset, text, category, "", "", AdminQuery.NO_DAY, AdminQuery.NO_DAY), world);
    }

    @Test
    void queryValidationRejectsOutOfBoundsFields() {
        var query = AdminQuery.of("journal", "king_1", 20, " spawn ", "visitor", "", "", AdminQuery.NO_DAY, AdminQuery.NO_DAY);
        assertEquals(AdminPage.JOURNAL, query.page());
        assertEquals("spawn", query.text());
        assertThrows(IllegalArgumentException.class, () -> AdminQuery.of("admin", "", 0, "", "", "", "", AdminQuery.NO_DAY, AdminQuery.NO_DAY));
        assertThrows(IllegalArgumentException.class, () -> AdminQuery.of("kings", "../etc", 0, "", "", "", "", AdminQuery.NO_DAY, AdminQuery.NO_DAY));
        assertThrows(IllegalArgumentException.class, () -> AdminQuery.of("kings", "", -1, "", "", "", "", AdminQuery.NO_DAY, AdminQuery.NO_DAY));
        assertThrows(IllegalArgumentException.class, () -> AdminQuery.of("kings", "", AdminQuery.MAX_OFFSET + 1, "", "", "", "", AdminQuery.NO_DAY, AdminQuery.NO_DAY));
        assertThrows(IllegalArgumentException.class, () -> AdminQuery.of("kings", "", 0, "x".repeat(AdminQuery.MAX_TEXT_CHARS + 1), "", "", "", AdminQuery.NO_DAY, AdminQuery.NO_DAY));
        assertThrows(IllegalArgumentException.class, () -> AdminQuery.of("kings", "", 0, "a\u0000b", "", "", "", AdminQuery.NO_DAY, AdminQuery.NO_DAY));
        assertThrows(IllegalArgumentException.class, () -> AdminQuery.of("kings", "", 0, "", "spawn; drop", "", "", AdminQuery.NO_DAY, AdminQuery.NO_DAY));
    }

    @Test
    void endpointsLoseCredentialsAndTextIsOneBoundedLine() {
        assertEquals("http://127.0.0.1:11434", AdminText.redactEndpoint("http://127.0.0.1:11434"));
        String redacted = AdminText.redactEndpoint("https://user:pass@api.example.com/v1?key=abc#frag");
        assertEquals("https://api.example.com/v1 " + AdminText.REDACTED, redacted);
        assertEquals(AdminText.REDACTED, AdminText.redactEndpoint("not a url with spaces"));
        assertEquals("", AdminText.redactEndpoint(null));
        assertEquals("a b", AdminText.clip("a\nb", 10));
        String clipped = AdminText.clip("x".repeat(50), 10);
        assertEquals(10, clipped.length());
        assertTrue(clipped.endsWith("..."));
        assertEquals("x".repeat(10), AdminText.clip("x".repeat(10), 10));
    }

    @Test
    void journalReadsRememberedEventsNewestFirstAndFiltersServerSide() {
        var memory = new KingdomMemory();
        memory.record(1, "spawn", "King entered the world");
        memory.record(2, "visitor", "Steve entered territory");
        memory.record(3, "diplomacy", "north sent STEVE a note");
        var entries = JournalEntries.of(memory.events());
        assertEquals(3, entries.size(), "notable events kept in both logs are listed once");
        assertEquals("diplomacy", entries.getFirst().category());
        assertEquals(2, JournalEntries.filter(entries, filter("steve", "")).size());
        assertEquals(1, JournalEntries.filter(entries, filter("steve", "visitor")).size());
        assertEquals(List.of("diplomacy", "spawn", "visitor"), JournalEntries.categories(entries));
    }

    private static JournalEntries.Filter filter(String text, String category) {
        return new JournalEntries.Filter(text, category, "", "", AdminQuery.NO_DAY, AdminQuery.NO_DAY);
    }

    @Test
    void oversizedViewsDropTrailingRowsToFitThePayload() {
        var rows = new ArrayList<AdminView.Row>();
        for (int i = 0; i < 200; i++) rows.add(new AdminView.Row("r" + i, "row " + i, Map.of("text", "y".repeat(300)), Map.of()));
        var view = new AdminView("citizens", "k", "", List.of("k"), 40, 500, rows, List.of(), Map.of());
        String json = AdminPages.toJson(view);
        assertTrue(json.length() <= AdminPages.MAX_JSON_CHARS);
        var parsed = new Gson().fromJson(json, AdminView.class).normalized();
        assertEquals(40, parsed.offset());
        assertEquals(500, parsed.total());
        assertFalse(parsed.rows().isEmpty());
        assertTrue(parsed.rows().size() < rows.size());
        assertEquals("r0", parsed.rows().getFirst().id());
        assertEquals(List.of(), AdminPages.slice(List.of(1, 2, 3), 10, 5));
        assertEquals(List.of(2, 3), AdminPages.slice(List.of(1, 2, 3), 1, 5));
    }

    @Test
    void kingsPageNeverCarriesCredentialsOrCliArguments() {
        var world = new FakeWorld(king("north", true, "https://key:secret@api.example.com/v1?api_key=abc"), king("south", false, ""));
        var state = new KingdomState();
        state.objective = "grow";
        state.generation = 3;
        state.claimEstablished = true;
        state.centerX = 10;
        state.centerZ = -20;
        state.requests = 4;
        state.failedRequests = 1;
        world.kingdoms.put("north", state);
        for (AdminPage page : AdminPage.values()) {
            String json = AdminPages.toJson(build(world, page.wireName(), "north", 0, "", ""));
            assertFalse(json.contains(SECRET_ENV), page + " leaked the key variable name");
            assertFalse(json.contains("hunter2"), page + " leaked CLI arguments");
            assertFalse(json.contains("/usr/bin/tool"), page + " leaked the CLI executable");
            assertFalse(json.contains("secret") || json.contains("api_key=abc"), page + " leaked endpoint credentials");
        }
        var view = build(world, "kings", "", 0, "", "");
        assertEquals("north", view.king());
        var north = view.rows().getFirst();
        assertEquals("true", north.fields().get("enabled"));
        assertEquals("grow", north.fields().get("objective"));
        assertEquals("3", north.fields().get("generation"));
        assertEquals("10,-20 minecraft:overworld", north.fields().get("location"));
        assertEquals("4 (1 failed)", north.fields().get("requests"));
        assertEquals("not started", view.rows().get(1).fields().get("status"));
    }

    @Test
    void citizensArePagedAndOnlyTheShownPageLooksUpInventories() {
        var world = new FakeWorld(king("north", true, ""));
        var state = new KingdomState();
        for (int i = 0; i < 45; i++) {
            var citizen = new CitizenState();
            citizen.uuid = "uuid-" + i;
            citizen.template = i % 2 == 0 ? "farm" : null;
            state.workers.add(citizen);
        }
        world.kingdoms.put("north", state);
        var view = build(world, "citizens", "north", 20, "", "");
        assertEquals(45, view.total());
        assertEquals(AdminSnapshotBuilder.ROWS_PER_PAGE, view.rows().size());
        assertEquals(AdminSnapshotBuilder.ROWS_PER_PAGE, world.inventoryLookups.size());
        assertEquals("uuid-20", view.rows().getFirst().id());
        assertEquals("unloaded", view.rows().getFirst().fields().get("inventory"));
        assertEquals("{minecraft:bread=3}", view.rows().get(1).fields().get("inventory"));
        assertEquals("idle", view.rows().get(1).fields().get("state"));
        assertEquals("none", view.rows().get(1).fields().get("template"));
        assertEquals(5, build(world, "citizens", "north", 40, "", "").rows().size());
    }

    @Test
    void dashboardJournalPerformanceAndSettingsPagesAreBuilt() {
        var world = new FakeWorld(king("north", true, ""));
        var state = new KingdomState();
        state.eventMemory().record(1, "spawn", "King entered");
        state.eventMemory().record(2, "visitor", "Alex entered territory");
        state.eventMemory().record(3, "visitor", "Steve entered territory");
        world.kingdoms.put("north", state);
        var dashboard = build(world, "dashboard", "", 0, "", "");
        var overview = dashboard.rows().getFirst().fields();
        assertEquals("7", overview.get("population"));
        assertTrue(overview.get("TPS").startsWith("~20.0"));
        assertTrue(dashboard.rows().stream().anyMatch(r -> r.title().equals("Provider north")
            && r.fields().get("health").equals("primary ok;no fallback configured")));
        assertEquals(1 + 1 + AdminSnapshotBuilder.DASHBOARD_EVENTS_PER_KING, dashboard.rows().size());

        var journal = build(world, "journal", "north", 0, "STEVE", "visitor");
        assertEquals(1, journal.total());
        assertEquals("Steve entered territory", journal.rows().getFirst().fields().get("event"));
        assertEquals(List.of("spawn", "visitor"), journal.categories());

        assertEquals(2, build(world, "performance", "", 0, "", "").rows().size());
        var settings = build(world, "settings", "", 0, "", "").settings();
        assertEquals(Map.of(), build(world, "kings", "", 0, "", "").settings());
        assertTrue(settings.get("limits").containsKey("maxTotalVillagers"));
        assertFalse(settings.get("world").containsKey("protectedAreas"));
        assertEquals("4", settings.get("housing").get("roofHeight"));
        assertEquals("all", settings.get(AdminSnapshotBuilder.DIMENSIONS).get("allowedDimensions"));
    }

    @Test
    void limiterAllowsOneRequestPerIntervalPerPlayer() {
        var limiter = new AdminRequestLimiter();
        UUID operator = UUID.randomUUID();
        assertTrue(limiter.allow(operator, 100));
        assertFalse(limiter.allow(operator, 100 + AdminRequestLimiter.MIN_INTERVAL_MILLIS - 1));
        assertTrue(limiter.allow(UUID.randomUUID(), 101));
        assertTrue(limiter.allow(operator, 100 + AdminRequestLimiter.MIN_INTERVAL_MILLIS));
        // A time before the last allowed one (clock reset) must not lock the operator out.
        assertTrue(limiter.allow(operator, 5));
    }

    @Test
    void malformedViewsNormalizeOrFail() {
        var view = new Gson().fromJson("{\"page\":\"kings\",\"rows\":[{\"id\":\"a\"},null]}", AdminView.class).normalized();
        assertEquals(1, view.rows().size());
        assertEquals(Map.of(), view.rows().getFirst().fields());
        assertEquals(List.of(), view.kingIds());
        assertThrows(IllegalArgumentException.class,
            () -> new Gson().fromJson("{\"page\":\"nope\"}", AdminView.class).normalized());
        assertTrue(new HashMap<>(view.settings()).isEmpty());
    }

    @Test
    void normalizationDropsNullElementsThatWouldCrashThePanel() {
        String json = "{\"page\":\"journal\",\"kingIds\":[\"a\",null],\"categories\":[null,\"war\"],"
            + "\"rows\":[{\"id\":\"r\",\"fields\":{\"day\":null}}],\"settings\":{\"rules\":{\"x\":null},\"limits\":null}}";
        var view = new Gson().fromJson(json, AdminView.class).normalized();
        assertEquals(List.of("a"), view.kingIds());
        assertEquals(List.of("war"), view.categories());
        assertEquals(Map.of("day", ""), view.rows().getFirst().fields());
        assertEquals(Map.of("x", ""), view.settings().get("rules"));
        assertEquals(Map.of(), view.settings().get("limits"));
    }
}
