package com.swishhyy.artificialsovereignty.world.admin;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.construction.ConstructionSettings;
import com.swishhyy.artificialsovereignty.economy.EconomySettings;
import com.swishhyy.artificialsovereignty.farming.FarmingSettings;
import com.swishhyy.artificialsovereignty.military.WarfareSettings;
import com.swishhyy.artificialsovereignty.update.UpdateSettings;
import com.swishhyy.artificialsovereignty.world.dimensions.DimensionSettings;
import com.swishhyy.artificialsovereignty.world.navigation.NavigationSettings;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Pages of the local settings editor (the Mod Menu configuration screen). Each page shows sections of
 * the existing settings files; the panel's {@link SettingsScopes} are reused, and the files the panel
 * does not offer are declared here so the server panel is unchanged.
 */
public enum SettingsCategory {
    GENERAL("General", List.of(), List.of(section("Updates", "updates"))),
    AI_PROVIDERS("AI Providers", List.of("provider", "model", "endpoint", "apiKeyEnvironmentVariable"), List.of()),
    AI_SETTINGS("AI Settings", List.of(), List.of(section("Provider reliability", "providers"))),
    KINGDOMS("Kingdoms", List.of("enabled", "startingVillagers", "startingBread", "starterBeds", "deathPolicy"),
        List.of(section("Succession", "succession"))),
    WORLD("World", List.of(), List.of(member("World rules", "world"), section("Dimensions", "dimensions"),
        section("Navigation", "navigation"), section("Construction", "construction"), section("Housing", "housing"))),
    PERFORMANCE("Performance", List.of(), List.of(member("Limits", "limits"), section("Scheduling", "performance"))),
    GAMEPLAY("Gameplay", List.of(), List.of(member("Rules", "rules"), section("Players", "players"),
        section("Economy", "economy"), section("Farming", "farming"), section("Warfare", "warfare"),
        section("Governance", "governance"))),
    DIAGNOSTICS("Diagnostics", List.of(), List.of());

    /** Name of config.json's scope; a compile-time constant so the enum constants above can use it. */
    public static final String CONFIG_SCOPE = "config";
    /** Scope of config.json itself; its rules, limits and world objects appear as member sections. */
    public static final SettingsScopes.Scope<ModConfiguration> CONFIG =
        new SettingsScopes.Scope<>(CONFIG_SCOPE, ModConfiguration.FILE_NAME, ModConfiguration.class, ModConfiguration::defaults);
    /** Settings files the server panel does not offer, editable only from the local editor. */
    private static final List<SettingsScopes.Scope<?>> LOCAL_FILES = List.of(
        new SettingsScopes.Scope<>("updates", UpdateSettings.FILE_NAME, UpdateSettings.class, UpdateSettings::defaults),
        new SettingsScopes.Scope<>("dimensions", DimensionSettings.FILE_NAME, DimensionSettings.class, DimensionSettings::defaults),
        new SettingsScopes.Scope<>("navigation", NavigationSettings.FILE_NAME, NavigationSettings.class, NavigationSettings::defaults),
        new SettingsScopes.Scope<>("construction", ConstructionSettings.FILE_NAME, ConstructionSettings.class, ConstructionSettings::defaults),
        new SettingsScopes.Scope<>("economy", EconomySettings.FILE_NAME, EconomySettings.class, EconomySettings::defaults),
        new SettingsScopes.Scope<>("farming", FarmingSettings.FILE_NAME, FarmingSettings.class, FarmingSettings::defaults),
        new SettingsScopes.Scope<>("warfare", WarfareSettings.FILE_NAME, WarfareSettings.class, WarfareSettings::defaults));

    /**
     * One block of fields on a page: a whole settings file, or one object inside config.json.
     *
     * @param member the config.json object (rules, limits, world), or null for a whole file
     */
    public record Section(String label, String scopeName, String member) {}

    private final String label;
    private final List<String> kingFields;
    private final List<Section> sections;

    SettingsCategory(String label, List<String> kingFields, List<Section> sections) {
        this.label = label;
        this.kingFields = kingFields;
        this.sections = sections;
    }

    public String label() { return label; }

    /** Fields of the selected King this page edits; empty when the page has no King selector. */
    public List<String> kingFields() { return kingFields; }

    public List<Section> sections() { return sections; }

    /** config.json, the panel's files and the local-only files, each once. */
    public static List<SettingsScopes.Scope<?>> scopes() {
        var scopes = new ArrayList<SettingsScopes.Scope<?>>();
        scopes.add(CONFIG);
        scopes.addAll(SettingsScopes.FILES);
        scopes.addAll(LOCAL_FILES);
        var names = new LinkedHashSet<String>();
        for (var scope : scopes)
            if (!names.add(scope.name())) throw new IllegalStateException("Duplicate settings scope " + scope.name());
        return List.copyOf(scopes);
    }

    private static Section section(String label, String scopeName) {
        return new Section(label, scopeName, null);
    }

    private static Section member(String label, String member) {
        return new Section(label, CONFIG_SCOPE, member);
    }
}
