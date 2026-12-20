package com.swishhyy.artificialsovereignty.config;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * Server-owned configuration. Secrets are looked up in environment variables, not serialized.
 * The example King is disabled to prevent unexpected paid inference.
 */
public record ModConfiguration(Rules rules, Limits limits, List<King> kings, WorldRules world) implements SettingsFile.Validated {
    public static final String FILE_NAME = "config.json";
    public static final int MAX_PROTECTED_AREAS = 256;
    public static final int MAX_PROTECTED_RADIUS = 10000;

    public ModConfiguration(Rules rules, Limits limits, List<King> kings) {
        this(rules, limits, kings, WorldRules.defaults());
    }

    public ModConfiguration { if (world == null) world = WorldRules.defaults(); }

    public record ProtectedArea(String dimension, int x, int z, int radius) {}

    public record WorldRules(boolean allowWorldEdits, int maxClaimRadius, boolean inheritHistory,
                             boolean automaticSpawn, String communication, List<ProtectedArea> protectedAreas, String membershipMode) {
        public WorldRules {
            if (membershipMode == null) membershipMode = "invitation";
        }
        public WorldRules(boolean allowWorldEdits, int maxClaimRadius, boolean inheritHistory,
                          boolean automaticSpawn, String communication, List<ProtectedArea> protectedAreas) {
            this(allowWorldEdits, maxClaimRadius, inheritHistory, automaticSpawn, communication, protectedAreas, "invitation");
        }
        public static WorldRules defaults() {
            return new WorldRules(true, 64, true, true, "instant", List.of());
        }
    }
    private static final Set<String> PROVIDERS = Set.of(
        "ollama", "openai", "openai_compatible", "anthropic", "gemini", "cli"
    );

    public record Rules(int recruitmentBread, int dailyUpkeepBread, int minimumBedLight,
                        boolean requireDedicatedBed, boolean requireSafeBed,
                        boolean allowPlayerHostility, boolean allowKingWarfare,
                        boolean allowPlayerJoining, Boolean kingLabours) {
        public Rules(int recruitmentBread, int dailyUpkeepBread, int minimumBedLight, boolean requireDedicatedBed, boolean requireSafeBed,
                     boolean allowPlayerHostility, boolean allowKingWarfare, boolean allowPlayerJoining) {
            this(recruitmentBread, dailyUpkeepBread, minimumBedLight, requireDedicatedBed, requireSafeBed, allowPlayerHostility,
                allowKingWarfare, allowPlayerJoining, null);
        }

        /** Whether a King with citizens may take labour jobs himself; off unless set (older files lack it). */
        public boolean kingMayLabour() {
            return Boolean.TRUE.equals(kingLabours);
        }
    }

    /**
     * @param reviewIntervalMinutes real minutes between a King's scheduled reviews; null in older files, which then
     *                              keep a deliberately slower reviewIntervalDays above 1 and otherwise get the default
     */
    public record Limits(int maxTotalVillagers, int maxVillagersPerKing,
                         int maxRequestsPerMinute, int reviewIntervalDays,
                         int maxBehaviorStepsPerTick, Integer reviewIntervalMinutes) {
        public static final int DEFAULT_REVIEW_MINUTES = 5;
        public static final int MAX_REVIEW_MINUTES = 1440;
        private static final long TICKS_PER_MINUTE = 1200;
        private static final long TICKS_PER_DAY = 24000;

        public Limits(int maxTotalVillagers, int maxVillagersPerKing, int maxRequestsPerMinute, int reviewIntervalDays,
                      int maxBehaviorStepsPerTick) {
            this(maxTotalVillagers, maxVillagersPerKing, maxRequestsPerMinute, reviewIntervalDays, maxBehaviorStepsPerTick, null);
        }

        /** Server ticks from one scheduled review to the next. */
        public long reviewIntervalTicks() {
            if (reviewIntervalMinutes != null) return reviewIntervalMinutes * TICKS_PER_MINUTE;
            return reviewIntervalDays > 1 ? reviewIntervalDays * TICKS_PER_DAY : DEFAULT_REVIEW_MINUTES * TICKS_PER_MINUTE;
        }
    }

    public record King(String id, boolean enabled, String provider, String model,
                       String endpoint, String apiKeyEnvironmentVariable,
                       List<String> cliCommand, int startingVillagers, int startingBread,
                       String deathPolicy, java.util.Map<String, Integer> startingItems, int starterBeds) {
        public King {
            if (startingItems == null) startingItems = java.util.Map.of();
        }
        public King(String id, boolean enabled, String provider, String model, String endpoint, String apiKeyEnvironmentVariable,
                    List<String> cliCommand, int startingVillagers, int startingBread, String deathPolicy) {
            this(id, enabled, provider, model, endpoint, apiKeyEnvironmentVariable, cliCommand,
                startingVillagers, startingBread, deathPolicy, java.util.Map.of(), 0);
        }
    }

    public static ModConfiguration defaults() {
        return new ModConfiguration(
            new Rules(5, 1, 5, true, true, true, true, true),
            new Limits(128, 64, 3, 1, 8, Limits.DEFAULT_REVIEW_MINUTES),
            List.of(new King("king_1", false, "ollama", "llama3.2",
                "http://127.0.0.1:11434", "", List.of(), 1, 10, "succession"))
        );
    }

    /** Loads config.json (generating defaults when missing); an invalid file is never reset. */
    public static ModConfiguration load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, ModConfiguration.class, ModConfiguration::defaults);
    }

    public void save(Path directory) throws IOException {
        SettingsFile.save(directory, FILE_NAME, this);
    }

    @Override public void validate() {
        validate(this);
    }

    /** Adds a protected area; the dimension must be a namespaced ID such as minecraft:overworld. */
    public ModConfiguration addProtectedArea(ProtectedArea area) {
        if (area.dimension() == null || !area.dimension().matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
            throw new IllegalArgumentException("Dimension must be a namespaced ID such as minecraft:overworld");
        var areas = new java.util.ArrayList<>(world.protectedAreas);
        areas.add(area);
        return withProtectedAreas(areas);
    }

    /** Removes the protected area at {@code index} (0-based, as listed on the Settings page). */
    public ModConfiguration removeProtectedArea(int index) {
        if (index < 0 || index >= world.protectedAreas.size())
            throw new IllegalArgumentException("No protected area " + index + "; there are " + world.protectedAreas.size());
        var areas = new java.util.ArrayList<>(world.protectedAreas);
        areas.remove(index);
        return withProtectedAreas(areas);
    }

    private ModConfiguration withProtectedAreas(List<ProtectedArea> areas) {
        var next = new ModConfiguration(rules, limits, kings, new WorldRules(world.allowWorldEdits, world.maxClaimRadius,
            world.inheritHistory, world.automaticSpawn, world.communication, List.copyOf(areas), world.membershipMode));
        validate(next);
        return next;
    }

    public ModConfiguration editKing(String id, String field, String value) {
        if (value == null || value.length() > 256) throw new IllegalArgumentException("Invalid value");
        if (field.equals("apiKeyEnvironmentVariable"))
            throw new IllegalArgumentException("Configure secret bindings in the server file");
        var updated = new java.util.ArrayList<King>();
        boolean found = false;
        for (King k : kings) {
            if (!k.id.equals(id)) { updated.add(k); continue; }
            found = true;
            if ((field.equals("endpoint") || field.equals("provider")) && k.apiKeyEnvironmentVariable != null
                && !k.apiKeyEnvironmentVariable.isBlank())
                throw new IllegalArgumentException("Change authenticated providers in the server file");
            if (!Set.of("enabled", "provider", "model", "endpoint", "deathPolicy", "apiKeyEnvironmentVariable", "startingVillagers", "startingBread", "starterBeds").contains(field))
                throw new IllegalArgumentException("Unsupported editable field");
            if (field.equals("enabled") && !Set.of("true", "false").contains(value))
                throw new IllegalArgumentException("Expected true or false");
            updated.add(new King(k.id, field.equals("enabled") ? Boolean.parseBoolean(value) : k.enabled,
                field.equals("provider") ? value : k.provider, field.equals("model") ? value : k.model,
                field.equals("endpoint") ? value : k.endpoint,
                field.equals("apiKeyEnvironmentVariable") ? value : k.apiKeyEnvironmentVariable,
                k.cliCommand, field.equals("startingVillagers") ? Integer.parseInt(value) : k.startingVillagers,
                field.equals("startingBread") ? Integer.parseInt(value) : k.startingBread,
                field.equals("deathPolicy") ? value : k.deathPolicy, k.startingItems,
                field.equals("starterBeds") ? Integer.parseInt(value) : k.starterBeds));
        }
        if (!found) throw new IllegalArgumentException("Unknown King");
        var next = new ModConfiguration(rules, limits, List.copyOf(updated), world);
        validate(next);
        return next;
    }

    public ModConfiguration addKing(String id) {
        var updated = new java.util.ArrayList<>(kings);
        if (updated.size() >= 64) throw new IllegalArgumentException("King configuration limit");
        updated.add(new King(id, false, "ollama", "llama3.2", "http://127.0.0.1:11434",
            "", List.of(), 1, 10, "succession"));
        var next = new ModConfiguration(rules, limits, List.copyOf(updated), world);
        validate(next);
        return next;
    }

    public ModConfiguration editLimits(String field, String value) {
        int n = Integer.parseInt(value);
        var updated = new Limits(field.equals("maxTotalVillagers") ? n : limits.maxTotalVillagers,
            field.equals("maxVillagersPerKing") ? n : limits.maxVillagersPerKing,
            field.equals("maxRequestsPerMinute") ? n : limits.maxRequestsPerMinute,
            field.equals("reviewIntervalDays") ? n : limits.reviewIntervalDays,
            field.equals("maxBehaviorStepsPerTick") ? n : limits.maxBehaviorStepsPerTick,
            field.equals("reviewIntervalMinutes") ? Integer.valueOf(n) : limits.reviewIntervalMinutes);
        if (!Set.of("maxTotalVillagers","maxVillagersPerKing","maxRequestsPerMinute","reviewIntervalDays",
            "maxBehaviorStepsPerTick","reviewIntervalMinutes").contains(field)) throw new IllegalArgumentException("Unknown limit");
        var next = new ModConfiguration(rules, updated, kings, world);
        validate(next);
        return next;
    }

    public ModConfiguration editGlobal(String scope, String field, String value) {
        if ("limits".equals(scope)) return editLimits(field, value);
        boolean flag = "true".equals(value);
        if ("rules".equals(scope)) {
            Rules next = switch (field) {
                case "recruitmentBread" -> new Rules(Integer.parseInt(value), rules.dailyUpkeepBread, rules.minimumBedLight, rules.requireDedicatedBed, rules.requireSafeBed, rules.allowPlayerHostility, rules.allowKingWarfare, rules.allowPlayerJoining, rules.kingLabours);
                case "dailyUpkeepBread" -> new Rules(rules.recruitmentBread, Integer.parseInt(value), rules.minimumBedLight, rules.requireDedicatedBed, rules.requireSafeBed, rules.allowPlayerHostility, rules.allowKingWarfare, rules.allowPlayerJoining, rules.kingLabours);
                case "minimumBedLight" -> new Rules(rules.recruitmentBread, rules.dailyUpkeepBread, Integer.parseInt(value), rules.requireDedicatedBed, rules.requireSafeBed, rules.allowPlayerHostility, rules.allowKingWarfare, rules.allowPlayerJoining, rules.kingLabours);
                default -> {
                    if (!Set.of("requireDedicatedBed","requireSafeBed","allowPlayerHostility","allowKingWarfare","allowPlayerJoining","kingLabours").contains(field)
                        || !Set.of("true","false").contains(value)) throw new IllegalArgumentException("Invalid rule or boolean");
                    yield new Rules(rules.recruitmentBread, rules.dailyUpkeepBread, rules.minimumBedLight,
                        field.equals("requireDedicatedBed") ? flag : rules.requireDedicatedBed,
                        field.equals("requireSafeBed") ? flag : rules.requireSafeBed,
                        field.equals("allowPlayerHostility") ? flag : rules.allowPlayerHostility,
                        field.equals("allowKingWarfare") ? flag : rules.allowKingWarfare,
                        field.equals("allowPlayerJoining") ? flag : rules.allowPlayerJoining,
                        field.equals("kingLabours") ? Boolean.valueOf(flag) : rules.kingLabours);
                }
            };
            var updated = new ModConfiguration(next, limits, kings, world);
            validate(updated);
            return updated;
        }
        if ("world".equals(scope)) {
            if (!Set.of("allowWorldEdits","maxClaimRadius","inheritHistory","automaticSpawn","communication","membershipMode").contains(field))
                throw new IllegalArgumentException("Unknown world setting");
            if (Set.of("allowWorldEdits","inheritHistory","automaticSpawn").contains(field) && !Set.of("true","false").contains(value))
                throw new IllegalArgumentException("Expected true or false");
            var next = new WorldRules(field.equals("allowWorldEdits") ? flag : world.allowWorldEdits,
                field.equals("maxClaimRadius") ? Integer.parseInt(value) : world.maxClaimRadius,
                field.equals("inheritHistory") ? flag : world.inheritHistory,
                field.equals("automaticSpawn") ? flag : world.automaticSpawn,
                field.equals("communication") ? value : world.communication, world.protectedAreas,
                field.equals("membershipMode") ? value : world.membershipMode);
            var updated = new ModConfiguration(rules, limits, kings, next);
            validate(updated);
            return updated;
        }
        throw new IllegalArgumentException("Unknown settings category");
    }

    public static void validate(ModConfiguration config) {
        // Missing sections and fields are configuration errors, reported like any other invalid value.
        required(config, "config");
        required(config.rules, "rules");
        required(config.limits, "limits");
        required(config.kings, "kings");
        Rules rules = config.rules;
        Limits limits = config.limits;
        if (rules.recruitmentBread < 0 || rules.recruitmentBread > 512 || rules.dailyUpkeepBread < 0 || rules.dailyUpkeepBread > 512
                || rules.minimumBedLight < 0 || rules.minimumBedLight > 15) {
            throw new IllegalArgumentException("Invalid economy/housing rules");
        }
        if (limits.maxTotalVillagers < 1 || limits.maxTotalVillagers > 4096 || limits.maxVillagersPerKing < 1 || limits.maxVillagersPerKing > limits.maxTotalVillagers
                || limits.maxRequestsPerMinute < 1 || limits.maxRequestsPerMinute > 60 || limits.reviewIntervalDays < 1 || limits.reviewIntervalDays > 365
                || limits.maxBehaviorStepsPerTick < 1 || limits.maxBehaviorStepsPerTick > 128
                || (limits.reviewIntervalMinutes != null && (limits.reviewIntervalMinutes < 1 || limits.reviewIntervalMinutes > Limits.MAX_REVIEW_MINUTES))) {
            throw new IllegalArgumentException("Invalid simulation limits");
        }
        if (config.world.maxClaimRadius < 8 || config.world.maxClaimRadius > 256
                || config.world.communication == null || !Set.of("instant", "messenger").contains(config.world.communication)
                || !Set.of("allow", "invitation", "deny").contains(config.world.membershipMode)
                || config.world.protectedAreas == null || config.world.protectedAreas.size() > MAX_PROTECTED_AREAS)
            throw new IllegalArgumentException("Invalid world settings");
        for (var area : config.world.protectedAreas)
            if (area == null || area.dimension == null || area.radius < 0 || area.radius > MAX_PROTECTED_RADIUS)
                throw new IllegalArgumentException("Invalid protected area");
        if (config.kings.size() > 64) throw new IllegalArgumentException("Too many Kings");
        var ids = new java.util.HashSet<String>();
        for (King king : config.kings) {
            required(king, "king");
            if (king.id == null || !king.id.matches("[a-zA-Z0-9_-]{1,40}")
                    || !ids.add(king.id)) {
                throw new IllegalArgumentException("King IDs must be unique, 1–40 characters, using letters/numbers/_/-");
            }
            if (king.provider == null || !PROVIDERS.contains(king.provider)
                    || king.model == null || king.model.isBlank() || king.model.length() > 128
                    || king.startingVillagers < 1 || king.startingVillagers > limits.maxVillagersPerKing || king.startingBread < 0 || king.startingBread > 512
                    || king.deathPolicy == null || !Set.of("collapse", "succession").contains(king.deathPolicy)) {
                throw new IllegalArgumentException("Invalid King settings for " + king.id);
            }
            if (king.starterBeds < 0 || king.starterBeds > 16 || king.startingItems.size() > 32
                || king.startingItems.entrySet().stream().anyMatch(e -> e.getKey() == null || !e.getKey().matches("([a-z0-9_.-]+:)?[a-z0-9_./-]+")
                    || e.getValue() == null || e.getValue() < 1 || e.getValue() > 512))
                throw new IllegalArgumentException("Invalid starting supplies for " + king.id);
            ProviderBindings.requireEnvironmentVariableName(king.apiKeyEnvironmentVariable);
            if (king.provider.equals("cli")) ProviderBindings.requireCliCommand(king.cliCommand);
            if (!king.provider.equals("cli")) {
                if (king.endpoint == null || king.endpoint.isBlank() || king.endpoint.length() > 256)
                    throw new IllegalArgumentException("HTTP Kings require an endpoint");
                java.net.URI uri;
                try { uri = java.net.URI.create(king.endpoint); }
                catch (IllegalArgumentException malformed) { throw new IllegalArgumentException("Invalid endpoint URL for " + king.id); }
                if (uri.getScheme() == null || !Set.of("http", "https").contains(uri.getScheme()) || uri.getHost() == null
                    || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null)
                    throw new IllegalArgumentException("Use an HTTP(S) base URL without credentials or query");
            }
        }
    }

    private static void required(Object value, String name) {
        if (value == null) throw new IllegalArgumentException("Missing " + name);
    }
}
