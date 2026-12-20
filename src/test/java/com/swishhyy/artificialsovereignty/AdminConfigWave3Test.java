package com.swishhyy.artificialsovereignty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.config.ConfigVersions;
import com.swishhyy.artificialsovereignty.config.KingOverrides;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.config.SettingsFile;
import com.swishhyy.artificialsovereignty.config.WorldAccessSettings;
import com.swishhyy.artificialsovereignty.governance.GovernanceSettings;
import com.swishhyy.artificialsovereignty.llm.ProviderSettings;
import com.swishhyy.artificialsovereignty.memory.MemoryEvent;
import com.swishhyy.artificialsovereignty.performance.PerformanceSettings;
import com.swishhyy.artificialsovereignty.players.PlayerSettings;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.admin.AdminQuery;
import com.swishhyy.artificialsovereignty.world.admin.JournalEntries;
import com.swishhyy.artificialsovereignty.world.admin.SettingsScopes;
import com.swishhyy.artificialsovereignty.world.admin.TemplateGraph;
import com.swishhyy.artificialsovereignty.world.admin.TemplateInspector;
import com.swishhyy.artificialsovereignty.world.housing.HousingSettings;
import com.swishhyy.artificialsovereignty.world.succession.SuccessionSettings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AdminConfigWave3Test {
    private static final Path EXAMPLES = Path.of("config-examples");
    private static final Map<String, Class<? extends SettingsFile.Validated>> FILE_TYPES = Map.of(
        ModConfiguration.FILE_NAME, ModConfiguration.class,
        ProviderSettings.FILE_NAME, ProviderSettings.class,
        PerformanceSettings.FILE_NAME, PerformanceSettings.class,
        PlayerSettings.FILE_NAME, PlayerSettings.class,
        HousingSettings.FILE_NAME, HousingSettings.class,
        SuccessionSettings.FILE_NAME, SuccessionSettings.class,
        GovernanceSettings.FILE, GovernanceSettings.class,
        KingOverrides.FILE_NAME, KingOverrides.class,
        WorldAccessSettings.FILE_NAME, WorldAccessSettings.class);

    @TempDir Path directory;

    @AfterEach void leaveWorld() {
        SettingsFile.useWorldDirectory(null);
    }

    private static void write(Path file, String json) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, json, StandardCharsets.UTF_8);
    }

    private static JsonObject read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    // --- Configuration versioning, migration and backup ---

    @Test void unversionedFileIsBackedUpThenRewrittenAtTheCurrentVersion() throws IOException {
        Path file = directory.resolve(GovernanceSettings.FILE);
        String original = "{\"allowForcedFines\": true, \"futureKey\": 7}";
        write(file, original);
        var loaded = SettingsFile.load(directory, GovernanceSettings.FILE, GovernanceSettings.class, GovernanceSettings::defaults);
        assertTrue(loaded.allowForcedFines());
        Path backup = directory.resolve(GovernanceSettings.FILE + ".v0.bak");
        assertEquals(original, Files.readString(backup), "the backup holds the file exactly as it was");
        JsonObject rewritten = read(file);
        assertEquals(ConfigVersions.CURRENT, rewritten.get(ConfigVersions.KEY).getAsInt());
        assertEquals(7, rewritten.get("futureKey").getAsInt(), "migration keeps keys this build does not know");
    }

    @Test void fileFromANewerBuildIsRefusedAndLeftUntouched() throws IOException {
        Path file = directory.resolve(GovernanceSettings.FILE);
        String newer = "{\"allowForcedFines\": true, \"configVersion\": " + (ConfigVersions.CURRENT + 1) + "}";
        write(file, newer);
        var failure = assertThrows(IllegalStateException.class,
            () -> SettingsFile.load(directory, GovernanceSettings.FILE, GovernanceSettings.class, GovernanceSettings::defaults));
        assertTrue(failure.getMessage().contains(file.toString()), "the error names the file");
        assertTrue(SettingsFile.reason(failure).contains("newer"));
        assertEquals(newer, Files.readString(file));
    }

    @Test void invalidMigratedFileIsNotBackedUpOrRewritten() throws IOException {
        Path file = directory.resolve(PerformanceSettings.FILE_NAME);
        write(file, "{\"citizenUpdatesPerTick\": 9999}");
        var failure = assertThrows(IllegalStateException.class, () -> PerformanceSettings.load(directory));
        assertTrue(SettingsFile.reason(failure).contains("citizenUpdatesPerTick"), "the reason names the bad value");
        assertFalse(Files.exists(directory.resolve(PerformanceSettings.FILE_NAME + ".v0.bak")));
    }

    @Test void fractionIntoAWholeNumberSettingIsRejected() throws IOException {
        write(directory.resolve(PerformanceSettings.FILE_NAME), "{\"citizenUpdatesPerTick\": 1.5, \"configVersion\": 1}");
        assertThrows(IllegalStateException.class, () -> PerformanceSettings.load(directory));
    }

    // --- Per-world settings ---

    @Test void worldCopyReplacesTheGlobalFileAndSavesGoBackToIt() throws IOException {
        Path world = directory.resolve("world").resolve(SettingsFile.WORLD_DIRECTORY);
        write(directory.resolve(GovernanceSettings.FILE), "{\"allowForcedFines\": false, \"configVersion\": 1}");
        write(world.resolve(GovernanceSettings.FILE), "{\"allowForcedFines\": true, \"configVersion\": 1}");
        SettingsFile.useWorldDirectory(world);
        assertTrue(SettingsFile.worldOverrides(GovernanceSettings.FILE));
        assertFalse(SettingsFile.worldOverrides(HousingSettings.FILE_NAME));
        var scope = SettingsScopes.file("governance").orElseThrow();
        assertTrue(((GovernanceSettings) scope.load(directory)).allowForcedFines());
        scope.edit(directory, "allowForcedFines", "false");
        assertFalse(read(world.resolve(GovernanceSettings.FILE)).get("allowForcedFines").getAsBoolean(), "the world copy was edited");
        assertFalse(read(directory.resolve(GovernanceSettings.FILE)).get("allowForcedFines").getAsBoolean());
        HousingSettings.load(directory);
        assertTrue(Files.exists(directory.resolve(HousingSettings.FILE_NAME)), "defaults are generated globally");
        assertFalse(Files.exists(world.resolve(HousingSettings.FILE_NAME)));
        SettingsFile.useWorldDirectory(null);
        assertFalse(((GovernanceSettings) scope.load(directory)).allowForcedFines());
    }

    // --- Per-King overrides ---

    @Test void kingOverridesMergeSingleValuesAndAreValidated() {
        var overrides = new KingOverrides(Map.of("north", Map.of(KingOverrides.PLAYERS,
            JsonParser.parseString("{\"allowTrading\": false, \"maxContracts\": 2}").getAsJsonObject())));
        overrides.validate();
        PlayerSettings global = PlayerSettings.defaults();
        PlayerSettings north = overrides.resolve("north", KingOverrides.PLAYERS, global, PlayerSettings.class);
        assertFalse(north.allowTrading());
        assertEquals(2, north.maxContracts());
        assertEquals(global, overrides.resolve("south", KingOverrides.PLAYERS, global, PlayerSettings.class));

        var fraction = new KingOverrides(Map.of("north", Map.of(KingOverrides.PLAYERS,
            JsonParser.parseString("{\"maxContracts\": 1.5}").getAsJsonObject())));
        assertThrows(RuntimeException.class, () -> fraction.check(KingOverrides.PLAYERS, global, PlayerSettings.class));
        var unknownField = new KingOverrides(Map.of("north", Map.of(KingOverrides.SUCCESSION,
            JsonParser.parseString("{\"nope\": 1}").getAsJsonObject())));
        assertThrows(IllegalArgumentException.class,
            () -> unknownField.check(KingOverrides.SUCCESSION, SuccessionSettings.defaults(), SuccessionSettings.class));
        var unknownSection = new KingOverrides(Map.of("north", Map.of("housing", new JsonObject())));
        assertThrows(IllegalArgumentException.class, unknownSection::validate);
        var badId = new KingOverrides(Map.of("../x", Map.of()));
        assertThrows(IllegalArgumentException.class, badId::validate);
    }

    @Test void dimensionPermissionsAllowAllWhenEmptyAndValidateIds() {
        assertTrue(WorldAccessSettings.defaults().allows("minecraft:the_end"));
        var limited = new WorldAccessSettings(List.of("minecraft:overworld"));
        limited.validate();
        assertTrue(limited.allows("minecraft:overworld"));
        assertFalse(limited.allows("minecraft:the_nether"));
        assertThrows(IllegalArgumentException.class, () -> new WorldAccessSettings(List.of("Overworld")).validate());
    }

    // --- Panel settings editing ---

    @Test void settingsScopesEditOnlyExistingSingleValues() {
        var housing = HousingSettings.defaults();
        assertEquals(6, SettingsScopes.edit(housing, HousingSettings.class, "fatigueDays", "6").fatigueDays());
        assertTrue(SettingsScopes.edit(housing, HousingSettings.class, "characteristics", "true").characteristics());
        assertThrows(IllegalArgumentException.class, () -> SettingsScopes.edit(housing, HousingSettings.class, "characteristics", "yes"));
        assertThrows(IllegalArgumentException.class, () -> SettingsScopes.edit(housing, HousingSettings.class, "fatigueDays", "six"));
        assertThrows(IllegalArgumentException.class, () -> SettingsScopes.edit(housing, HousingSettings.class, "fatigueDays", "1.5"));
        assertThrows(IllegalArgumentException.class, () -> SettingsScopes.edit(housing, HousingSettings.class, "fatigueDays", "99"),
            "the edited settings are validated");
        assertThrows(IllegalArgumentException.class, () -> SettingsScopes.edit(housing, HousingSettings.class, "unknown", "1"));
        assertThrows(IllegalArgumentException.class,
            () -> SettingsScopes.edit(ProviderSettings.defaults(), ProviderSettings.class, "kings", "{}"), "maps stay file-only");
    }

    @Test void settingsPageShowsOneScopesLoadErrorWithoutHidingOthers() throws IOException {
        write(directory.resolve(HousingSettings.FILE_NAME), "{\"roofHeight\": 99, \"configVersion\": 1}");
        var scopes = SettingsScopes.read(directory);
        assertTrue(scopes.get("housing").get(SettingsScopes.ERROR).contains("roofHeight"));
        assertEquals("false", scopes.get("governance").get("allowForcedFines"));
        assertEquals(SettingsScopes.FILES.size(), scopes.size());
    }

    // --- Journal ---

    @Test void journalFiltersByImportanceDayRangeAndCitizen() {
        var events = JournalEntries.of(List.of(
            new MemoryEvent(5, "war", "Declared war on south"),
            new MemoryEvent(2, "visitor", "Steve entered"),
            new MemoryEvent(3, "construction", "Citizen abc-123 finished a wall"),
            new MemoryEvent(5, "war", "Declared war on south"),
            new MemoryEvent(MemoryEvent.UNKNOWN_DAY, "legacy", "old line")));
        assertEquals(4, events.size(), "duplicates from both logs are merged");
        assertEquals("war", events.getFirst().category());
        assertEquals("legacy", events.getLast().category(), "unknown days sort as oldest");
        assertEquals(List.of("war", "construction", "legacy"), categories(JournalEntries.filter(events, filter("important", AdminQuery.NO_DAY, AdminQuery.NO_DAY, ""))));
        assertEquals(List.of("war"), categories(JournalEntries.filter(events, filter("critical", AdminQuery.NO_DAY, AdminQuery.NO_DAY, ""))));
        assertEquals(List.of("visitor"), categories(JournalEntries.filter(events, filter("routine", AdminQuery.NO_DAY, AdminQuery.NO_DAY, ""))));
        assertEquals(List.of("construction", "visitor"), categories(JournalEntries.filter(events, filter("", 2, 3, ""))));
        assertEquals(List.of("war", "construction", "visitor"), categories(JournalEntries.filter(events, filter("", 2, AdminQuery.NO_DAY, ""))));
        assertEquals(List.of("construction"), categories(JournalEntries.filter(events, filter("", AdminQuery.NO_DAY, AdminQuery.NO_DAY, "ABC-123"))));
    }

    private static JournalEntries.Filter filter(String importance, int from, int to, String citizen) {
        return new JournalEntries.Filter("", "", importance, citizen, from, to);
    }

    private static List<String> categories(List<MemoryEvent> events) {
        return events.stream().map(MemoryEvent::category).toList();
    }

    @Test void queryValidatesSubjectImportanceAndDays() {
        var query = AdminQuery.of("journal", "north", 0, "", "", "abc-123", "important", 2, 9);
        assertEquals("abc-123", query.subject());
        assertEquals(2, query.fromDay());
        assertEquals(64, AdminQuery.of("templates", "north", 0, "", "", "t".repeat(64), "", AdminQuery.NO_DAY, AdminQuery.NO_DAY).subject().length(),
            "every template ID BehaviorMachine allows is a valid subject");
        assertThrows(IllegalArgumentException.class, () -> AdminQuery.of("journal", "", 0, "", "", "a b", "", -1, -1));
        assertThrows(IllegalArgumentException.class, () -> AdminQuery.of("journal", "", 0, "", "", "", "loud", -1, -1));
        assertThrows(IllegalArgumentException.class, () -> AdminQuery.of("journal", "", 0, "", "", "", "", 5, 2));
        assertThrows(IllegalArgumentException.class, () -> AdminQuery.of("journal", "", 0, "", "", "", "", -7, -1));
        assertThrows(IllegalArgumentException.class, () -> AdminQuery.of("journal", "", 0, "", "", "", "", 0, AdminQuery.MAX_DAY + 1));
    }

    // --- State machine inspector ---

    private static BehaviorMachine machine() {
        return BehaviorMachine.parse("""
            {"id":"farm","initialState":"find",
             "states":{"find":{"action":"find_block","arguments":{"block":"wheat"},"onSuccess":"harvest","onFailure":"rest"},
                       "harvest":{"action":"harvest","onSuccess":"find","onFailure":"rest"},
                       "rest":{"action":"wait","onSuccess":"STOP"},
                       "orphan":{"action":"wait","onSuccess":"find"}}}
            """);
    }

    private static CitizenState worker(String template, String state, boolean completed) {
        var citizen = new CitizenState();
        citizen.template = template;
        citizen.completed = completed;
        if (state != null) citizen.interpreter = new com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter(machine(), state);
        return citizen;
    }

    @Test void templateInspectorListsStatesBreadthFirstWithEdgesDiagnosticsAndActiveWorkers() {
        var kingdom = new KingdomState();
        BehaviorMachine machine = machine();
        kingdom.templates.put("farm", machine);
        kingdom.templateHistory().publish(machine);
        kingdom.workers.addAll(List.of(worker("farm", "harvest", false), worker("farm", "harvest", false),
            worker("farm", null, false), worker("other", "find", false)));
        var rows = TemplateInspector.rows(kingdom, "farm");
        assertEquals(List.of("", "find", "harvest", "rest", "orphan"), rows.stream().map(r -> r.id()).toList());
        var overview = rows.getFirst().fields();
        assertTrue(overview.get("validation").contains("unreachable states: [orphan]"));
        assertTrue(overview.get("workers by state").contains("harvest: 2"));
        assertEquals("2", rows.get(2).fields().get("workers here"));
        assertEquals("success:harvest, failure:rest", rows.get(1).fields().get(TemplateInspector.EDGES));
        assertEquals("No template missing", TemplateInspector.rows(kingdom, "missing").getFirst().title());

        var graph = TemplateGraph.of(rows);
        assertEquals(4, graph.nodes().size(), "the overview row is not a state");
        var columns = graph.nodes().stream().collect(java.util.stream.Collectors.toMap(TemplateGraph.Node::id, TemplateGraph.Node::column));
        assertEquals(Map.of("find", 0, "harvest", 1, "rest", 1, "orphan", 2), columns);
        assertEquals(3, graph.columns());
        assertEquals(4, graph.totalStates());
        assertEquals(4, TemplateGraph.of(rows.subList(0, 3)).totalStates(), "a partial page still knows the template's size");
        assertTrue(graph.edges().contains(new TemplateGraph.Edge("rest", "success", "STOP")));
    }

    @Test void templateInspectorShowsHowKeptVersionsDiffer() {
        var kingdom = new KingdomState();
        BehaviorMachine first = BehaviorMachine.parse("""
            {"id":"farm","initialState":"find","states":{"find":{"action":"wait","onSuccess":"STOP"},"gone":{"action":"wait"}}}
            """);
        kingdom.templateHistory().publish(first);
        BehaviorMachine live = machine();
        kingdom.templateHistory().publish(live);
        kingdom.templates.put("farm", live);
        var previous = TemplateInspector.rows(kingdom, "farm").getLast();
        assertTrue(previous.title().startsWith("Previous version"));
        String diff = previous.fields().get("compared with live");
        assertTrue(diff.contains("gone: removed since") && diff.contains("harvest: added since") && diff.contains("find: changed since"), diff);
    }

    @Test void graphEdgeTextIsParsedDefensively() {
        var graph = TemplateGraph.of(List.of(new com.swishhyy.artificialsovereignty.network.AdminView.Row("a", "a",
            Map.of(TemplateInspector.EDGES, "success:b, junk, :x, failure:"), Map.of())));
        assertEquals(List.of(new TemplateGraph.Edge("a", "success", "b")), graph.edges());
        assertEquals(0, TemplateGraph.of(List.of()).columns());
    }

    // --- Example configurations ---

    @Test void everyExampleConfigurationLoadsValidatesAndNeedsNoMigration() throws IOException {
        List<Path> sets;
        try (Stream<Path> children = Files.list(EXAMPLES)) {
            sets = children.filter(Files::isDirectory).sorted().toList();
        }
        assertEquals(List.of("dedicated-server", "large-population", "low-resource", "multiple-providers", "peaceful",
            "player-protected", "single-ollama", "warfare"), sets.stream().map(p -> p.getFileName().toString()).toList());
        Path twoKings = EXAMPLES.resolve("two-kings.json");
        assertEquals(ConfigVersions.CURRENT, read(twoKings).get(ConfigVersions.KEY).getAsInt());
        Files.copy(twoKings, directory.resolve(ModConfiguration.FILE_NAME));
        assertEquals(2, ModConfiguration.load(directory).kings().size());
        for (Path set : sets) {
            Path copy = directory.resolve(set.getFileName().toString());
            Files.createDirectories(copy);
            List<Path> files;
            try (Stream<Path> children = Files.walk(set)) {
                files = children.filter(Files::isRegularFile).sorted().toList();
            }
            assertTrue(files.stream().anyMatch(f -> f.getFileName().toString().equals(ModConfiguration.FILE_NAME)), set + " has a config.json");
            for (Path file : files) {
                // Kept in the same folders as the live config, e.g. server/performance.json.
                String name = set.relativize(file).toString().replace('\\', '/');
                var type = FILE_TYPES.get(name);
                assertTrue(type != null, "unknown example file " + file);
                String text = Files.readString(file, StandardCharsets.UTF_8);
                assertEquals(ConfigVersions.CURRENT, read(file).get(ConfigVersions.KEY).getAsInt(), file + " is at the current version");
                assertFalse(text.matches("(?s).*(sk-[A-Za-z0-9]|api_key=|Bearer ).*"), file + " must not contain a credential");
                Files.createDirectories(copy.resolve(name).getParent());
                Files.copy(file, copy.resolve(name));
                load(copy, name, type);
                assertFalse(Files.exists(copy.resolve(name + ".v0.bak")), file + " triggered a migration");
            }
            Path overrides = copy.resolve(KingOverrides.FILE_NAME);
            if (Files.exists(overrides)) {
                var loaded = KingOverrides.load(copy);
                loaded.check(KingOverrides.SUCCESSION, SuccessionSettings.defaults(), SuccessionSettings.class);
                loaded.check(KingOverrides.PLAYERS, PlayerSettings.defaults(), PlayerSettings.class);
            }
        }
    }

    private static <T extends SettingsFile.Validated> void load(Path directory, String name, Class<T> type) {
        SettingsFile.load(directory, name, type, () -> { throw new AssertionError("example " + name + " was not copied"); });
    }
}
