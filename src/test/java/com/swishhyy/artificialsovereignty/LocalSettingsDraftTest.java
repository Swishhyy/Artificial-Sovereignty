package com.swishhyy.artificialsovereignty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.config.SettingsFile;
import com.swishhyy.artificialsovereignty.llm.ProviderSettings;
import com.swishhyy.artificialsovereignty.world.admin.LocalSettingsDraft;
import com.swishhyy.artificialsovereignty.world.admin.SettingsCategory;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The Mod Menu screen's local draft: whole-file validation, all-or-nothing saves, secrets as names only. */
class LocalSettingsDraftTest {
    private static final SettingsCategory.Section LIMITS = section(SettingsCategory.PERFORMANCE, "Limits");
    private static final SettingsCategory.Section PROVIDERS = section(SettingsCategory.AI_SETTINGS, "Provider reliability");
    private static final SettingsCategory.Section WORLD = section(SettingsCategory.WORLD, "World rules");

    @TempDir Path directory;

    @BeforeEach void globalFilesOnly() {
        SettingsFile.useWorldDirectory(null);
    }

    @Test void everySectionResolvesToALoadedScope() {
        var draft = LocalSettingsDraft.load(directory);
        var names = new HashSet<String>();
        for (var scope : SettingsCategory.scopes()) assertTrue(names.add(scope.fileName()), scope.fileName());
        for (SettingsCategory category : SettingsCategory.values())
            for (SettingsCategory.Section section : category.sections()) {
                assertNull(draft.loadError(section.scopeName()), section.label());
                assertFalse(draft.values(section).isEmpty(), section.label() + " shows no values");
            }
    }

    @Test void crossFieldEditsAreValidatedTogetherOnSave() throws IOException {
        var draft = LocalSettingsDraft.load(directory);
        // Each step alone would break maxBackoffMillis >= baseBackoffMillis; together they are valid.
        draft.set(PROVIDERS, "maxBackoffMillis", "500");
        assertNotNull(draft.problem("providers"));
        draft.set(PROVIDERS, "baseBackoffMillis", "200");
        assertNull(draft.problem("providers"));
        assertEquals(List.of(), draft.save());
        ProviderSettings saved = ProviderSettings.load(directory);
        assertEquals(500, saved.maxBackoffMillis());
        assertEquals(200, saved.baseBackoffMillis());
    }

    @Test void anInvalidChangedFileBlocksEveryWrite() throws IOException {
        var draft = LocalSettingsDraft.load(directory);
        String providersBefore = Files.readString(directory.resolve(ProviderSettings.FILE_NAME));
        String configBefore = Files.readString(directory.resolve(ModConfiguration.FILE_NAME));
        draft.set(PROVIDERS, "maxRetries", "4");
        draft.set(LIMITS, "maxVillagersPerKing", "9999");
        List<String> problems = draft.save();
        assertEquals(1, problems.size());
        assertTrue(problems.getFirst().startsWith("config.json"), problems.toString());
        assertEquals(providersBefore, Files.readString(directory.resolve(ProviderSettings.FILE_NAME)));
        assertEquals(configBefore, Files.readString(directory.resolve(ModConfiguration.FILE_NAME)));
        assertTrue(draft.changed());
    }

    @Test void malformedValuesAreRejectedBeforeTheyReachTheDraft() {
        var draft = LocalSettingsDraft.load(directory);
        assertThrows(IllegalArgumentException.class, () -> draft.set(LIMITS, "maxTotalVillagers", "many"));
        assertThrows(IllegalArgumentException.class, () -> draft.set(WORLD, "allowWorldEdits", "yes"));
        assertThrows(IllegalArgumentException.class, () -> draft.set(WORLD, "protectedAreas", "[]"));
        assertThrows(IllegalArgumentException.class, () -> draft.set(LIMITS, "unknown", "1"));
        assertThrows(IllegalArgumentException.class, () -> draft.set(LIMITS, "maxTotalVillagers", "1\n2"));
        assertFalse(draft.changed());
        draft.set(LIMITS, "maxTotalVillagers", "1.5");
        assertNotNull(draft.problem(SettingsCategory.CONFIG_SCOPE), "a fraction in an int field must be reported");
    }

    @Test void kingsAreAddedEditedAndRemovedWithSecretsKeptAsNames() throws IOException {
        var draft = LocalSettingsDraft.load(directory);
        draft.addKing("north");
        assertThrows(IllegalArgumentException.class, () -> draft.addKing("north"));
        assertThrows(IllegalArgumentException.class, () -> draft.addKing("bad id"));
        assertThrows(IllegalArgumentException.class, () -> draft.setKing("north", "id", "south"));
        assertThrows(IllegalArgumentException.class, () -> draft.setKing("north", "cliCommand", "rm"));
        draft.setKing("north", "provider", "openai");
        draft.setKing("north", "endpoint", "https://api.openai.com/v1");
        draft.setKing("north", "apiKeyEnvironmentVariable", "sk-proj-abc123-pasted-key");
        assertTrue(draft.problem(SettingsCategory.CONFIG_SCOPE).contains("NAME"));
        assertFalse(draft.save().isEmpty());
        assertFalse(Files.readString(directory.resolve(ModConfiguration.FILE_NAME)).contains("sk-proj"));
        draft.setKing("north", "apiKeyEnvironmentVariable", "AS_TEST_UNSET_VARIABLE_FOR_DRAFT");
        assertEquals("unset", draft.keyStatus("north"));
        assertEquals("openai", draft.validatedKing("north").provider());
        draft.removeKing("king_1");
        assertEquals(List.of(), draft.save());
        var saved = ModConfiguration.load(directory);
        assertEquals(List.of("north"), saved.kings().stream().map(ModConfiguration.King::id).toList());
        assertFalse(saved.kings().getFirst().enabled());
        assertEquals("AS_TEST_UNSET_VARIABLE_FOR_DRAFT", saved.kings().getFirst().apiKeyEnvironmentVariable());
    }

    @Test void resetRestoresSingleValuesButKeepsListsAndKings() throws IOException {
        var config = ModConfiguration.defaults().addProtectedArea(new ModConfiguration.ProtectedArea("minecraft:overworld", 0, 0, 32));
        config.save(directory);
        var draft = LocalSettingsDraft.load(directory);
        draft.set(WORLD, "maxClaimRadius", "100");
        draft.reset(WORLD);
        assertEquals("64", draft.values(WORLD).get("maxClaimRadius"));
        assertEquals(List.of(), draft.save());
        var saved = ModConfiguration.load(directory);
        assertEquals(1, saved.world().protectedAreas().size());
        assertEquals(List.of("king_1"), saved.kings().stream().map(ModConfiguration.King::id).toList());
    }

    @Test void anUnreadableFileStaysReadOnlyAndUntouched() throws IOException {
        Path broken = directory.resolve(ProviderSettings.FILE_NAME);
        Files.writeString(broken, "{ not json", StandardCharsets.UTF_8);
        var draft = LocalSettingsDraft.load(directory);
        assertNotNull(draft.loadError("providers"));
        assertTrue(draft.values(PROVIDERS).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> draft.set(PROVIDERS, "maxRetries", "1"));
        assertThrows(IllegalArgumentException.class, () -> draft.reset(PROVIDERS));
        draft.set(LIMITS, "maxRequestsPerMinute", "5");
        assertEquals(List.of(), draft.save());
        assertEquals("{ not json", Files.readString(broken));
        assertEquals(5, ModConfiguration.load(directory).limits().maxRequestsPerMinute());
    }

    @Test void kingFieldsMissingFromTheFileCanStillBeSet() throws IOException {
        Files.writeString(directory.resolve(ModConfiguration.FILE_NAME), "{\"rules\":{\"recruitmentBread\":5,\"dailyUpkeepBread\":1,"
            + "\"minimumBedLight\":5,\"requireDedicatedBed\":true,\"requireSafeBed\":true,\"allowPlayerHostility\":true,"
            + "\"allowKingWarfare\":true,\"allowPlayerJoining\":true},\"limits\":{\"maxTotalVillagers\":128,"
            + "\"maxVillagersPerKing\":64,\"maxRequestsPerMinute\":3,\"reviewIntervalDays\":1,\"maxBehaviorStepsPerTick\":8},"
            + "\"kings\":[{\"id\":\"cli_king\",\"enabled\":false,\"provider\":\"cli\",\"model\":\"m\",\"cliCommand\":[\"tool\"],"
            + "\"startingVillagers\":1,\"startingBread\":10,\"deathPolicy\":\"succession\"}]}", StandardCharsets.UTF_8);
        var draft = LocalSettingsDraft.load(directory);
        assertNull(draft.loadError(SettingsCategory.CONFIG_SCOPE));
        var values = draft.kingValues("cli_king", SettingsCategory.AI_PROVIDERS.kingFields());
        assertEquals("", values.get("apiKeyEnvironmentVariable"));
        assertEquals("", values.get("endpoint"));
        assertFalse(draft.changed());
        draft.setKing("cli_king", "apiKeyEnvironmentVariable", "TOOL_KEY");
        assertNull(draft.problem(SettingsCategory.CONFIG_SCOPE));
    }

    private static SettingsCategory.Section section(SettingsCategory category, String label) {
        return category.sections().stream().filter(section -> section.label().equals(label)).findFirst().orElseThrow();
    }
}
