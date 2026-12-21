package com.swishhyy.artificialsovereignty.world;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.llm.CorrectionPrompt;
import com.swishhyy.artificialsovereignty.llm.ProviderGateway;
import com.swishhyy.artificialsovereignty.llm.ProviderSettings;
import com.swishhyy.artificialsovereignty.llm.ProviderUsage;
import com.swishhyy.artificialsovereignty.llm.RetryPolicy;
import com.swishhyy.artificialsovereignty.memory.EventJournal;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.governance.Correspondence;
import com.swishhyy.artificialsovereignty.llm.KingPrompt;
import com.swishhyy.artificialsovereignty.llm.RequestBudget;
import com.swishhyy.artificialsovereignty.performance.AsyncStateWriter;
import com.swishhyy.artificialsovereignty.performance.PerformanceMonitor;
import com.swishhyy.artificialsovereignty.performance.PerformanceSettings;
import com.swishhyy.artificialsovereignty.military.FriendlyFire;
import com.swishhyy.artificialsovereignty.players.PlayerSettings;
import com.swishhyy.artificialsovereignty.performance.SimulationTier;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.ActionRegistry;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.housing.Housing;
import com.swishhyy.artificialsovereignty.world.housing.HousingSettings;
import com.swishhyy.artificialsovereignty.world.observation.ObservationContext;
import com.swishhyy.artificialsovereignty.world.observation.ObservationSections;
import com.swishhyy.artificialsovereignty.world.succession.Succession;
import com.swishhyy.artificialsovereignty.world.succession.SuccessionLine;
import com.swishhyy.artificialsovereignty.world.succession.SuccessionMode;
import com.swishhyy.artificialsovereignty.world.succession.SuccessionSettings;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import com.swishhyy.artificialsovereignty.network.AdminSnapshot;
import com.swishhyy.artificialsovereignty.network.AdminRequest;
import com.swishhyy.artificialsovereignty.world.admin.AdminPages;
import com.swishhyy.artificialsovereignty.world.admin.AdminQuery;
import com.swishhyy.artificialsovereignty.world.admin.AdminRequestLimiter;
import com.swishhyy.artificialsovereignty.world.chat.KingdomChat;
import com.swishhyy.artificialsovereignty.chat.MessageTone;
import com.swishhyy.artificialsovereignty.world.admin.AdminSnapshotBuilder;
import com.swishhyy.artificialsovereignty.world.admin.AdminWorld;
import net.minecraft.server.permissions.Permissions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import java.io.IOException;
import java.nio.file.Path;
import com.swishhyy.artificialsovereignty.governance.Visit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Server lifecycle and coordination for autonomous kingdoms. Uses physical vanilla villagers.
 * All world mutation is confined to server tick/event callbacks.
 * An LLM can propose declarative behaviors but never execute Java or commands.
 */
public final class SovereigntyGame {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    /** How often a King whose daily provider budget is spent re-checks it (one minute). */
    private static final long BUDGET_RECHECK_TICKS = 1200;
    /** Kingdoms, including interregnums, are processed once per this many ticks. */
    private static final int KINGDOM_PASS_TICKS = 20;
    private static SovereigntyGame active;
    private final Map<UUID, String> managed = new HashMap<>();

    /** A player's message to a King, from @king chat or /msg: commands first, then a request to the King. */
    private void messageKing(ServerPlayer player, String kingId, String text) {
        if (interactions.handleChat(player, kingId, text)) return;
        if (playerPolicies.handlePlayerPolicy(player, kingId, text)) return;
        if (!interactions.mayAskKing(player, kingId, text)) return;
        request(player.level().getServer(), kingId, "Player " + player.getName().getString() + " says: " + text, player);
    }

    /** The id of the enabled, standing King called {@code word} (config id or personal name, any case), or null. */
    private String kingIdNamed(String word) {
        for (var settings : config.kings()) {
            KingdomState state = kingdoms.get(settings.id());
            if (!settings.enabled() || state == null || state.collapsed) continue;
            if (settings.id().equalsIgnoreCase(word)) return settings.id();
            if (state.kingUuid != null && com.swishhyy.artificialsovereignty.world.identity.KingNames.of(state).equalsIgnoreCase(word)) return settings.id();
        }
        return null;
    }

    /**
     * Handles "/msg King text" from a player when no online player has that name. Returns true when the command
     * went to a King, so vanilla's "no player was found" never shows.
     */
    public static boolean whisperToKing(net.minecraft.commands.CommandSourceStack source, String command) {
        SovereigntyGame game = active;
        if (game == null || game.stateFile == null || !(source.getEntity() instanceof ServerPlayer player)) return false;
        var whisper = com.swishhyy.artificialsovereignty.world.players.KingWhisper.parse(command);
        if (whisper == null || source.getServer().getPlayerList().getPlayerByName(whisper.target()) != null) return false;
        String kingId = game.kingIdNamed(whisper.target());
        if (kingId == null) return false;
        String kingName = com.swishhyy.artificialsovereignty.world.identity.KingNames.of(game.kingdoms.get(kingId));
        player.sendSystemMessage(Component.translatable("commands.message.display.outgoing", "King " + kingName, whisper.text())
            .withStyle(net.minecraft.ChatFormatting.GRAY, net.minecraft.ChatFormatting.ITALIC));
        game.messageKing(player, kingId, whisper.text());
        return true;
    }

    public static boolean isControlled(Citizen villager) {
        if (active == null || active.stateFile == null) return false;
        String id = active.managed.get(villager.getUUID());
        if (id == null) return false;
        KingdomState state = active.kingdoms.get(id);
        return state != null && !state.collapsed && active.enabledKings.contains(id);
    }

    /** Another enabled, standing kingdom by ID for logistics and trade primitives; null if absent, disabled or collapsed. */
    public static KingdomState standingKingdom(String id) {
        if (active == null || id == null) return null;
        KingdomState state = active.kingdoms.get(id);
        return state == null || state.collapsed || !active.enabledKings.contains(id) ? null : state;
    }

    /** That kingdom's King entity if it is loaded; never evidence of death when null. */
    public static Citizen loadedKing(MinecraftServer server, String id) {
        KingdomState state = standingKingdom(id);
        return state == null ? null : active.kingEntity(server, state);
    }

    /** Journal and memory entry for a kingdom, for primitives whose context has no event sink. */
    public static void logEvent(MinecraftServer server, String id, String category, String summary) {
        if (active != null) active.appendEvent(server, id, category, summary);
    }

    /** King ID of the standing kingdom this villager serves (citizen or King), or null; for what an observer recognises on sight. */
    public static String kingdomOf(Citizen villager) {
        if (active == null) return null;
        String id = active.managed.get(villager.getUUID());
        KingdomState state = id == null ? null : active.kingdoms.get(id);
        return state == null || state.collapsed ? null : id;
    }

    /** King ID whose established claim contains the position, for observations made by an entity standing there. */
    public static String claimOwnerAt(ServerLevel level, BlockPos position) {
        if (active == null) return null;
        for (var entry : active.kingdoms.entrySet())
            if (!entry.getValue().collapsed && active.inClaim(entry.getValue(), level, position)) return entry.getKey();
        return null;
    }

    /** Whether the position lies in an administrator-protected area. */
    public static boolean protectedAt(ServerLevel level, BlockPos position) {
        if (active == null) return false;
        for (var area : active.config.world().protectedAreas())
            if (area.dimension().equals(dimension(level)) && Government.contains(area.x(), area.z(), position.getX(), position.getZ(), area.radius())) return true;
        return false;
    }

    /** Narrow game access for war and succession code that runs outside this class; null when no game is installed. */
    public static com.swishhyy.artificialsovereignty.world.succession.Realm realm() {
        return active == null || active.stateFile == null ? null : active.realm;
    }

    private final com.swishhyy.artificialsovereignty.world.succession.Realm realm = new com.swishhyy.artificialsovereignty.world.succession.Realm() {
        @Override public ModConfiguration config() { return config; }
        @Override public Map<String, KingdomState> kingdoms() { return SovereigntyGame.this.kingdoms(); }
        @Override public String kingdomOf(String uuid) {
            try {
                return managed.get(UUID.fromString(uuid));
            } catch (IllegalArgumentException malformed) {
                return null;
            }
        }
        @Override public Citizen loaded(MinecraftServer server, String uuid) { return villagerEntity(server, uuid); }
        @Override public boolean editRefused(ServerLevel level, BlockPos pos) { return !config.world().allowWorldEdits() || isProtected(level, pos); }
        @Override public boolean isProtected(ServerLevel level, BlockPos pos) {
            for (var area : config.world().protectedAreas())
                if (area.dimension().equals(dimension(level)) && Government.contains(area.x(), area.z(), pos.getX(), pos.getZ(), area.radius())) return true;
            return false;
        }
        @Override public SuccessionSettings succession() { return successionSettings; }
        @Override public void enable(String kingId) throws IOException { updateConfiguration(config.editKing(kingId, "enabled", "true")); }
        @Override public void seat(String kingId, KingdomState state) {
            kingdoms.put(kingId, state);
            indexEntities();
            save();
        }
        @Override public void reindex() { indexEntities(); }
        @Override public void event(MinecraftServer server, String kingId, String category, String summary) { appendEvent(server, kingId, category, summary); }
        @Override public void save() { SovereigntyGame.this.save(); }
        @Override public void setModel(String kingId, String model) throws IOException { updateConfiguration(config.editKing(kingId, "model", model)); }
    };

    private void indexEntities() {
        managed.clear();
        for (var entry : kingdoms.entrySet()) {
            // Malformed King UUIDs were reported by the roster check; they can never resolve to an entity.
            if (com.swishhyy.artificialsovereignty.world.integrity.RosterValidator.wellFormed(entry.getValue().kingUuid))
                managed.put(UUID.fromString(entry.getValue().kingUuid), entry.getKey());
            for (var citizen : entry.getValue().workers) managed.put(UUID.fromString(citizen.uuid), entry.getKey());
        }
    }


    private final PlayerPolicies playerPolicies = new PlayerPolicies(this);
    private final DecisionExecutor decisions = new DecisionExecutor(this);
    private final Path configDirectory;
    private ModConfiguration config;
    private java.util.Set<String> enabledKings = java.util.Set.of();
    private final Map<String, ScheduledWorker> workerScratch = new LinkedHashMap<>();
    private SuccessionSettings successionSettings;
    private Map<String, KingdomState> kingdoms = new HashMap<>();
    private Path stateFile;
    private long lastSavedTick;
    private boolean upkeepChanged;
    private long session;
    /** Changes only when the request budget is reset (a world start), so every slot is released exactly once. */
    private long budgetEpoch;
    private final RequestBudget budget = new RequestBudget();
    private final ProviderGateway providers;
    private final Map<String, Visit> visits = new HashMap<>();
    /** Items of managed villagers removed without dying, dropped at the start of the next tick. */
    private final java.util.ArrayDeque<CitizenRemains> pendingRemains = new java.util.ArrayDeque<>();
    private record SpawnSite(ServerLevel level, int x, int z) {}
    private final java.util.ArrayDeque<SpawnSite> generatedSites = new java.util.ArrayDeque<>();
    private final com.swishhyy.artificialsovereignty.world.settlement.KingFounding founding =
        new com.swishhyy.artificialsovereignty.world.settlement.KingFounding(foundingHost());
    private record ScheduledWorker(ModConfiguration.King settings, KingdomState state, CitizenState worker) {}
    private final PerformanceMonitor performance;
    private final Housing housing;
    private final com.swishhyy.artificialsovereignty.world.governance.CivicAuthority civic;
    private final com.swishhyy.artificialsovereignty.world.identity.AppearanceSync appearance =
        new com.swishhyy.artificialsovereignty.world.identity.AppearanceSync(() -> kingdoms, this::villagerEntity);
    private final AdminRequestLimiter adminRequests = new AdminRequestLimiter();
    final com.swishhyy.artificialsovereignty.world.players.PlayerInteractions interactions =
        new com.swishhyy.artificialsovereignty.world.players.PlayerInteractions(kingdomHost());
    /** Last dimension each managed entity was found in; only a search hint, never evidence of death. */
    private final Map<UUID, ResourceKey<Level>> entityLevels = new HashMap<>();
    private final AsyncStateWriter stateWriter = new AsyncStateWriter(
        (path, text) -> WorldStateStore.write(path, text, System.currentTimeMillis()),
        failure -> ArtificialSovereignty.LOGGER.error("Failed saving civilization state", failure));
    private final com.swishhyy.artificialsovereignty.memory.JournalWriter journals = new com.swishhyy.artificialsovereignty.memory.JournalWriter(
        failure -> ArtificialSovereignty.LOGGER.warn("Cannot write King journal", failure));
    private final com.swishhyy.artificialsovereignty.world.integrity.IntegrityStatus integrity =
        new com.swishhyy.artificialsovereignty.world.integrity.IntegrityStatus();
    /** Periodic saves re-serialize only changed kingdoms; every fifth periodic save and every explicit save is full. */
    private final com.swishhyy.artificialsovereignty.performance.DirtyKingdoms dirty = new com.swishhyy.artificialsovereignty.performance.DirtyKingdoms(5);

    private SovereigntyGame(Path configDirectory, ModConfiguration config, PerformanceSettings performanceSettings) {
        this.configDirectory = configDirectory;
        this.config = config;
        refreshEnabledKings();
        this.performance = new PerformanceMonitor(performanceSettings);
        this.successionSettings = SuccessionSettings.load(configDirectory);
        com.swishhyy.artificialsovereignty.military.WarfareSettings.activate(com.swishhyy.artificialsovereignty.military.WarfareSettings.load(configDirectory));
        this.housing = new Housing(HousingSettings.load(configDirectory));
        this.civic = new com.swishhyy.artificialsovereignty.world.governance.CivicAuthority(new CivicBridge(this),
            com.swishhyy.artificialsovereignty.governance.GovernanceSettings.load(configDirectory));
        com.swishhyy.artificialsovereignty.world.dimensions.DimensionSettings.activate(
            com.swishhyy.artificialsovereignty.world.dimensions.DimensionSettings.load(configDirectory));
        this.providers = ProviderGateway.create(ProviderSettings.load(configDirectory));
        PlayerSettings.activate(PlayerSettings.load(configDirectory));
        com.swishhyy.artificialsovereignty.economy.EconomySettings.activate(com.swishhyy.artificialsovereignty.economy.EconomySettings.load(configDirectory));
        com.swishhyy.artificialsovereignty.farming.FarmingSettings.activate(com.swishhyy.artificialsovereignty.farming.FarmingSettings.load(configDirectory));
        com.swishhyy.artificialsovereignty.construction.ConstructionSettings.activate(
            com.swishhyy.artificialsovereignty.construction.ConstructionSettings.load(configDirectory));
        com.swishhyy.artificialsovereignty.world.navigation.NavigationSettings.activate(
            com.swishhyy.artificialsovereignty.world.navigation.NavigationSettings.load(configDirectory));
        com.swishhyy.artificialsovereignty.world.settlement.SettlementSettings.activate(
            com.swishhyy.artificialsovereignty.world.settlement.SettlementSettings.load(configDirectory));
        com.swishhyy.artificialsovereignty.world.settlement.GoalSettings.activate(com.swishhyy.artificialsovereignty.world.settlement.GoalSettings.load(configDirectory));
        com.swishhyy.artificialsovereignty.memory.MemorySettings.activate(com.swishhyy.artificialsovereignty.memory.MemorySettings.load(configDirectory));
        activateDiscord();
        com.swishhyy.artificialsovereignty.world.loading.LoadingSettings.activate(com.swishhyy.artificialsovereignty.world.loading.LoadingSettings.load(configDirectory));
        com.swishhyy.artificialsovereignty.governance.RetaliationSettings.activate(com.swishhyy.artificialsovereignty.governance.RetaliationSettings.load(configDirectory));
        com.swishhyy.artificialsovereignty.library.StarterLibrary.install(configDirectory);
        com.swishhyy.artificialsovereignty.world.survival.SurvivalSettings.activate(
            com.swishhyy.artificialsovereignty.world.survival.SurvivalSettings.load(configDirectory));
        ConfigurationLayers.activateExtras(ConfigurationLayers.loadExtras(configDirectory, successionSettings, PlayerSettings.active()));
    }

    public static void install(Path directory, ModConfiguration config) {
        var game = new SovereigntyGame(directory, config, PerformanceSettings.load(directory));
        active = game;
        PayloadTypeRegistry.clientboundPlay().register(AdminSnapshot.TYPE, AdminSnapshot.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(com.swishhyy.artificialsovereignty.network.AppearancePayload.TYPE,
            com.swishhyy.artificialsovereignty.network.AppearancePayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(com.swishhyy.artificialsovereignty.network.AppearanceDetailPayload.TYPE,
            com.swishhyy.artificialsovereignty.network.AppearanceDetailPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(com.swishhyy.artificialsovereignty.network.ClaimMapPayload.TYPE,
            com.swishhyy.artificialsovereignty.network.ClaimMapPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(com.swishhyy.artificialsovereignty.network.KingMapPayload.TYPE,
            com.swishhyy.artificialsovereignty.network.KingMapPayload.CODEC);
        net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents.START_TRACKING.register(game.appearance::startTracking);
        PayloadTypeRegistry.serverboundPlay().register(AdminRequest.TYPE, AdminRequest.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(AdminRequest.TYPE,
            (payload, context) -> game.onAdminRequest(context.server(), context.player(), payload));
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> {
            if (generated && game.config.world().automaticSpawn() && game.generatedSites.size() < 64) {
                var center = chunk.getPos().getWorldPosition().offset(8, 0, 8);
                game.generatedSites.addLast(new SpawnSite(level, center.getX(), center.getZ()));
            }
        });
        ServerLifecycleEvents.SERVER_STARTED.register(game::onStarted);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            if (game.stateFile != null) game.writeMemorySnapshots(); // queued before the flush, so the files match the final save
            game.journals.flush();
            if (game.stateFile != null) {
                game.dirty.markAll();
                game.stateWriter.flush(game.stateFile, game.snapshot());
            }
            game.dirty.clear();
            game.session++;
            game.kingdoms.clear();
            game.managed.clear();
            game.entityLevels.clear();
            game.performance.reset();
            game.generatedSites.clear();
            game.pendingRemains.clear();
            game.founding.clear();
            com.swishhyy.artificialsovereignty.world.survival.HurtMemory.clear();
            com.swishhyy.artificialsovereignty.world.survival.SurvivalReflex.clear();
            com.swishhyy.artificialsovereignty.world.military.SelfDefense.clear();
            com.swishhyy.artificialsovereignty.world.navigation.CitizenMotion.clear();
            game.workerScratch.clear();
            game.appearance.clear();
            game.adminRequests.clear();
            game.stateFile = null;
            ConfigurationLayers.leaveWorld();
        });
        ServerPlayConnectionEvents.JOIN.register((listener, sender, server) ->
            server.execute(() -> {
                if (game.config.world().automaticSpawn()) game.ensureKingsNearPlayer(listener.player);
                game.sendClaimMap(listener.player);
            }));
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> {
            String suffix = ":" + listener.player.getUUID();
            game.visits.keySet().removeIf(key -> key.endsWith(suffix));
            game.adminRequests.forget(listener.player.getUUID());
        });
        ServerTickEvents.END_SERVER_TICK.register(game::onTick);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.register((entity, level) ->
            game.retireOrphanKing(level.getServer(), entity));
        com.swishhyy.artificialsovereignty.world.military.FriendlyFireGuard.register();
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            if (entity instanceof Citizen villager && villager.level() instanceof ServerLevel level && taken > 0)
                game.onDamage(level.getServer(), villager, source);
        });
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, block, blockEntity) -> {
            if (level instanceof ServerLevel serverLevel) game.onLocalBreak(serverLevel, player.getName().getString(), pos);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof Citizen villager && villager.level() instanceof ServerLevel level)
                game.onDeath(level.getServer(), villager, source);
        });
        // Removal without death (lightning turning a villager into a witch, discard). Unloading never counts.
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            var reason = entity.getRemovalReason();
            if (entity instanceof Citizen villager && reason != null && reason.shouldDestroy())
                game.onRemoved(level.getServer(), level, villager, reason);
        });
        ServerMessageEvents.CHAT_MESSAGE.register((message, player, boundType) -> {
            String content = message.signedContent().trim();
            int separator = content.indexOf(' ');
            if (!content.startsWith("@") || separator <= 1) return;
            String target = content.substring(1, separator);
            String kingId = game.kingIdNamed(target);
            String text = content.substring(separator + 1).trim();
            if (text.length() > 0 && text.length() <= 300) game.messageKing(player, kingId == null ? target : kingId, text);
        });
        SovereigntyCommands.register(game);
        game.civic.register();
        game.interactions.install();
    }

    /** What King spawning and claim founding may see and do in this game. */
    private com.swishhyy.artificialsovereignty.world.settlement.KingFounding.Host foundingHost() {
        return new com.swishhyy.artificialsovereignty.world.settlement.KingFounding.Host() {
            @Override public ModConfiguration config() { return config; }
            @Override public Map<String, KingdomState> kingdoms() { return SovereigntyGame.this.kingdoms(); }
            @Override public boolean mayEdit(KingdomState state, ServerLevel level, BlockPos pos) { return SovereigntyGame.this.mayEdit(state, level, pos); }
            @Override public void registerKing(UUID uuid, String kingId) { managed.put(uuid, kingId); }
            @Override public void event(MinecraftServer server, String kingId, String category, String summary) { appendEvent(server, kingId, category, summary); }
            @Override public void save() { SovereigntyGame.this.save(); }
        };
    }

    /** What player-interaction and diplomacy features may see and do in this game. */
    private com.swishhyy.artificialsovereignty.world.players.KingdomHost kingdomHost() {
        return new com.swishhyy.artificialsovereignty.world.players.KingdomHost() {
            @Override public ModConfiguration configuration() { return config; }
            @Override public boolean active() { return stateFile != null; }
            @Override public boolean inClaim(KingdomState state, ServerLevel level, BlockPos position) { return SovereigntyGame.this.inClaim(state, level, position); }
            @Override public Map<String, KingdomState> kingdoms() { return SovereigntyGame.this.kingdoms(); }
            @Override public Citizen villager(MinecraftServer server, String uuid) { return villagerEntity(server, uuid); }
            @Override public void event(MinecraftServer server, String kingId, String category, String summary) { appendEvent(server, kingId, category, summary); }
            @Override public void save() { SovereigntyGame.this.save(); }
        };
    }

    ModConfiguration configuration() { return config; }
    Path configDirectory() { return configDirectory; }
    KingdomState kingdom(String id) { return kingdoms.get(id); }
    Map<String, KingdomState> kingdoms() { return java.util.Collections.unmodifiableMap(kingdoms); }
    com.swishhyy.artificialsovereignty.world.integrity.IntegrityStatus integrity() { return integrity; }
    String integritySummary() { return integrity.summary(journals.dropped()); }

    ProviderGateway providers() { return providers; }
    SuccessionSettings successionSettings() { return successionSettings; }

    com.swishhyy.artificialsovereignty.world.governance.CivicAuthority civic() { return civic; }

    void reloadConfiguration() {
        // Load every file before applying any, so one invalid file leaves all settings unchanged.
        var performanceSettings = PerformanceSettings.load(configDirectory);
        var providerSettings = ProviderSettings.load(configDirectory);
        var succession = SuccessionSettings.load(configDirectory);
        var warfare = com.swishhyy.artificialsovereignty.military.WarfareSettings.load(configDirectory);
        var housingSettings = HousingSettings.load(configDirectory);
        var playerSettings = PlayerSettings.load(configDirectory);
        var economySettings = com.swishhyy.artificialsovereignty.economy.EconomySettings.load(configDirectory);
        var farmingSettings = com.swishhyy.artificialsovereignty.farming.FarmingSettings.load(configDirectory);
        var constructionSettings = com.swishhyy.artificialsovereignty.construction.ConstructionSettings.load(configDirectory);
        var navigationSettings = com.swishhyy.artificialsovereignty.world.navigation.NavigationSettings.load(configDirectory);
        var governanceSettings = com.swishhyy.artificialsovereignty.governance.GovernanceSettings.load(configDirectory);
        var dimensionSettings = com.swishhyy.artificialsovereignty.world.dimensions.DimensionSettings.load(configDirectory);
        var settlementSettings = com.swishhyy.artificialsovereignty.world.settlement.SettlementSettings.load(configDirectory);
        var goalSettings = com.swishhyy.artificialsovereignty.world.settlement.GoalSettings.load(configDirectory);
        var memorySettings = com.swishhyy.artificialsovereignty.memory.MemorySettings.load(configDirectory);
        var loadingSettings = com.swishhyy.artificialsovereignty.world.loading.LoadingSettings.load(configDirectory);
        var retaliationSettings = com.swishhyy.artificialsovereignty.governance.RetaliationSettings.load(configDirectory);
        var survivalSettings = com.swishhyy.artificialsovereignty.world.survival.SurvivalSettings.load(configDirectory);
        var extras = ConfigurationLayers.loadExtras(configDirectory, succession, playerSettings);
        config = ModConfiguration.load(configDirectory);
        refreshEnabledKings();
        successionSettings = succession;
        com.swishhyy.artificialsovereignty.military.WarfareSettings.activate(warfare);
        performance.apply(performanceSettings);
        housing.apply(housingSettings);
        providers.configure(providerSettings);
        PlayerSettings.activate(playerSettings);
        com.swishhyy.artificialsovereignty.economy.EconomySettings.activate(economySettings);
        com.swishhyy.artificialsovereignty.farming.FarmingSettings.activate(farmingSettings);
        com.swishhyy.artificialsovereignty.construction.ConstructionSettings.activate(constructionSettings);
        com.swishhyy.artificialsovereignty.world.navigation.NavigationSettings.activate(navigationSettings);
        civic.apply(governanceSettings);
        com.swishhyy.artificialsovereignty.world.dimensions.DimensionSettings.activate(dimensionSettings);
        com.swishhyy.artificialsovereignty.world.settlement.SettlementSettings.activate(settlementSettings);
        com.swishhyy.artificialsovereignty.world.settlement.GoalSettings.activate(goalSettings);
        com.swishhyy.artificialsovereignty.memory.MemorySettings.activate(memorySettings);
        activateDiscord();
        com.swishhyy.artificialsovereignty.world.loading.LoadingSettings.activate(loadingSettings);
        com.swishhyy.artificialsovereignty.governance.RetaliationSettings.activate(retaliationSettings);
        com.swishhyy.artificialsovereignty.library.StarterLibrary.install(configDirectory);
        com.swishhyy.artificialsovereignty.world.survival.SurvivalSettings.activate(survivalSettings);
        ConfigurationLayers.activateExtras(extras);
        invalidatePendingDecisions();
    }

    void updateConfiguration(ModConfiguration updated) throws IOException {
        updated.save(configDirectory);
        config = updated;
        refreshEnabledKings();
        invalidatePendingDecisions();
    }

    private void refreshEnabledKings() {
        var ids = new java.util.HashSet<String>();
        for (var king : config.kings()) if (king.enabled()) ids.add(king.id());
        enabledKings = java.util.Set.copyOf(ids);
    }

    /**
     * Drops in-flight replies after a configuration change. Their request slots stay counted until they
     * finish, and a King whose reply is dropped reviews again at the next pass instead of a whole interval later.
     */
    private void invalidatePendingDecisions() {
        session++;
        for (KingdomState state : kingdoms.values()) {
            if (state.requestPending) state.nextReviewTick = 0;
            state.requestPending = false;
        }
    }


    private void onStarted(MinecraftServer server) {
        com.swishhyy.artificialsovereignty.world.chat.KingdomChat.names(id -> {
            KingdomState state = kingdoms.get(id);
            if (state == null) return new com.swishhyy.artificialsovereignty.world.chat.KingdomChat.Names(id, id);
            String king = state.kingUuid == null ? id : com.swishhyy.artificialsovereignty.world.identity.KingNames.of(state);
            return new com.swishhyy.artificialsovereignty.world.chat.KingdomChat.Names(king,
                com.swishhyy.artificialsovereignty.players.CitizenSpeech.kingdomName(id, state));
        });
        session++;
        budgetEpoch++;
        budget.reset();
        visits.clear();
        lastSavedTick = 0;
        integrity.reset();
        kingdoms = new HashMap<>();
        writtenSnapshots.clear();
        dirty.clear();
        stateFile = server.getWorldPath(LevelResource.ROOT).resolve("data/artificial-sovereignty.json");
        ConfigurationLayers.enterWorld(this, server.getWorldPath(LevelResource.ROOT));
        String recovery;
        try {
            var loaded = WorldStateStore.load(stateFile, System.currentTimeMillis());
            kingdoms = loaded.kingdoms();
            recovery = loaded.recovery();
        } catch (IOException | RuntimeException exception) {
            ArtificialSovereignty.LOGGER.error("Could not load world King state; the mod is inactive for this world and will not overwrite it.", exception);
            integrity.inactive(exception.getMessage());
            stateFile = null;
            return;
        }
        if (recovery != null) {
            ArtificialSovereignty.LOGGER.error("Artificial Sovereignty recovered world state: {}", recovery);
            integrity.recovered(recovery);
        }
        try {
            // Once per world: journals from older versions become the Markdown memory folders; the old folder is kept.
            String converted = com.swishhyy.artificialsovereignty.memory.MemoryMigration.convert(stateFile.getParent());
            if (converted != null) ArtificialSovereignty.LOGGER.info("Artificial Sovereignty: {}", converted);
        } catch (IOException conversion) {
            ArtificialSovereignty.LOGGER.error("Could not convert the old event journals; they are untouched in data/as-events.", conversion);
        }
        for (var king : config.kings()) kingdoms.computeIfAbsent(king.id(), unused -> new KingdomState());
        for (var state : kingdoms.values()) {
            state.nextReviewTick = 100;
            if (state.government == null) state.government = new Government();
            if (state.kingBehavior == null) state.kingBehavior = new CitizenState();
            if (state.generation < 1) state.generation = 1;
        }
        repairRoster(server);
        indexEntities();
        for (var entry : kingdoms.entrySet()) quarantineInvalidTemplates(server, entry.getKey(), entry.getValue());
        if (recovery != null) for (String id : kingdoms.keySet()) appendEvent(server, id, "state_recovered", recovery);
        // Entities in chunks loaded before the state was read get no load event of their own.
        for (ServerLevel level : server.getAllLevels())
            for (Entity entity : level.getAllEntities()) retireOrphanKing(server, entity);
    }

    /** Load-time roster validation and reservation reconciliation, each finding in the kingdom's journal. */
    private void repairRoster(MinecraftServer server) {
        var findings = com.swishhyy.artificialsovereignty.world.integrity.RosterValidator.validate(kingdoms);
        integrity.roster(findings);
        for (var finding : findings) {
            ArtificialSovereignty.LOGGER.warn("Kingdom {} roster: {}", finding.kingdomId(), finding.summary());
            appendEvent(server, finding.kingdomId(), finding.category(), finding.summary());
        }
        for (var entry : kingdoms.entrySet()) {
            int dropped = com.swishhyy.artificialsovereignty.world.integrity.ReservationReconciler.reconcile(entry.getValue());
            if (dropped > 0) appendEvent(server, entry.getKey(), "reservations_reconciled",
                "Released " + dropped + " saved storage or build claims held by workers no longer on the roster.");
        }
    }

    /** A villager tagged as a King that no loaded kingdom names as its King is retired to an ordinary villager. */
    private void retireOrphanKing(MinecraftServer server, Entity entity) {
        if (stateFile == null || !(entity instanceof Citizen)) return;
        var retired = com.swishhyy.artificialsovereignty.world.integrity.OrphanKingRetirement.retireIfOrphan(entity, kingdoms);
        if (retired == null) return;
        integrity.orphanKingRetired();
        ArtificialSovereignty.LOGGER.warn(retired.summary());
        if (retired.kingdom() != null && kingdoms.containsKey(retired.kingdom()))
            appendEvent(server, retired.kingdom(), "orphan_king_retired", retired.summary());
    }

    /**
     * Templates saved by an older version may break rules added since. Remove them and idle their
     * actors at load, with an event the King will see, rather than failing every tick.
     */
    private void quarantineInvalidTemplates(MinecraftServer server, String id, KingdomState state) {
        for (var template : List.copyOf(state.templates.values())) {
            try {
                BehaviorMachine.validate(template);
            } catch (RuntimeException invalid) {
                state.templates.remove(template.id());
                for (CitizenState worker : state.workers) if (template.id().equals(worker.template)) worker.assign(null);
                if (template.id().equals(state.kingBehavior.template)) state.kingBehavior.assign(null);
                appendEvent(server, id, "template_quarantined", "Template " + template.id()
                    + " no longer validates and was removed; its actors are idle: " + safe(invalid.getMessage(), 300));
            }
        }
    }

    int panel(MinecraftServer server, ServerPlayer player) {
        return panel(server, player, AdminQuery.OPENING);
    }

    private int panel(MinecraftServer server, ServerPlayer player, AdminQuery query) {
        if (!ServerPlayNetworking.canSend(player, AdminSnapshot.TYPE)) {
            player.sendSystemMessage(Component.literal(status()));
            return 1;
        }
        ServerPlayNetworking.send(player, new AdminSnapshot(AdminPages.toJson(AdminSnapshotBuilder.build(query, adminWorld(server)))));
        return 1;
    }

    /** A page request from an open panel; permission is re-checked on every request. */
    private void onAdminRequest(MinecraftServer server, ServerPlayer player, AdminRequest request) {
        if (!player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)
            || !adminRequests.allow(player.getUUID())) return;
        AdminQuery query;
        try {
            query = AdminQuery.of(request.page(), request.king(), request.offset(), request.text(), request.category(),
                request.subject(), request.importance(), request.fromDay(), request.toDay());
        } catch (IllegalArgumentException invalid) {
            player.sendSystemMessage(Component.literal("Panel request rejected: " + invalid.getMessage()));
            return;
        }
        panel(server, player, query);
    }

    private AdminWorld adminWorld(MinecraftServer server) {
        return new GameAdminWorld(this, server);
    }

    String status() {
        StringBuilder status = new StringBuilder("Artificial Sovereignty:");
        for (String line : integrity.lines(journals.dropped())) status.append("\n").append(line);
        for (var settings : config.kings()) {
            KingdomState state = kingdoms.get(settings.id());
            status.append("\n").append(settings.id())
                .append(" [").append(settings.enabled() ? settings.provider() : "disabled").append("]")
                .append(" king=").append(state == null ? "not started" :
                    state.collapsed ? "collapsed" : state.kingUuid == null ? "not spawned" : "spawned")
                .append(state == null || !state.claimEstablished ? "" : " at " + state.centerX + "," + state.centerZ + " " + state.kingDimension)
                .append(state == null ? "" : founding.status(settings.id(), state))
                .append(" workers=").append(state == null ? 0 : state.workers.size())
                .append(" objective=").append(state == null ? "" : safe(state.objective, 80));
        }
        int processors = Runtime.getRuntime().availableProcessors();
        long heapGb = Runtime.getRuntime().maxMemory() / (1024L * 1024L * 1024L);
        long recommendation = Math.max(8, Math.min(128, Math.min(processors * 8L, heapGb * 16)));
        return status.append("\nEstimated starting population cap: ").append(recommendation)
            .append(" (").append(processors).append(" CPUs, ").append(heapGb).append(" GiB Java heap; tune using TPS)").toString();
    }

    static String safe(String value, int max) {
        if (value == null) return "";
        return value.length() > max ? value.substring(0, max) : value;
    }

    void ensureKingsNearPlayer(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        if (server == null || stateFile == null) return;
        int index = 0;
        for (var settings : config.kings()) {
            int offset = 10 + index++ * 80;
            if (!settings.enabled()) continue;
            KingdomState state = kingdoms.computeIfAbsent(settings.id(), unused -> new KingdomState());
            if (state.kingUuid != null || state.collapsed || state.successionPending || population() >= config.limits().maxTotalVillagers()) continue;
            ServerLevel level = player.level();
            int x = player.blockPosition().getX() + offset;
            int z = player.blockPosition().getZ() + 4;
            if (!level.hasChunkAt(new BlockPos(x, player.blockPosition().getY(), z))) continue;
            founding.spawn(server, settings, state, level, x, z);

        }
    }

    private void spawnFromGeneration(MinecraftServer server) {
        for (int attempt = 0; attempt < 4 && !generatedSites.isEmpty(); attempt++) {
            SpawnSite site = generatedSites.removeFirst();
            if (site.level.getServer() != server || !site.level.hasChunkAt(new BlockPos(site.x, 0, site.z))) continue;
            for (var settings : config.kings()) {
                var state = kingdoms.computeIfAbsent(settings.id(), unused -> new KingdomState());
                if (!settings.enabled() || state.kingUuid != null || state.collapsed || state.successionPending
                    || population() >= config.limits().maxTotalVillagers()) continue;
                if (founding.spawn(server, settings, state, site.level, site.x, site.z)) break;
            }
        }
    }

    private void onTick(MinecraftServer server) {
        while (!pendingRemains.isEmpty()) pendingRemains.removeFirst().drop();
        if (stateFile == null) return;
        long started = System.nanoTime();
        if (server.getTickCount() % KINGDOM_PASS_TICKS == 0) {
            performance.updateThrottle(server.getTickTimesNanos());
            tickKingdoms(server);
        }
        if (server.getTickCount() % com.swishhyy.artificialsovereignty.world.loading.KingdomChunks.REFRESH_TICKS == 0) {
            keepKingdomsLoaded(server);
            refreshClaimMap(server);
        }
        int updates = tickWorkers(server);
        if (server.getTickCount() % com.swishhyy.artificialsovereignty.world.military.SelfDefense.COMBAT_TICK_INTERVAL == 0)
            tickSelfDefense(server);
        appearance.tick(server);
        performance.recordModTick(System.nanoTime() - started, updates);
    }

    /** Steps active self-defense fights faster than normal job intervals so hits and swings stay responsive. */
    private void tickSelfDefense(MinecraftServer server) {
        var fighters = com.swishhyy.artificialsovereignty.world.military.SelfDefense.activeFighters();
        if (fighters.isEmpty()) return;
        for (UUID uuid : fighters) {
            String id = managed.get(uuid);
            KingdomState state = id == null ? null : kingdoms.get(id);
            if (state == null || state.collapsed || state.successionPending || !enabledKings.contains(id)) {
                com.swishhyy.artificialsovereignty.world.military.SelfDefense.forget(uuid);
                continue;
            }
            String rawUuid = uuid.toString();
            Citizen villager = villagerEntity(server, rawUuid);
            if (villager == null || !villager.isAlive()) {
                com.swishhyy.artificialsovereignty.world.military.SelfDefense.forget(uuid);
                continue;
            }
            CitizenState citizen = rawUuid.equals(state.kingUuid) ? state.kingBehavior
                : state.workers.stream().filter(worker -> rawUuid.equals(worker.uuid)).findFirst().orElse(null);
            if (citizen == null || com.swishhyy.artificialsovereignty.world.military.Captivity.held(server, citizen, villager)
                    || (citizen != state.kingBehavior && civic.holdsCitizen(server, state, citizen, villager))) continue;
            ModConfiguration.King settings = config.kings().stream().filter(k -> k.enabled() && k.id().equals(id)).findFirst().orElse(null);
            if (settings == null) continue;
            LivingEntity threat = com.swishhyy.artificialsovereignty.world.military.SelfDefense.target(state, villager);
            if (threat != null)
                com.swishhyy.artificialsovereignty.world.military.SelfDefense.fight(
                    actionContext(server, settings, state, citizen, villager), threat);
        }
    }

    /**
     * Refreshes the chunk tickets that keep kingdoms simulated with no player nearby: each claim, each King (at his
     * last seen spot when he is not loaded, so he wakes after a restart) and up to strayLoaders citizens that are out
     * of range of both. Citizens in range ride on those tickets.
     */
    private void keepKingdomsLoaded(MinecraftServer server) {
        var loading = com.swishhyy.artificialsovereignty.world.loading.LoadingSettings.active();
        for (var settings : config.kings()) {
            KingdomState state = kingdoms.get(settings.id());
            if (!settings.enabled() || state == null || state.collapsed) continue;
            if (state.claimEstablished)
                com.swishhyy.artificialsovereignty.world.loading.KingdomChunks.keep(com.swishhyy.artificialsovereignty.world.construction.Sites.level(server, state.kingDimension),
                    state.centerX, state.centerZ, loading.claimChunks());
            if (loading.bodyChunks() == 0) continue;
            Citizen king = kingEntity(server, state);
            if (king != null) state.kingSeen = seen(king);
            // Saves from 0.1.0.6 and earlier could lose an unloaded King's spot; where he spawned or his claim brings him back.
            if (state.kingSeen == null && state.kingUuid != null) state.kingSeen = state.claimEstablished
                ? new com.swishhyy.artificialsovereignty.world.loading.LastSeen(state.kingDimension, state.centerX, state.centerZ)
                : state.scouting() ? new com.swishhyy.artificialsovereignty.world.loading.LastSeen(state.settlement.originDimension,
                    state.settlement.originX, state.settlement.originZ) : null;
            keepAt(server, state.kingSeen, loading.bodyChunks());
            com.swishhyy.artificialsovereignty.world.loading.LastSeen claim = state.claimEstablished
                ? new com.swishhyy.artificialsovereignty.world.loading.LastSeen(state.kingDimension, state.centerX, state.centerZ) : null;
            int strays = 0;
            for (CitizenState worker : state.workers) {
                Citizen body = villagerEntity(server, worker.uuid);
                if (body != null) {
                    var here = seen(body);
                    boolean outOfClaim = claim == null || claim.farFrom(here.dimension, here.x, here.z, loading.claimChunks());
                    boolean outOfKing = state.kingSeen == null || state.kingSeen.farFrom(here.dimension, here.x, here.z, loading.bodyChunks());
                    worker.straySeen = outOfClaim && outOfKing ? here : null;
                }
                if (worker.straySeen != null && strays < loading.strayLoaders()) {
                    keepAt(server, worker.straySeen, loading.bodyChunks());
                    strays++;
                }
            }
        }
    }

    private static com.swishhyy.artificialsovereignty.world.loading.LastSeen seen(Citizen body) {
        return new com.swishhyy.artificialsovereignty.world.loading.LastSeen(body.level().dimension().identifier().toString(), body.getBlockX(), body.getBlockZ());
    }

    private static void keepAt(MinecraftServer server, com.swishhyy.artificialsovereignty.world.loading.LastSeen spot, int radius) {
        if (spot != null)
            com.swishhyy.artificialsovereignty.world.loading.KingdomChunks.keep(com.swishhyy.artificialsovereignty.world.construction.Sites.level(server, spot.dimension), spot.x, spot.z, radius);
    }

    /** Claim circles last sent to players, for map mods; resent only when a claim changes. */
    private String claimMapJson = "[]";

    private void refreshClaimMap(MinecraftServer server) {
        var claims = new java.util.ArrayList<com.swishhyy.artificialsovereignty.map.ClaimShape>();
        for (var settings : config.kings()) {
            KingdomState state = kingdoms.get(settings.id());
            if (!settings.enabled() || state == null || state.collapsed || !state.claimEstablished) continue;
            String name = com.swishhyy.artificialsovereignty.identity.RealmNames.of(state.identity, state.government.name);
            claims.add(new com.swishhyy.artificialsovereignty.map.ClaimShape(settings.id(), name == null ? settings.id() : name,
                com.swishhyy.artificialsovereignty.world.identity.TagText.primary(settings.id(), state.identity), state.kingDimension,
                state.centerX, state.centerZ, Math.min(state.government.radius, config.world().maxClaimRadius())));
        }
        String json = com.swishhyy.artificialsovereignty.map.ClaimShape.encode(claims);
        if (!json.equals(claimMapJson) && json.length() <= com.swishhyy.artificialsovereignty.network.ClaimMapPayload.MAX_CHARS) {
            claimMapJson = json;
            for (ServerPlayer player : server.getPlayerList().getPlayers()) sendClaimMap(player);
        }
        sendKingMap(server);
    }

    /** King positions reveal Kings anywhere in the world, so only operators get them. */
    private void sendKingMap(MinecraftServer server) {
        var kings = new java.util.ArrayList<com.swishhyy.artificialsovereignty.map.KingMarker>();
        for (var settings : config.kings()) {
            KingdomState state = kingdoms.get(settings.id());
            if (!settings.enabled() || state == null || state.collapsed || state.kingSeen == null) continue;
            Citizen king = kingEntity(server, state);
            String name = com.swishhyy.artificialsovereignty.identity.NameTags.king(
                com.swishhyy.artificialsovereignty.identity.RealmNames.of(state.identity, state.government.name), com.swishhyy.artificialsovereignty.world.identity.KingNames.of(state));
            kings.add(new com.swishhyy.artificialsovereignty.map.KingMarker(settings.id(), name,
                com.swishhyy.artificialsovereignty.world.identity.TagText.primary(settings.id(), state.identity), state.kingSeen.dimension,
                state.kingSeen.x, king == null ? com.swishhyy.artificialsovereignty.map.KingMarker.UNKNOWN_Y : king.getBlockY(), state.kingSeen.z));
        }
        var payload = new com.swishhyy.artificialsovereignty.network.KingMapPayload(com.swishhyy.artificialsovereignty.map.KingMarker.encode(kings));
        if (payload.json().length() > com.swishhyy.artificialsovereignty.network.ClaimMapPayload.MAX_CHARS) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            if (player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)
                && ServerPlayNetworking.canSend(player, com.swishhyy.artificialsovereignty.network.KingMapPayload.TYPE))
                ServerPlayNetworking.send(player, payload);
    }

    private void sendClaimMap(ServerPlayer player) {
        if (ServerPlayNetworking.canSend(player, com.swishhyy.artificialsovereignty.network.ClaimMapPayload.TYPE))
            ServerPlayNetworking.send(player, new com.swishhyy.artificialsovereignty.network.ClaimMapPayload(claimMapJson));
    }

    private void tickKingdoms(MinecraftServer server) {
        if (config.world().automaticSpawn()) spawnFromGeneration(server);
        if (config.world().automaticSpawn() && server.getTickCount() % 200 == 0)
            for (ServerPlayer player : server.getPlayerList().getPlayers()) ensureKingsNearPlayer(player);
        for (var settings : config.kings()) {
            if (!settings.enabled()) continue;
            KingdomState state = kingdoms.get(settings.id());
            if (state != null && state.collapsed) com.swishhyy.artificialsovereignty.world.succession.Refounding.refound(server, realm, settings.id(), state, successionSettings);
            if (state == null || state.collapsed) continue;
            if (state.successionPending) { succeed(server, settings, state); continue; }
            com.swishhyy.artificialsovereignty.world.logistics.DealWatch.check(server, settings.id(), state);
            if (state.kingUuid == null) continue;
            com.swishhyy.artificialsovereignty.world.management.ManagementTicker.tick(server, state,
                (category, summary) -> appendEvent(server, settings.id(), category, summary));
            Citizen king = kingEntity(server, state);
            long day = server.overworld().getGameTime() / 24000L;
            if (king == null) {
                com.swishhyy.artificialsovereignty.world.simulation.UnloadedSimulation.kingUnloaded(state, day, server.getTickCount(),
                    config.rules().recruitmentBread(), recruitRoom(state),
                    (category, summary) -> appendEvent(server, settings.id(), category, summary));
                notifyTerritory(server, settings.id(), state);
                continue;
            }
            Component kingTag = com.swishhyy.artificialsovereignty.world.identity.TagText.king(settings.id(), state, state.generation,
                    com.swishhyy.artificialsovereignty.world.identity.KingNames.of(state));
            if (king.getCustomName() == null || !king.getCustomName().getString().equals(kingTag.getString())) king.setCustomName(kingTag);
            if (!state.claimEstablished) founding.tickUnfounded(server, settings, state, king);
            reconcileUpkeep(server, settings, state, state.kingBehavior, king, king);
            if (!king.isAlive() || state.kingUuid == null) continue;
            if (housing.due(server.getTickCount())) {
                checkHousing(server, settings.id(), state, king);
                com.swishhyy.artificialsovereignty.world.settlement.RecruitmentCheck.update(state, recruitBlocker(state, king),
                    server.getTickCount(), (category, summary) -> appendEvent(server, settings.id(), category, summary));
                com.swishhyy.artificialsovereignty.world.farming.FieldSurvey.run(server, state, (category, summary) -> {
                    appendEvent(server, settings.id(), category, summary);
                    state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + 40);
                });
                com.swishhyy.artificialsovereignty.world.livestock.LivestockCensus.run(server, state, king);
            }
            com.swishhyy.artificialsovereignty.world.simulation.UnloadedSimulation.kingLoaded(state, king, day, server.getTickCount(),
                () -> recruit(server, settings.id()), (category, summary) -> appendEvent(server, settings.id(), category, summary));
            if (state.startingRecruitRemaining > 0 && state.startingRecruitAttempts > 0) {
                state.startingRecruitAttempts--;
                if (recruit(server, settings.id())) state.startingRecruitRemaining--;
            }
            if (state.kingBehavior.hungerDays == 0 || server.getTickCount() % (20 * PerformanceMonitor.HUNGRY_SLOWDOWN) == 0)
                tickCitizen(server, settings, state, state.kingBehavior, king);
            notifyTerritory(server, settings.id(), state);
            KingdomState.HeldSpeech held = state.heldSpeech().peekFirst();
            if (held != null && !state.requestPending) {
                ServerPlayer speaker = server.getPlayerList().getPlayer(held.player());
                // shortcut: words from a player who has left are dropped (they stay in the conversation history).
                if (speaker == null || request(server, settings.id(), held.reason(), speaker, true)) state.heldSpeech().pollFirst();
            }
            if (server.getTickCount() >= state.nextReviewTick && !state.requestPending) {
                request(server, settings.id(), state.inbox.isEmpty() ? "Scheduled strategic review." : "New diplomatic correspondence.", null);
            }
        }
        if (upkeepChanged || server.getTickCount() - lastSavedTick > 1200) {
            upkeepChanged = false;
            periodicSave();
            lastSavedTick = server.getTickCount();
        }
    }

    /** Steps the workers that are due this tick, within the per-tick budget. Returns how many loaded workers were stepped. */
    private int tickWorkers(MinecraftServer server) {
        workerScratch.clear();
        for (var settings : config.kings()) {
            if (!settings.enabled()) continue;
            KingdomState state = kingdoms.get(settings.id());
            if (!stepsWorkers(state)) continue;
            for (CitizenState worker : state.workers) workerScratch.put(worker.uuid, new ScheduledWorker(settings, state, worker));
        }
        if (workerScratch.isEmpty()) return 0;
        long now = server.getTickCount();
        var settings = performance.settings();
        var work = com.swishhyy.artificialsovereignty.performance.WorkBudget.CITIZEN_WORK;
        work.beginTick();
        List<String> due = performance.scheduler().due(workerScratch.keySet(), now, settings.citizenUpdatesPerTick(), settings.nearIntervalTicks(),
            uuid -> idle(workerScratch.get(uuid).worker()));
        int stepped = 0;
        for (int index = 0; index < due.size(); index++) {
            if (work.exhausted(settings) != null) {
                // Still due, so they run first next tick.
                work.recordDeferred(due.size() - index);
                break;
            }
            String uuid = due.get(index);
            ScheduledWorker scheduled = workerScratch.get(uuid);
            // An earlier step this tick may have killed a citizen or ended the reign.
            if (!stepsWorkers(scheduled.state()) || !scheduled.state().workers.contains(scheduled.worker())) continue;
            SimulationTier[] tier = new SimulationTier[1];
            work.step(() -> tier[0] = stepWorker(server, scheduled));
            if (tier[0].loaded()) stepped++;
            boolean idle = tier[0].loaded() && idle(scheduled.worker());
            int interval = idle ? settings.idleIntervalTicks() * performance.throttleMultiplier()
                : performance.interval(tier[0], scheduled.worker().hungerDays > 0);
            performance.scheduler().ran(uuid, now, interval, tier[0], idle);
        }
        return stepped;
    }

    /** A worker with nothing to run sleeps longer; the scheduler wakes it as soon as it is assigned work. */
    private static boolean idle(CitizenState worker) {
        return worker.template == null || worker.completed;
    }

    private static boolean stepsWorkers(KingdomState state) {
        return state != null && !state.collapsed && !state.successionPending && state.kingUuid != null;
    }

    private SimulationTier stepWorker(MinecraftServer server, ScheduledWorker scheduled) {
        var settings = scheduled.settings();
        var worker = scheduled.worker();
        Citizen villager = villagerEntity(server, worker.uuid);
        long gameTime = server.overworld().getGameTime();
        if (villager == null || !villager.isAlive())
            return com.swishhyy.artificialsovereignty.world.simulation.UnloadedSimulation.unloadedStep(scheduled.state(), worker, gameTime)
                ? SimulationTier.ABSTRACT : SimulationTier.UNLOADED;
        reconcileUpkeep(server, settings, scheduled.state(), worker, villager, kingEntity(server, scheduled.state()));
        if (!villager.isAlive()) return SimulationTier.UNLOADED;
        if (com.swishhyy.artificialsovereignty.world.simulation.UnloadedSimulation.loadedStep(scheduled.state(), worker, villager, gameTime,
            (category, summary) -> appendEvent(server, settings.id(), category, summary))) save();
        Component citizenTag = com.swishhyy.artificialsovereignty.world.identity.TagText.citizen(settings.id(), scheduled.state(), worker.title, worker.uuid, worker.givenName);
        if (villager.getCustomName() == null || !villager.getCustomName().getString().equals(citizenTag.getString()))
            villager.setCustomName(citizenTag);
        villager.setCustomNameVisible(true);
        if (!civic.holdsCitizen(server, scheduled.state(), worker, villager))
            tickCitizen(server, settings, scheduled.state(), worker, villager);
        return SimulationTier.classify(true, nearestPlayerDistanceSq(villager), performance.settings().nearDistance());
    }

    private static double nearestPlayerDistanceSq(Citizen villager) {
        double nearest = Double.POSITIVE_INFINITY;
        for (ServerPlayer player : ((ServerLevel) villager.level()).players())
            nearest = Math.min(nearest, villager.distanceToSqr(player));
        return nearest;
    }

    private void tickCitizen(MinecraftServer server, ModConfiguration.King settings, KingdomState state,
                             CitizenState citizen, Citizen villager) {
        if (citizen.completed) com.swishhyy.artificialsovereignty.world.behavior.ActionStep.countIdle(state, citizen, server.getTickCount());
        if (com.swishhyy.artificialsovereignty.world.military.Captivity.held(server, citizen, villager)) return;
        var threat = com.swishhyy.artificialsovereignty.world.military.SelfDefense.target(state, villager);
        if (threat != null && com.swishhyy.artificialsovereignty.world.military.SelfDefense.fight(actionContext(server, settings, state, citizen, villager), threat)) {
            citizen.currentWork = "defend";
            return;
        }
        if (com.swishhyy.artificialsovereignty.world.behavior.StarterRoutine.engage(state, citizen, server.getTickCount())) dirty.mark(settings.id());
        if (citizen.template == null || citizen.completed) return;
        String previousState = citizen.savedState;
        BehaviorMachine machine = state.templates.get(citizen.template);
        if (machine == null) {
            appendEvent(server, settings.id(), "behavior_unassigned", citizen.uuid + " idles: template " + citizen.template + " no longer exists");
            if (!com.swishhyy.artificialsovereignty.world.behavior.CallStack.returnToCaller(citizen, false)) citizen.assign(null);
            return;
        }
        unstick(server, settings, state, citizen, villager);
        try {
            if (citizen.interpreter == null) {
                // A new or reloaded job starts from where the body stands, not on the old job's path.
                if (citizen.savedState == null) villager.getNavigation().stop();
                citizen.interpreter = new BehaviorInterpreter(machine, citizen.savedState, citizen.blackboard(), citizen.arguments);
            }
            citizen.interpreter.tick(new BehaviorInterpreter.ActionAdapter() {
                @Override public BehaviorInterpreter.Outcome perform(String action, Map<String, String> args) {
                    if (citizen.abandonStep) {
                        citizen.abandonStep = false;
                        villager.getNavigation().stop();
                        return BehaviorInterpreter.Outcome.FAILURE;
                    }
                    String key = citizen.interpreter.currentState() + "#" + citizen.interpreter.entries();
                    citizen.currentWork = action;
                    com.swishhyy.artificialsovereignty.world.behavior.WorkAnimation.tick(villager, action, citizen.actionTicks);
                    if (!key.equals(citizen.currentAction)) {
                        citizen.currentAction = key;
                        citizen.actionTicks = 0;
                        citizen.waiting = 0;
                    }
                    citizen.actionTicks++;
                    var produced = com.swishhyy.artificialsovereignty.world.farming.ProductionTracker.before(action, villager);
                    java.util.function.Supplier<BehaviorInterpreter.Outcome> step =
                        () -> SovereigntyGame.this.perform(server, settings, state, citizen, villager, action, args);
                    BehaviorInterpreter.Outcome result;
                    citizen.lastReport = null;
                    try {
                        if (citizen.progressTick >= citizen.actionTicks) citizen.progressTick = 0; // a new step, or one that restarted its own count
                        boolean exhausted = citizen.actionTicks - citizen.progressTick > MAX_ACTION_ATTEMPTS;
                        if (exhausted) citizen.lastReport = action + " gave up after " + MAX_ACTION_ATTEMPTS + " tries without finishing or getting closer.";
                        result = exhausted ? BehaviorInterpreter.Outcome.FAILURE
                            : com.swishhyy.artificialsovereignty.world.behavior.ActionStep.run(state, citizen, villager, action, args,
                                server.getTickCount(), server.overworld().getGameTime() / 24000L,
                                citizen == state.kingBehavior ? step
                                    : () -> com.swishhyy.artificialsovereignty.world.simulation.UnloadedSimulation.measure(state, citizen, villager, action, step));
                    } catch (IllegalArgumentException invalid) {
                        // The interpreter records the reason in the work report; the event carries it to the King too.
                        citizen.currentAction = null;
                        actionFailed(server, settings, state, citizen, action, args, invalid.getMessage());
                        throw invalid;
                    } finally {
                        com.swishhyy.artificialsovereignty.world.farming.ProductionTracker.after(produced, state, villager, server.overworld().getGameTime() / 24000L);
                    }
                    if (result == BehaviorInterpreter.Outcome.SUCCESS) {
                        housing.recordSuccess(state, citizen);
                        // Waiting or looking around between failures is not progress; only real work clears the streak.
                        if (!com.swishhyy.artificialsovereignty.world.behavior.StarterRoutine.IDLE_ACTIONS.contains(action)) citizen.failStreak = 0;
                    } else if (result == BehaviorInterpreter.Outcome.FAILURE) {
                        citizen.failStreak++;
                        citizen.lastFailure = action + (citizen.lastReport == null ? "" : ": " + safe(citizen.lastReport, 120));
                    }
                    if (result != BehaviorInterpreter.Outcome.RUNNING) {
                        citizen.currentAction = null;
                        if (result == BehaviorInterpreter.Outcome.FAILURE) actionFailed(server, settings, state, citizen, action, args, citizen.lastReport);
                    }
                    return result;
                }

                @Override public String shared(String scope, String name) {
                    return com.swishhyy.artificialsovereignty.world.behavior.SharedScopes.read(state, villager.getStringUUID(), scope, name);
                }

                @Override public boolean check(Map<String, String> condition) {
                    return SovereigntyGame.this.perform(server, settings, state, citizen, villager, "check_condition", condition)
                        == BehaviorInterpreter.Outcome.SUCCESS;
                }
            }, housing.steps(server, state, citizen, Math.min(8, config.limits().maxBehaviorStepsPerTick()), config.limits().maxBehaviorStepsPerTick()),
                server.getTickCount(), TemplateLifecycle.report(state, machine.id()));
            var notices = citizen.interpreter.drainNotices();
            // Same throttle as action failures so a misbehaving template cannot flood the King's event log.
            if (!notices.isEmpty() && server.getTickCount() - citizen.lastOutcomeTick >= 200) {
                citizen.lastOutcomeTick = server.getTickCount();
                appendEvent(server, settings.id(), "behavior_notice", who(citizen) + " " + safe(String.join("; ", notices), 300));
            }
            citizen.savedState = citizen.interpreter.resumeToken();
            if (!Objects.equals(previousState, citizen.savedState)) dirty.mark(settings.id());
            String stalled = com.swishhyy.artificialsovereignty.world.behavior.StarterRoutine.rescueStalled(state, citizen);
            if (stalled != null) {
                dirty.mark(settings.id());
                appendEvent(server, settings.id(), "job_stalled", com.swishhyy.artificialsovereignty.identity.PersonalNames.of(citizen.uuid, citizen.givenName)
                    + " (" + citizen.uuid + ")'s job " + stalled + " failed " + com.swishhyy.artificialsovereignty.world.behavior.StarterRoutine.STALLED_FAILURES
                    + " steps with no real work done between them (waiting does not count; last: " + citizen.lastFailure + "). It runs "
                    + com.swishhyy.artificialsovereignty.world.behavior.StarterRoutine.JOB + " until you assign a job again; fix the job's cause first.");
                state.nextReviewTick = ReviewPacing.afterRoutineOutcome(state.nextReviewTick, server.getTickCount(), state.lastRequestTick);
                return;
            }
            if (citizen.interpreter.finished()) {
                String reason = citizen.interpreter.stopReason();
                String ended = citizen.template;
                boolean subroutine = com.swishhyy.artificialsovereignty.world.behavior.CallStack.returnToCaller(citizen, citizen.interpreter.endedInSuccess());
                if (subroutine && reason == null) return;
                citizen.completed = !subroutine;
                dirty.mark(settings.id());
                appendEvent(server, settings.id(), reason == null ? "behavior_finished" : "behavior_stopped",
                    citizen.uuid + (reason == null ? " finished " + ended : " " + ended + ": " + safe(reason, 200)));
                state.nextReviewTick = ReviewPacing.afterRoutineOutcome(state.nextReviewTick, server.getTickCount(), state.lastRequestTick, state.unchangedReviews);
            }
        } catch (RuntimeException exception) {
            citizen.completed = true;
            appendEvent(server, settings.id(), "behavior_error", safe(exception.getMessage(), 200));
        }
    }

    /** Recruitments the configured caps still allow this kingdom. */
    private int recruitRoom(KingdomState state) {
        return Math.max(0, Math.min(config.limits().maxVillagersPerKing() - 1 - state.workers.size(),
            config.limits().maxTotalVillagers() - population()));
    }

    /** Detects a citizen walking in place and tries, in order: a sidestep, clearing soft blocks, abandoning the step. */
    private void unstick(MinecraftServer server, ModConfiguration.King settings, KingdomState state, CitizenState citizen, Citizen body) {
        int strike = com.swishhyy.artificialsovereignty.world.behavior.StuckWatch.check(citizen, body, server.getTickCount());
        if (strike == 0) return;
        ServerLevel level = (ServerLevel) body.level();
        String who = com.swishhyy.artificialsovereignty.identity.PersonalNames.of(citizen.uuid, citizen.givenName)
            + (citizen == state.kingBehavior ? " (the King)" : "");
        String where = body.blockPosition().toShortString();
        String doing = citizen.currentWork == null ? "walking" : citizen.currentWork;
        String note;
        if (strike == 1) {
            com.swishhyy.artificialsovereignty.world.behavior.StuckWatch.sidestep(body);
            note = who + " is stuck at " + where + " during " + doing + "; stepping aside.";
        } else if (strike == 2) {
            int cleared = com.swishhyy.artificialsovereignty.world.behavior.StuckWatch.clearSoftBlocks(level, body, pos -> mayEdit(state, level, pos));
            note = who + " is still stuck at " + where + " during " + doing + "; cleared " + cleared + " leaves or plants around it.";
        } else {
            citizen.abandonStep = true;
            citizen.stuckStrikes = 0;
            note = who + " could not get free at " + where + " and gave up on " + doing + "; its job moves on to its failure step.";
            if (citizen == state.kingBehavior)
                state.nextReviewTick = ReviewPacing.afterRoutineOutcome(state.nextReviewTick, server.getTickCount(), state.lastRequestTick);
        }
        appendEvent(server, settings.id(), "stuck", note);
        var alert = net.minecraft.network.chat.Component.literal("[Sovereignty] " + note).withStyle(net.minecraft.ChatFormatting.GRAY);
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            if (player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) player.sendSystemMessage(alert);
    }

    /** "Aldric (uuid)": the name players see, with the id the King uses to assign jobs. */
    private static String who(CitizenState citizen) {
        return com.swishhyy.artificialsovereignty.identity.PersonalNames.of(citizen.uuid, citizen.givenName) + " (" + citizen.uuid + ")";
    }

    /** Ten minutes: an identical failure from the same citizen within this is not written again. */
    private static final int REPEATED_FAILURE_QUIET_TICKS = 12_000;

    /** Throttled action_failure event with the failure's reason when one is known. */
    private void actionFailed(MinecraftServer server, ModConfiguration.King settings, KingdomState state, CitizenState citizen,
                              String action, Map<String, String> args, String reason) {
        if (server.getTickCount() - citizen.lastOutcomeTick < 200) return;
        citizen.lastOutcomeTick = server.getTickCount();
        String described = action + " " + args + (reason == null ? "" : ": " + safe(reason, 160));
        String failure = described.replaceAll("-?\\d+", "#"); // the same failure a few blocks over is still the same
        // The same failure again (a homeless citizen's sleep every night, say) tells the King nothing new.
        if (failure.equals(citizen.journaledFailure) && server.getTickCount() - citizen.journaledFailureTick < REPEATED_FAILURE_QUIET_TICKS) return;
        citizen.journaledFailure = failure;
        citizen.journaledFailureTick = server.getTickCount();
        // Ten homeless citizens failing to sleep is one fact for the King, not ten lines.
        if (state.failureJournaled == null) state.failureJournaled = new java.util.HashMap<>();
        Integer shared = state.failureJournaled.get(failure);
        if (shared != null && server.getTickCount() - shared < REPEATED_FAILURE_QUIET_TICKS) return;
        if (state.failureJournaled.size() > 64) state.failureJournaled.clear();
        state.failureJournaled.put(failure, server.getTickCount());
        appendEvent(server, settings.id(), "action_failure", who(citizen) + " failed " + described);
        state.nextReviewTick = ReviewPacing.afterRoutineOutcome(state.nextReviewTick, server.getTickCount(), state.lastRequestTick, state.unchangedReviews);
    }

    int population() {
        return kingdoms.values().stream().mapToInt(k -> k.workers.size() + (k.kingUuid == null ? 0 : 1)).sum();
    }

    private static String dimension(ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    /** Tries one step gets before it fails; walking that gets closer starts the count again. */
    private static final int MAX_ACTION_ATTEMPTS = 130;

    /** The action the King or citizen with this UUID is running, or null. */
    private static String citizenWork(KingdomState state, String uuid) {
        if (uuid.equals(state.kingUuid)) return state.kingBehavior == null ? null : state.kingBehavior.currentWork;
        for (CitizenState worker : state.workers) if (uuid.equals(worker.uuid)) return worker.currentWork;
        return null;
    }

    private void onDamage(MinecraftServer server, Citizen entity, net.minecraft.world.damagesource.DamageSource source) {
        // Projectiles, pets and other indirect harm are blamed on whoever is responsible for them.
        Entity attacker = com.swishhyy.artificialsovereignty.world.diplomacy.Culprit.of(source);
        String id = managed.get(entity.getUUID());
        if (id == null) return;
        var state = kingdoms.get(id);
        if (state == null || state.collapsed || !enabledKings.contains(id)) return;
        com.swishhyy.artificialsovereignty.world.survival.SurvivalRecorder.hurt(state, entity, source, server.getTickCount(),
            server.overworld().getGameTime() / 24000L);
        dirty.mark(id);
        if (attacker instanceof net.minecraft.world.entity.Mob mob && !(attacker instanceof ServerPlayer) && !(attacker instanceof Citizen))
            com.swishhyy.artificialsovereignty.world.military.SelfDefense.provoked(entity, mob);
        if (attacker instanceof ServerPlayer player) {
            Visit visit = visits.computeIfAbsent(id + ":" + player.getUUID(), ignored -> new Visit());
            if (!visit.allow("harm", server.getTickCount())) return;
        } else {
            if (server.getTickCount() - state.lastIncidentTick < 100) return;
            state.lastIncidentTick = server.getTickCount();
        }
        String doing = citizenWork(state, entity.getStringUUID());
        appendEvent(server, id, "damage", (attacker == null ? "Environmental hazard (" + source.getMsgId() + ")" : attacker.getName().getString())
            + " hurt " + entity.getName().getString() + " at " + entity.blockPosition().toShortString() + (doing == null ? "" : " during " + doing)
            + (attacker instanceof net.minecraft.world.entity.Mob ? "; it fought back. Hostile mobs hunt your people, most at night: keep them behind lit walls." : ""));
        if (attacker != null && inClaim(state, (ServerLevel) entity.level(), entity.blockPosition())) {
            String alarm = com.swishhyy.artificialsovereignty.world.management.EmergencyCoordinator.citizenAttacked(state,
                attacker.getName().getString(), server.getTickCount(), server.overworld().getGameTime() / 24000L);
            if (alarm != null) appendEvent(server, id, "emergency", alarm);
        }
        if (attacker instanceof ServerPlayer player) {
            playerPolicies.note(server, state, player, entity.getUUID().toString().equals(state.kingUuid) ? "harmed_king" : "harmed_citizen", "");
            playerPolicies.enforceLaw(server, id, state, player, "harm");
            civic.harmed(server, id, state, player, entity.getUUID().toString().equals(state.kingUuid));
            state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + 20);
        } else {
            // Mobs and hazards hurt citizens all night; they bring the review forward, but no sooner than routine work does.
            state.nextReviewTick = ReviewPacing.afterRoutineOutcome(state.nextReviewTick, server.getTickCount(), state.lastRequestTick);
        }
    }

    private void onLocalBreak(ServerLevel level, String player, BlockPos pos) {
        for (var entry : kingdoms.entrySet()) {
            var state = entry.getValue();
            if (state.collapsed || !inClaim(state, level, pos)
                || !enabledKings.contains(entry.getKey())) continue;
            ServerPlayer actor = level.getServer().getPlayerList().getPlayerByName(player);
            if (actor == null || actor.isSpectator()) continue;
            Visit visit = visits.computeIfAbsent(entry.getKey() + ":" + actor.getUUID(), ignored -> new Visit());
            if (!visit.allow("block_break", level.getServer().getTickCount())) continue;
            appendEvent(level.getServer(), entry.getKey(), "territory_activity", player + " broke a block at " + pos);
            playerPolicies.note(level.getServer(), state, actor, "broke_block", pos.toShortString());
            playerPolicies.enforceLaw(level.getServer(), entry.getKey(), state, actor, "block_break");
            state.nextReviewTick = Math.min(state.nextReviewTick, level.getServer().getTickCount() + 20);
        }
    }

    private void onDeath(MinecraftServer server, Citizen entity, net.minecraft.world.damagesource.DamageSource source) {
        // AFTER_DEATH runs after vanilla's own drops, so only what vanilla kept is still on the entity.
        if (managed.containsKey(entity.getUUID()) && entity.level() instanceof ServerLevel level)
            CitizenRemains.takeFrom(level, entity).drop();
        String uuid = entity.getUUID().toString();
        long day = server.overworld().getGameTime() / 24000L;
        for (var state : kingdoms.values()) {
            boolean king = uuid.equals(state.kingUuid);
            if (king || state.workers.stream().anyMatch(c -> uuid.equals(c.uuid)))
                com.swishhyy.artificialsovereignty.world.survival.SurvivalRecorder.died(state, entity, source, day, king);
        }
        String cause = com.swishhyy.artificialsovereignty.world.survival.SurvivalRecorder.cause(source)
            + " at " + entity.blockPosition().toShortString();
        forgetEntity(server, entity, "The sovereign died (" + cause + ").", " (" + cause + ")");
    }

    /**
     * A managed villager removed for good without dying. The inventory is taken now and dropped on the next
     * tick, because spawning entities inside the level's removal callback is not safe.
     */
    private void onRemoved(MinecraftServer server, ServerLevel level, Citizen entity, Entity.RemovalReason reason) {
        if (!managed.containsKey(entity.getUUID())) return;
        pendingRemains.add(CitizenRemains.takeFrom(level, entity));
        String cause = "removed from the world without dying (" + reason.name().toLowerCase(java.util.Locale.ROOT) + ")";
        forgetEntity(server, entity, "The sovereign was " + cause + ".", " " + cause);
    }

    /** Ends a King's reign or a citizen's service; the roster never keeps an entity that no longer exists. */
    private void forgetEntity(MinecraftServer server, Citizen entity, String kingSummary, String citizenDetail) {
        String uuid = entity.getUUID().toString();
        managed.remove(entity.getUUID());
        entityLevels.remove(entity.getUUID());
        for (var entry : kingdoms.entrySet()) {
            var state = entry.getValue();
            var settings = config.kings().stream().filter(k -> k.id().equals(entry.getKey())).findFirst().orElse(null);
            boolean succession = settings != null && settings.deathPolicy().equals("succession");
            if (Succession.kingDied(state, uuid, succession)) {
                appendEvent(server, entry.getKey(), "king_death", kingSummary);
                if (succession && Succession.restartFailedStart(state))
                    appendEvent(server, entry.getKey(), "king_death", "The King fell before founding a realm or gaining a citizen, so a new King will arrive and try again ("
                        + state.failedStarts + " of " + Succession.MAX_FAILED_STARTS + "). Found a claim and shelter before the first night.");
                save();
                return;
            }
            state.workers.stream().filter(c -> uuid.equals(c.uuid)).findFirst()
                .ifPresent(c -> com.swishhyy.artificialsovereignty.world.management.WorkerLoss.record(state, c));
            if (state.workers.removeIf(c -> uuid.equals(c.uuid))) {
                appendEvent(server, entry.getKey(), "citizen_death", uuid + citizenDetail);
                save();
                return;
            }
        }
    }

    /** One kingdom pass of an interregnum: crown a loaded successor, keep waiting, or collapse when no citizen is left. */
    private void succeed(MinecraftServer server, ModConfiguration.King settings, KingdomState state) {
        var successionSettings = com.swishhyy.artificialsovereignty.config.KingOverrides.active().resolve(settings.id(),
            com.swishhyy.artificialsovereignty.config.KingOverrides.SUCCESSION, this.successionSettings, SuccessionSettings.class);
        SuccessionMode mode = successionSettings.successionMode();
        var choice = SuccessionLine.of(mode, settings.id(), state).choose(uuid -> {
            Citizen candidate = villagerEntity(server, uuid);
            return candidate != null && candidate.isAlive();
        }, state.succession().waitedTicks, successionSettings.maxPendingTicks());
        switch (choice.outcome()) {
            case WAIT -> state.succession().waitedTicks += KINGDOM_PASS_TICKS;
            case HOLD -> { } // Nobody is loaded; the fallback clock does not run.
            case COLLAPSE -> {
                Succession.collapse(state);
                save();
            }
            case PROMOTE -> {
                Citizen successor = villagerEntity(server, choice.heir());
                var king = Succession.promote(state, choice.heir(), mode, successionSettings, config.world().inheritHistory());
                successor.removeTag("artificial_sovereignty_worker");
                successor.addTag("artificial_sovereignty_king");
                successor.setCustomName(com.swishhyy.artificialsovereignty.world.identity.TagText.king(settings.id(), state, state.generation,
                    com.swishhyy.artificialsovereignty.world.identity.KingNames.of(state)));
                successor.setCustomNameVisible(true);
                state.contracts = null; // Contracts were the previous sovereign's promises.
                king.bedDimension = dimension((ServerLevel) successor.level());
                state.kingSeen = seen(successor);
                keepAt(server, state.kingSeen, com.swishhyy.artificialsovereignty.world.loading.LoadingSettings.active().bodyChunks());
                state.nextReviewTick = server.getTickCount() + 20;
                appendEvent(server, settings.id(), "succession", "New independent sovereign #" + state.generation + " chosen by "
                    + mode.id() + (choice.fallback() ? " (the preferred successor stayed unloaded)" : "") + "; devise your own ideals.");
                com.swishhyy.artificialsovereignty.world.succession.Accession.afterCoronation(server, realm, settings.id(), state, successionSettings);
                save();
            }
        }
    }

    String laws(KingdomState state) {
        var government = state.government;
        StringBuilder text = new StringBuilder(com.swishhyy.artificialsovereignty.players.CitizenSpeech.kingdomName("", state));
        if (!government.constitution.isBlank()) text.append("\n").append(government.constitution);
        text.append("\n\nLaws:");
        if (government.laws.isEmpty()) text.append(" none");
        government.laws.forEach((name, law) -> text.append("\n \u2022 ").append(name).append(": ").append(law));
        if (!government.enforcement.isEmpty()) {
            text.append("\n\nEnforced:");
            government.enforcement.values().forEach(rule -> text.append("\n \u2022 ").append(com.swishhyy.artificialsovereignty.world.admin.AdminText.rule(rule)));
        }
        text.append("\n\nClaim: ").append(government.radius).append(" blocks around the settlement");
        if (government.taxBread > 0) text.append("\nVoluntary member tax: ").append(government.taxBread).append(" bread a day");
        return text.toString();
    }

    String inspect(MinecraftServer server, String id, KingdomState state) {
        var king = kingEntity(server, state);
        StringBuilder result = new StringBuilder(id + "\n" + laws(state) + "\nRelationships: "
            + state.government.relationships + "\nMembership: " + state.members + "\nRequests: " + state.requests + " failures: " + state.failedRequests
            + " prompt/response characters: " + state.promptCharacters + "/" + state.responseCharacters
            + "\nReported input/output tokens: " + state.inputTokens + "/" + state.outputTokens + " (" + state.tokenReportedRequests + " responses reported usage)"
            + "\nProvider health: " + config.kings().stream().filter(k -> k.id().equals(id)).findFirst().map(providers::healthReport).orElse("not configured")
            + "\nProvider usage (costs in " + providers.settings().currency() + "): " + providerUsage(state).describe(ProviderUsage.HISTORY_DAYS, ProviderUsage.RECENT_REQUESTS)
            + "\nKing behavior: " + state.kingBehavior.template + " state="
            + (state.kingBehavior.completed ? "stopped" : state.kingBehavior.savedState)
            + "\nRecent days: " + state.chronicle.recent(500)
            + "\nWork reports: " + safe(state.reports.toString(), 1800)
            + "\nJustice: " + safe(state.civic().justice.summary(server.overworld().getGameTime() / 24000L, 8, 2), 800)
            + "\nTreaties: " + safe(state.civic().treaties.summary(6), 800)
            + "\nKing inventory: " + (king == null ? "unloaded" : WorldActions.describe(king.getInventory())));
        for (var citizen : state.workers) {
            var entity = villagerEntity(server, citizen.uuid);
            result.append("\n").append(citizen.uuid).append(" ").append(citizen.title).append(" template=").append(citizen.template)
                .append(" hunger=").append(citizen.hungerDays).append(" state=").append(citizen.completed ? "stopped" :
                citizen.interpreter == null ? "idle" : citizen.interpreter.currentState()).append(" inventory=")
                .append(entity == null ? "unloaded" : WorldActions.describe(entity.getInventory()));
        }
        return result.toString();
    }

    boolean inClaim(KingdomState state, ServerLevel level, BlockPos position) {
        if (state.claimEstablished && state.kingDimension.equals(dimension(level))
            && com.swishhyy.artificialsovereignty.construction.ConstructionRecords.inOutpost(state.construction, position.getX(), position.getZ())) return true;
        boolean circle = state.kingDimension.equals(dimension(level))
            && Government.contains(state.centerX, state.centerZ, position.getX(), position.getZ(), Math.min(state.government.radius, config.world().maxClaimRadius()));
        // Accords can cede parts of the circle away or annex areas from another kingdom.
        return state.claimEstablished && com.swishhyy.artificialsovereignty.military.Territory.contains(state.military, circle, dimension(level), position.getX(), position.getZ());
    }

    private boolean mayEdit(KingdomState state, ServerLevel level, BlockPos position) {
        return mayEdit(state, level, position, false);
    }

    /** A log or leaf block out in the wilderness, which a felling citizen may cut like a player when world-access.json allows it. */
    private static boolean wildTree(ServerLevel level, BlockPos position) {
        if (!com.swishhyy.artificialsovereignty.config.WorldAccessSettings.active().wildernessTrees() || !level.hasChunkAt(position)) return false;
        var block = level.getBlockState(position);
        return block.is(net.minecraft.tags.BlockTags.LOGS) || block.is(net.minecraft.tags.BlockTags.LEAVES);
    }

    /** A scouting King has no claim yet; it may work the land it is scouting so it can gather while it chooses a site. */
    private boolean scoutingGround(KingdomState state, ServerLevel level, BlockPos position) {
        var record = state.settlement;
        return !state.claimEstablished && state.scouting() && record != null && record.originDimension.equals(dimension(level))
            && record.withinRadius(position.getX(), position.getZ(),
                com.swishhyy.artificialsovereignty.world.settlement.SettlementSettings.active().scoutRadius());
    }

    /** Reviews in a row with the same population and belongings before the King is told its approach is not working. */
    private static final int STALLED_REVIEWS = 3;

    /**
     * Says so when several strategic reviews in a row found the same population, claim and belongings: a fact
     * the King can act on, without telling it what to do instead.
     */
    private String stalledNotice(MinecraftServer server, KingdomState state, Citizen king) {
        StringBuilder signature = new StringBuilder().append(state.claimEstablished).append('|').append(state.workers.size())
            .append('|').append(WorldActions.describe(king.getInventory()));
        for (CitizenState worker : state.workers) {
            Citizen body = villagerEntity(server, worker.uuid);
            signature.append('|').append(body == null ? "away" : WorldActions.describe(body.getInventory()));
        }
        String now = signature.toString();
        state.unchangedReviews = now.equals(state.lastProgressSignature) ? state.unchangedReviews + 1 : 0;
        state.lastProgressSignature = now;
        if (state.unchangedReviews < STALLED_REVIEWS) return "";
        return "No progress: over your last " + state.unchangedReviews + " decisions your population, claim and every inventory stayed exactly"
            + " the same. Repeating the same plan will not change that; check your jobs' failures and the resources actually near you,"
            + " and consider something different (the area you search may simply lack what you seek).\n";
    }

    /** Citizen actions may also edit outside the claim where dimensions.json allows it; housing and spawning never do. */
    private boolean mayEdit(KingdomState state, ServerLevel level, BlockPos position, boolean citizenAction) {
        return mayEdit(state, level, position, citizenAction, false);
    }

    /** felling: the citizen is felling a tree, which may also take wild trees outside any claim (wildTree). */
    private boolean mayEdit(KingdomState state, ServerLevel level, BlockPos position, boolean citizenAction, boolean felling) {
        if (!config.world().allowWorldEdits() || !(inClaim(state, level, position) || citizenAction && scoutingGround(state, level, position)
            || citizenAction && com.swishhyy.artificialsovereignty.world.dimensions.ForeignEdits.allows(state, level, position)
            || felling && wildTree(level, position))) return false;
        if (!com.swishhyy.artificialsovereignty.config.WorldAccessSettings.active().allows(dimension(level))) return false;
        for (var area : config.world().protectedAreas())
            if (area.dimension().equals(dimension(level)) && Government.contains(area.x(), area.z(), position.getX(), position.getZ(), area.radius())) return false;
        for (var other : kingdoms.values()) if (other != state && !other.collapsed && inClaim(other, level, position)) return false;
        return true;
    }

    /**
     * Picking up loose items needs no claim of our own (scouts, expeditions, unfounded Kings), but never
     * inside a protected area, another kingdom's claim or a dimension the administrator closed.
     */
    private boolean mayGather(KingdomState state, ServerLevel level, BlockPos position) {
        if (!com.swishhyy.artificialsovereignty.config.WorldAccessSettings.active().allows(dimension(level))) return false;
        for (var area : config.world().protectedAreas())
            if (area.dimension().equals(dimension(level)) && Government.contains(area.x(), area.z(), position.getX(), position.getZ(), area.radius())) return false;
        // Its own land stays workable where another claim overlaps it.
        if (state.claimEstablished && inClaim(state, level, position)) return true;
        for (var other : kingdoms.values()) if (other != state && !other.collapsed && other.claimEstablished && inClaim(other, level, position)) return false;
        return true;
    }

    private boolean mayAttack(KingdomState state, Citizen actor, LivingEntity entity) {
        boolean inProtectedArea = false;
        for (var area : config.world().protectedAreas())
            if (entity.level() instanceof ServerLevel level && area.dimension().equals(dimension(level)) && Government.contains(area.x(), area.z(),
                entity.blockPosition().getX(), entity.blockPosition().getZ(), area.radius())) inProtectedArea = true;
        if (entity instanceof ServerPlayer player)
            return FriendlyFire.mayStrikePlayer(config.rules().allowPlayerHostility(), player.isCreative() || player.isSpectator(),
                inProtectedArea, state.government.playerStance(player.getName().getString(), player.getUUID().toString()));
        if (entity instanceof Citizen) {
            String owner = managed.get(entity.getUUID());
            return owner != null && FriendlyFire.mayStrikeCitizen(kingdoms.get(owner) == state, config.rules().allowKingWarfare(),
                inProtectedArea, state.government.relationships.get("king:" + owner));
        }
        if (entity instanceof net.minecraft.world.entity.monster.Enemy) return true;
        if (entity instanceof net.minecraft.world.entity.Mob mob) {
            if (state.defendAgainst != null && state.defendAgainst.contains(
                net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath())) return true;
            if (actor != null && (com.swishhyy.artificialsovereignty.world.military.SelfDefense.isTarget(actor, mob)
                || (actor.getLastHurtByMob() == mob && actor.tickCount - actor.getLastHurtByMobTimestamp()
                    < com.swishhyy.artificialsovereignty.world.military.SelfDefense.RETALIATE_TICKS))) return true;
        }
        return false;
    }

    private void notifyTerritory(MinecraftServer server, String id, KingdomState state) {
        playerPolicies.dailyRecords(server, id, state);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            String key = id + ":" + player.getUUID();
            if (!inClaim(state, player.level(), player.blockPosition())) {
                Visit prior = visits.remove(key);
                if (prior != null && prior.entered && !player.isSpectator()) {
                    playerPolicies.note(server, state, player, "left", "");
                    playerPolicies.enforceLaw(server, id, state, player, "exit");
                }
                continue;
            }
            if (player.isSpectator()) {
                visits.remove(key);
                continue;
            }
            Visit visit = visits.computeIfAbsent(key, ignored -> new Visit());
            playerPolicies.observe(server, id, state, player, visit);
            if (!visit.entered) {
                visit.entered = true;
                player.sendSystemMessage(KingdomChat.notice(id, MessageTone.NOTABLE, "Entering " + com.swishhyy.artificialsovereignty.players.CitizenSpeech.kingdomName(id, state) + ".", laws(state)));
                playerPolicies.note(server, state, player, "entered", "");
                playerPolicies.enforceLaw(server, id, state, player, "entry");
                civic.entered(server, id, state, player);
                appendEvent(server, id, "visitor", player.getName().getString() + " entered territory");
                state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + 20);
            }
        }
    }

    Citizen kingEntity(MinecraftServer server, KingdomState state) {
        return villagerEntity(server, state.kingUuid);
    }

    /** The loaded villager, or null when it is not loaded anywhere (which never means it died). */
    Citizen villagerEntity(MinecraftServer server, String rawUuid) {
        if (rawUuid == null) return null;
        UUID uuid;
        try {
            uuid = UUID.fromString(rawUuid);
        } catch (IllegalArgumentException malformed) {
            return null;
        }
        ResourceKey<Level> known = entityLevels.get(uuid);
        ServerLevel hinted = known == null ? null : server.getLevel(known);
        if (hinted != null && hinted.getEntity(uuid) instanceof Citizen villager) return villager;
        for (ServerLevel level : server.getAllLevels()) {
            if (level == hinted) continue;
            if (level.getEntity(uuid) instanceof Citizen villager) {
                entityLevels.put(uuid, level.dimension());
                return villager;
            }
        }
        entityLevels.remove(uuid);
        return null;
    }

    /**
     * Unloaded citizens do not produce resources. On return, reconcile elapsed upkeep using
     * their actual inventory; the King may pay only when physically nearby.
     */
    private void reconcileUpkeep(MinecraftServer server, ModConfiguration.King settings,
                                 KingdomState state, CitizenState citizen, Citizen entity, Citizen king) {
        long day = entity.level().getGameTime() / 24000L;
        if (citizen.lastUpkeepDay < 0) citizen.lastUpkeepDay = state.lastUpkeepDay < 0 ? day : state.lastUpkeepDay;
        long elapsed = com.swishhyy.artificialsovereignty.economy.UpkeepReckoning.chargedDays(citizen.lastUpkeepDay, day);
        if (elapsed == 0) return;
        dirty.mark(settings.id());
        citizen.lastUpkeepDay = day;
        for (int i = 0; i < elapsed && entity.isAlive(); i++) {
            boolean paid = com.swishhyy.artificialsovereignty.world.farming.FoodUpkeep.pay(entity.getInventory(), config.rules().dailyUpkeepBread())
                || (king != null && entity != king && entity.level() == king.level() && entity.distanceToSqr(king) < 9
                    && com.swishhyy.artificialsovereignty.world.farming.FoodUpkeep.pay(king.getInventory(), config.rules().dailyUpkeepBread()))
                || com.swishhyy.artificialsovereignty.world.logistics.Pantry.payUpkeep((ServerLevel) entity.level(), settings.id(), state,
                    config.rules().dailyUpkeepBread(), "citizen " + citizen.uuid.substring(0, 8));
            if (paid) state.farming().ledger().consumed(day, config.rules().dailyUpkeepBread());
            citizen.hungerDays = com.swishhyy.artificialsovereignty.economy.UpkeepReckoning.hungerAfter(citizen.hungerDays, paid);
            if (paid) continue;
            if (com.swishhyy.artificialsovereignty.economy.UpkeepReckoning.starved(citizen.hungerDays)) {
                entity.kill((ServerLevel) entity.level());
                appendEvent(server, settings.id(), "starvation", "Citizen died after "
                    + com.swishhyy.artificialsovereignty.economy.UpkeepReckoning.STARVATION_DAYS + " unpaid days.");
            } else {
                appendEvent(server, settings.id(), "shortage", citizen.uuid + " could not pay upkeep.");
                state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + 40);
            }
        }
        upkeepChanged = true;
    }

    private boolean consumeBread(Citizen king, int amount) {
        return PhysicalInventory.take(king.getInventory(), Items.BREAD, amount);
    }

    boolean recruit(MinecraftServer server, String kingId) {
        KingdomState state = kingdoms.get(kingId);
        if (state == null || state.collapsed) return false;
        Citizen king = kingEntity(server, state);
        if (king == null || !state.claimEstablished) return false;
        if (state.workers.size() >= config.limits().maxVillagersPerKing() - 1) return false;
        int total = population();
        if (total >= config.limits().maxTotalVillagers()) return false;
        BlockPos bed = availableBed(king, state);
        if (bed == null && (config.rules().requireDedicatedBed() || config.rules().requireSafeBed())) return false;
        boolean fromKing = consumeBread(king, config.rules().recruitmentBread());
        if (!fromKing && !com.swishhyy.artificialsovereignty.world.logistics.Pantry.takeBread((ServerLevel) king.level(), kingId, state,
            config.rules().recruitmentBread(), "recruitment")) return false;
        Entity spawnedWorker = com.swishhyy.artificialsovereignty.entity.ModEntities.CITIZEN.spawn((ServerLevel) king.level(), bed == null ? king.blockPosition().east() : bed.above(), EntitySpawnReason.COMMAND);
        Citizen worker = spawnedWorker instanceof Citizen candidate ? candidate : null;
        if (worker == null) {
            // Refunding in the physical inventory avoids creating resources from nowhere.
            PhysicalInventory.put(king.getInventory(), Items.BREAD, config.rules().recruitmentBread());
            return false;
        }
        worker.addTag("artificial_sovereignty_worker");
        worker.addTag("as_" + kingId);
        worker.setCustomName(com.swishhyy.artificialsovereignty.world.identity.TagText.citizen(kingId, state, com.swishhyy.artificialsovereignty.identity.AppearanceRole.DEFAULT_TITLE, worker.getUUID().toString(), null));
        worker.setCustomNameVisible(true);
        worker.setPersistenceRequired();
        CitizenState data = new CitizenState();
        data.uuid = worker.getUUID().toString();
        data.bed = bed == null ? null : bed.asLong() + "";
        data.bedDimension = dimension((ServerLevel) worker.level());
        data.lastUpkeepDay = worker.level().getGameTime() / 24000L;
        data.template = null;
        state.workers.add(data);
        managed.put(worker.getUUID(), kingId);
        appendEvent(server, kingId, "recruitment", "Recruited a citizen at bed " + bed);
        save();
        return true;
    }

    /** What would stop recruiting now, "" when nothing; the King must be loaded. Mirrors {@link #recruit}'s checks. */
    private String recruitBlocker(KingdomState state, Citizen king) {
        boolean bedRequired = config.rules().requireDedicatedBed() || config.rules().requireSafeBed();
        return com.swishhyy.artificialsovereignty.world.settlement.RecruitmentCheck.blocker(
            new com.swishhyy.artificialsovereignty.world.settlement.RecruitmentCheck.Facts(state.claimEstablished,
                Math.max(PhysicalInventory.count(king.getInventory(), Items.BREAD),
                    com.swishhyy.artificialsovereignty.world.logistics.Pantry.bread((ServerLevel) king.level(), state)), config.rules().recruitmentBread(),
                state.workers.size() < config.limits().maxVillagersPerKing() - 1, population() < config.limits().maxTotalVillagers(),
                bedRequired, bedRequired && state.claimEstablished && availableBed(king, state) != null));
    }

    /** Why a recruitment the King ordered failed, for its journal. */
    String recruitFailure(MinecraftServer server, String kingId) {
        KingdomState state = kingdoms.get(kingId);
        Citizen king = state == null ? null : kingEntity(server, state);
        if (king == null) return "the King is not loaded";
        String blocker = recruitBlocker(state, king);
        return blocker.isEmpty() ? "the new citizen could not be spawned" : blocker;
    }

    private BlockPos availableBed(Citizen king, KingdomState state) {
        // The King only recruits around its actual location and may not fabricate housing.
        ServerLevel level = (ServerLevel) king.level();
        var reservations = Housing.reservations(config.rules(), kingdoms.values());
        BlockPos near = housing.findBed(level, king.blockPosition(), config.rules(), reservations, pos -> mayEdit(state, level, pos));
        if (near != null || state.startingRecruitRemaining <= 0 || !state.claimEstablished) return near;
        // Starting citizens move into the starter beds by the claim centre, wherever the King's work has taken it.
        BlockPos center = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            new BlockPos(state.centerX, 0, state.centerZ));
        return level.hasChunkAt(center) ? housing.findBed(level, center, config.rules(), reservations, pos -> mayEdit(state, level, pos)) : null;
    }

    private void checkHousing(MinecraftServer server, String id, KingdomState state, Citizen king) {
        housing.check(server, state, config.rules(), king, kingdoms.values(), new Housing.KingdomAccess() {
            @Override public boolean inClaim(ServerLevel level, BlockPos pos) { return SovereigntyGame.this.inClaim(state, level, pos); }
            @Override public boolean mayHouse(ServerLevel level, BlockPos pos) { return mayEdit(state, level, pos); }
            @Override public Citizen loaded(String uuid) { return villagerEntity(server, uuid); }
            @Override public void event(String category, String summary) {
                appendEvent(server, id, category, summary);
                state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + 40);
                upkeepChanged = true;
            }
        });
    }

    private BehaviorInterpreter.Outcome perform(MinecraftServer server, ModConfiguration.King settings,
            KingdomState state, CitizenState worker, Citizen villager, String action, Map<String, String> args) {
        return switch (action) {
            case "trade" -> {
                String destination = args.get("king");
                KingdomState other = kingdoms.get(destination);
                if (other == null || other == state || other.collapsed
                    || !enabledKings.contains(destination)
                    || other.government.hostileTo("king:" + settings.id())
                    || com.swishhyy.artificialsovereignty.world.logistics.TradeLog.sanctioned(state, settings.id(), other, destination))
                    yield BehaviorInterpreter.Outcome.FAILURE;
                Citizen seller = kingEntity(server, other);
                Barter offer = other.offers.get(args.get("offer"));
                if (seller == null || seller.level() != villager.level() || offer == null || villager.distanceToSqr(seller) > 16
                    || !offer.exchange(seller.getInventory(), villager.getInventory())) yield BehaviorInterpreter.Outcome.FAILURE;
                com.swishhyy.artificialsovereignty.world.logistics.TradeLog.kingAccepted(server, other, destination, state, settings.id(),
                    args.get("offer"), offer.give(), offer.quantity(), offer.receive(), offer.price());
                yield BehaviorInterpreter.Outcome.SUCCESS;
            }
            case "move_to" -> {
                String target = args.getOrDefault("target", "");
                if (!target.startsWith("king:")) yield worldAction(server, settings, state, worker, villager, action, args);
                KingdomState other = kingdoms.get(target.substring(5));
                Citizen recipient = other == null ? null : kingEntity(server, other);
                if (recipient == null || recipient.level() != villager.level() || villager.distanceToSqr(recipient) > 16384)
                    yield BehaviorInterpreter.Outcome.FAILURE;
                if (villager.distanceToSqr(recipient) <= 9) yield BehaviorInterpreter.Outcome.SUCCESS;
                yield villager.getNavigation().moveTo(recipient.getX(), recipient.getY(), recipient.getZ(), .9)
                    ? BehaviorInterpreter.Outcome.RUNNING : BehaviorInterpreter.Outcome.FAILURE;
            }
            case "wait" -> {
                int target = boundedInt(args.get("ticks"), 40, 20, 2400);
                worker.waiting += 20;
                if (worker.waiting >= target) {
                    worker.waiting = 0;
                    yield BehaviorInterpreter.Outcome.SUCCESS;
                }
                yield BehaviorInterpreter.Outcome.RUNNING;
            }
            case "send_message" -> {
                String message = safe(args.getOrDefault("text", ""), 160);
                if (message.isBlank()) yield BehaviorInterpreter.Outcome.FAILURE;
                if (server.getTickCount() - worker.lastSpoken < 600) {
                    yield BehaviorInterpreter.Outcome.RUNNING;
                }
                worker.lastSpoken = server.getTickCount();
                if (args.containsKey("king")) {
                    if (!deliver(server, settings.id(), args.get("king"), message, villager)) yield BehaviorInterpreter.Outcome.FAILURE;
                } else KingdomChat.broadcast(server, KingdomChat.citizenSays(settings.id(), message));
                yield BehaviorInterpreter.Outcome.SUCCESS;
            }
            case "check_condition" -> com.swishhyy.artificialsovereignty.world.behavior.ConditionChecks.handles(args)
                ? com.swishhyy.artificialsovereignty.world.behavior.ConditionChecks.check(actionContext(server, settings, state, worker, villager), args)
                : worldAction(server, settings, state, worker, villager, action, args);
            default -> {
                // Bad arguments throw IllegalArgumentException; the interpreter turns it into FAILURE and keeps the reason.
                WorldAction extension = ActionRegistry.get(action);
                yield extension == null ? worldAction(server, settings, state, worker, villager, action, args)
                    : extension.perform(actionContext(server, settings, state, worker, villager), args);
            }
        };
    }

    private ActionContext actionContext(MinecraftServer server, ModConfiguration.King settings,
                                        KingdomState state, CitizenState worker, Citizen villager) {
        com.swishhyy.artificialsovereignty.world.navigation.CitizenMotion.authorize(villager,
            pos -> mayEdit(state, (ServerLevel) villager.level(), pos, true), server.getTickCount());
        // Only fell_tree reaches past the claim, and it only cuts trees with natural leaves, never player-built log walls.
        boolean felling = "fell_tree".equals(worker.currentWork);
        return new ActionContext(server, settings, state, worker, villager, kingEntity(server, state),
            pos -> mayEdit(state, (ServerLevel) villager.level(), pos, true, felling),
            entity -> mayAttack(state, villager, entity),
            summary -> {
                worker.lastReport = summary;
                if ((server.getTickCount() - worker.lastObservation >= 200 || worker.lastObservation == 0)
                    && !summary.equals(worker.lastObservationText)) {
                    worker.lastObservation = server.getTickCount();
                    worker.lastObservationText = summary;
                    appendEvent(server, settings.id(), "observation", summary);
                }
            }, pos -> mayPass(state, (ServerLevel) villager.level(), pos, felling));
    }

    /** Where a blocked traveller may dig natural ground, bridge or pillar: its own land and, if allowed, unclaimed land. */
    private boolean mayPass(KingdomState state, ServerLevel level, BlockPos position, boolean felling) {
        return mayEdit(state, level, position, true, felling) || config.world().allowWorldEdits()
            && com.swishhyy.artificialsovereignty.config.WorldAccessSettings.active().wildernessPaths() && mayGather(state, level, position);
    }

    private BehaviorInterpreter.Outcome worldAction(MinecraftServer server, ModConfiguration.King settings,
            KingdomState state, CitizenState worker, Citizen villager, String action, Map<String, String> args) {
        var context = actionContext(server, settings, state, worker, villager);
        if ("check_condition".equals(action) && com.swishhyy.artificialsovereignty.world.mining.MiningConditions.handles(args))
            return com.swishhyy.artificialsovereignty.world.mining.MiningConditions.check(context, args);
        var condition = "check_condition".equals(action) ? com.swishhyy.artificialsovereignty.world.action.ConditionRegistry.get(args.get("condition")) : null;
        if (condition != null) return com.swishhyy.artificialsovereignty.world.action.ConditionRegistry.evaluate(condition, context, args);
        var actions = new WorldActions(villager, worker, context.king(), context.mayEdit(),
            pos -> mayGather(state, (ServerLevel) villager.level(), pos), context.mayAttack(),
            context.report(), state.blueprints);
        actions.recipes = state.recipeBook();
        actions.context = context;
        var outcome = actions.perform(action, args);
        if (outcome == BehaviorInterpreter.Outcome.SUCCESS) {
            String learned = com.swishhyy.artificialsovereignty.world.crafting.RecipeMemory.learn(state.recipeBook(), action, args);
            if (learned != null) appendEvent(server, settings.id(), "recipe_learned", learned);
        }
        if (actions.chestMoved != null)
            com.swishhyy.artificialsovereignty.world.logistics.StorageAccess.noteChestTransfer(context, actions.chestMoved,
                WorldActions.item(args.get("item")), actions.chestDelta);
        return outcome;
    }

    private static int boundedInt(String input, int fallback, int minimum, int maximum) {
        try {
            return Math.max(minimum, Math.min(maximum, Integer.parseInt(input)));
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    void request(MinecraftServer server, String id, String reason, ServerPlayer replyTo) {
        request(server, id, reason, replyTo, false);
    }

    /** Asks the King's model now; true when the request went out. A player's words that meet a busy King wait in its queue. */
    private boolean request(MinecraftServer server, String id, String reason, ServerPlayer replyTo, boolean retry) {
        if (stateFile == null) return false;
        ModConfiguration.King settings = config.kings().stream()
            .filter(k -> k.enabled() && k.id().equals(id)).findFirst().orElse(null);
        KingdomState state = kingdoms.get(id);
        if (settings == null || state == null || state.collapsed) {
            if (replyTo != null) replyTo.sendSystemMessage(Component.literal("King " + id + " is unavailable."));
            return false;
        }
        Citizen king = kingEntity(server, state);
        // Someone speaking to the King skips the spacing between automatic reviews; the per-minute limit still applies.
        boolean spacing = replyTo == null && server.getTickCount() - state.lastRequestTick < Math.max(20, 1200 / config.limits().maxRequestsPerMinute());
        if (king == null || state.requestPending || spacing) return hold(state, id, reason, replyTo, retry);
        if (!dailyBudgetAllows(id, state)) {
            if (providerUsage(state).claimExhaustionNotice(today()))
                appendEvent(server, id, "provider_budget_exhausted",
                    "Daily provider budget used up; strategic reviews pause until the next UTC day while citizens continue.");
            state.nextReviewTick = server.getTickCount() + BUDGET_RECHECK_TICKS;
            if (replyTo != null) replyTo.sendSystemMessage(Component.literal("King " + id + " has used today's provider budget."));
            return false;
        }
        if (!acquireRequestSlot(settings)) return hold(state, id, reason, replyTo, retry);
        state.lastRequestTick = server.getTickCount();
        String prompt = KingPrompt.system(config);
        List<String> sentInbox = Correspondence.batch(state.inbox);
        String goal = com.swishhyy.artificialsovereignty.world.settlement.GoalSettings.active().goalFor(id);
        String stalled = replyTo == null ? stalledNotice(server, state, king) : "";
        String observation = (goal.isEmpty() ? "" : "Goal set by this world's administrator (how you pursue it is yours to decide): " + goal + "\n")
            + stalled
            + "King ID: " + id + "; model: " + settings.model()
            + "; location: " + king.blockPosition()
            + "; day: " + king.level().getGameTime() / 24000L
            + "; your physical inventory: " + WorldActions.describe(king.getInventory())
            + "; your own body: " + (state.kingBehavior.template == null || state.kingBehavior.completed
                ? "idle. Speech and objectives do not move you; only a job named in kingBehavior makes your body act"
                : com.swishhyy.artificialsovereignty.world.behavior.StarterRoutine.JOB.equals(state.kingBehavior.template)
                    ? "running the default settle_in routine (cut wood, sleep at night) until you name a job in kingBehavior"
                    : "running job " + state.kingBehavior.template)
            + "; citizens: " + state.workers.stream().map(w -> w.uuid + ":" + w.title + ":" + w.template).toList()
            + "; jobs (behavior templates): " + state.templates.keySet() + "; building blueprints: " + state.blueprints.keySet()
            + "; action outcomes by template: " + safe(state.reports.toString(), 2400)
            + "; objective: " + safe(state.objective, com.swishhyy.artificialsovereignty.llm.KingDecision.MAX_OBJECTIVE_CHARS)
            + "; memory: " + safe(state.memory, com.swishhyy.artificialsovereignty.llm.KingDecision.MAX_MEMORY_CHARS)
            + "; activity by day: " + state.chronicle.recent(1200)
            + "; recent events: " + state.eventMemory().digest(com.swishhyy.artificialsovereignty.memory.KingdomMemory.DIGEST_CHARACTERS) + "; knowledge reference: " + safe(state.knowledgeNotes, 5000)
            + "; government: " + safe(state.government.observation(), 3000) + "; memberships: " + state.members
            + "; generation: " + state.generation + "; other kingdoms you know of: " + com.swishhyy.artificialsovereignty.diplomacy.KnownKingdoms.others(id, state, kingdoms)
            + "; their standing offers: " + safe(com.swishhyy.artificialsovereignty.diplomacy.KnownKingdoms.offers(id, state, kingdoms), 3000)
            + "; nearby blocks: " + safe(WorldActions.scan(king), 1600) + "; correspondence: " + sentInbox
            + ObservationSections.render(new ObservationContext(server, config, settings, state, king, kingdoms()),
                providers.settings().maxObservationSectionCharacters())
            // Decrees come from administrators and may be long (decree files); other triggers stay short.
            + "; trigger: " + safe(reason, reason.startsWith("DECREE: ") ? com.swishhyy.artificialsovereignty.config.DecreeFiles.MAX_TRIGGER_CHARS : 500);
        send(server, settings, state, prompt, observation, replyTo, sentInbox, false);
        return true;
    }

    /**
     * Keeps an order in force across reviews until it is replaced or cleared (null). A decree that names other
     * kingdoms tells the King they exist; where they are is still for scouts to find.
     */
    void keepDecree(MinecraftServer server, String id, String decree) {
        KingdomState state = kingdoms.get(id);
        if (state == null) return;
        state.decree = decree;
        dirty.mark(id);
        if (decree == null) return;
        for (String other : com.swishhyy.artificialsovereignty.diplomacy.KnownKingdoms.namedIn(id, decree, kingdoms.keySet()))
            state.relations().foreign().contact(other, server.overworld().getGameTime() / 24000L);
    }

    /** Queues a player's words for when the King is free. */
    private static boolean hold(KingdomState state, String id, String reason, ServerPlayer replyTo, boolean retry) {
        if (replyTo == null || retry) return false; // a retry stays at the front of the queue
        state.holdSpeech(replyTo.getUUID(), reason);
        replyTo.sendSystemMessage(Component.literal("King " + id + " is busy; it will answer you as soon as it can."));
        return false;
    }

    private long today() { return ProviderUsage.utcDay(System.currentTimeMillis()); }

    /** The longest-waiting King gets the next shared slot, so one slow or retrying King cannot starve the rest. */
    private final com.swishhyy.artificialsovereignty.llm.RequestQueue requestQueue = new com.swishhyy.artificialsovereignty.llm.RequestQueue();

    private boolean acquireRequestSlot(ModConfiguration.King settings) {
        // A King whose own endpoint is full does not take a place in line it could not use.
        if (!providers.hasCapacity(settings)) return false;
        long now = System.nanoTime() / 1_000_000L;
        if (!requestQueue.myTurn(settings.id(), now)) return false;
        if (!budget.acquire(now, config.limits().maxRequestsPerMinute(), providers.settings().maxConcurrentRequests())) return false;
        requestQueue.served(settings.id());
        return true;
    }

    private boolean dailyBudgetAllows(String id, KingdomState state) {
        var policy = providers.settings().policy(id);
        return providerUsage(state).allows(today(), policy.dailyRequestBudget(), policy.dailyTokenBudget(), policy.costBudget());
    }

    /** Older saves may hold an explicit null. */
    private static ProviderUsage providerUsage(KingdomState state) {
        if (state.providerUsage == null) state.providerUsage = new ProviderUsage();
        return state.providerUsage;
    }

    private static final long REJECTED_DECISION_RETRY_TICKS = 1200;

    /** Sends one strategic request; the caller has already acquired a request slot. */
    private void send(MinecraftServer server, ModConfiguration.King settings, KingdomState state, String prompt,
                      String observation, ServerPlayer replyTo, List<String> sentInbox, boolean correction) {
        String id = settings.id();
        state.requestPending = true;
        state.nextReviewTick = server.getTickCount() + config.limits().reviewIntervalTicks();
        state.requests++;
        providerUsage(state).recordRequest(today());
        state.promptCharacters += prompt.length() + observation.length();
        long expectedSession = session;
        long expectedBudgetEpoch = budgetEpoch;
        String expectedKing = state.kingUuid;
        long sentAt = System.currentTimeMillis();
        var target = providers.target(settings);
        providers.request(settings, prompt, observation).whenComplete((outcome, failure) ->
            server.execute(() -> {
                if (budgetEpoch == expectedBudgetEpoch) budget.release();
                if (session != expectedSession || kingdoms.get(id) != state || !Objects.equals(expectedKing, state.kingUuid)) return;
                state.requestPending = false;
                dirty.mark(id);
                if (failure != null) {
                    com.swishhyy.artificialsovereignty.llm.ProviderAccounting.failed(providerUsage(state), today(), target, target != settings,
                        System.currentTimeMillis() - sentAt, failure, correction, System.currentTimeMillis());
                    state.failedRequests++;
                    state.nextReviewTick = server.getTickCount() + 1200;
                    appendEvent(server, id, "llm_error", RetryPolicy.errorClass(failure) + ": " + safe(failure.getMessage(), 200));
                    if (replyTo != null) replyTo.sendSystemMessage(Component.literal(
                        "King " + id + " is unavailable (check server logs and provider settings)."));
                    ArtificialSovereignty.LOGGER.warn("King {} request failed ({}): {}",
                        id, RetryPolicy.errorClass(failure), safe(failure.getMessage(), 200));
                    return;
                }
                var response = outcome.result();
                state.responseCharacters += response.text().length();
                long tokens;
                if (response.inputTokens() >= 0 && response.outputTokens() >= 0) {
                    state.inputTokens += response.inputTokens();
                    state.outputTokens += response.outputTokens();
                    state.tokenReportedRequests++;
                    tokens = response.inputTokens() + response.outputTokens();
                } else {
                    tokens = ProviderUsage.estimateTokens(prompt.length() + observation.length() + response.text().length());
                }
                providerUsage(state).recordTokens(today(), tokens);
                var rejection = decisions.apply(server, settings, state, response.text(), replyTo, sentInbox);
                providerUsage(state).recordRejection(rejection == null ? null : rejection.reason());
                com.swishhyy.artificialsovereignty.llm.ProviderAccounting.answered(providerUsage(state), providers.settings(), today(), outcome,
                    System.currentTimeMillis() - sentAt, prompt.length() + observation.length(),
                    rejection == null ? null : rejection.reason(), correction, System.currentTimeMillis());
                if (rejection == null || !rejection.beforeMutation()) return;
                // One bad field: keep the rest without another model call; the King is told which field to resend.
                if (decisions.salvage(server, settings, state, response.text(), replyTo, sentInbox) != null) return;
                String followUp = CorrectionPrompt.followUp(observation, rejection.reason(), response.text(), correction);
                if (followUp != null && dailyBudgetAllows(id, state) && acquireRequestSlot(settings)) {
                    appendEvent(server, id, "decision_correction", "Asked the King once to correct its rejected decision.");
                    send(server, settings, state, prompt, followUp, replyTo, sentInbox, true);
                    return;
                }
                // The rejected decision changed nothing; review again soon rather than a whole interval later.
                state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + REJECTED_DECISION_RETRY_TICKS);
            }));
    }

    boolean deliver(MinecraftServer server, String source, String destination, String message, Citizen messenger) {
        var target = kingdoms.get(destination);
        if (target == null || target.collapsed || source.equals(destination) || target.inbox.size() >= 32 || message.isBlank()) return false;
        if (config.world().communication().equals("messenger")) {
            Citizen recipient = kingEntity(server, target);
            if ((messenger == null || recipient == null || recipient.level() != messenger.level() || messenger.distanceToSqr(recipient) > 16)
                && !com.swishhyy.artificialsovereignty.world.diplomacy.Embassies.present(server, kingdoms.get(source), target)) return false;
        }
        target.relations().foreign().contact(source, server.overworld().getGameTime() / 24000L);
        target.inbox.add(source + ": " + safe(message, 300));
        target.nextReviewTick = Math.min(target.nextReviewTick, server.getTickCount() + 20);
        appendEvent(server, destination, "diplomacy", source + " sent " + message);
        return true;
    }

    void appendEvent(MinecraftServer server, String id, String category, String summary) {
        KingdomState state = kingdoms.get(id);
        long day = server.overworld().getGameTime() / 24000L;
        if (state != null) {
            state.chronicle.add(day, category);
            // Succession bumps the generation before its event, so the first event of a new reign resets memory.
            state.eventMemory().onSuccession(state.generation, config.world().inheritHistory(), java.time.Instant.now());
            state.eventMemory().record(day, category, summary);
        }
        dirty.mark(id);
        com.swishhyy.artificialsovereignty.notify.DiscordFeed.event(discordLabel(id, state), day, category, summary);
        if (stateFile == null) return;
        journals.append(stateFile.getParent().resolve(EventJournal.DIRECTORY), id, day, category, summary);
    }

    /** "Realm (king_1)" so the administrator sees both the chosen name and the config id. */
    public static String discordLabel(String id, KingdomState state) {
        String name = state == null ? null : com.swishhyy.artificialsovereignty.identity.RealmNames.of(state.identity, state.government.name);
        return name == null ? id : name + " (" + id + ")";
    }

    /** The Discord feed is optional: a bad discord.json is reported and leaves the feed off, never the mod. */
    private void activateDiscord() {
        try {
            com.swishhyy.artificialsovereignty.notify.DiscordFeed.activate(com.swishhyy.artificialsovereignty.notify.DiscordSettings.load(configDirectory));
        } catch (RuntimeException invalid) {
            ArtificialSovereignty.LOGGER.error("discord.json is not usable, so nothing is posted to Discord: {}", invalid.getMessage());
            com.swishhyy.artificialsovereignty.notify.DiscordFeed.activate(com.swishhyy.artificialsovereignty.notify.DiscordSettings.defaults());
        }
    }

    /** Snapshots on the server thread; the file is written by the background writer. */
    void save() {
        if (stateFile == null) return;
        dirty.markAll();
        stateWriter.submit(stateFile, snapshot());
        writeMemorySnapshots();
    }

    /** Text last written per snapshot file, so an unchanged file is not rewritten every minute. */
    private final Map<java.nio.file.Path, Integer> writtenSnapshots = new HashMap<>();

    /** Rewrites each kingdom's places, relations and crafting files from its state, off the server thread. */
    private void writeMemorySnapshots() {
        java.nio.file.Path memory = stateFile.getParent().resolve(EventJournal.DIRECTORY);
        kingdoms.forEach((id, state) -> {
            if (!id.matches("[a-zA-Z0-9_-]{1,40}")) return;
            var longTerm = new EventJournal(memory, id).longTerm();
            com.swishhyy.artificialsovereignty.world.memory.MemorySnapshots.build(state).forEach((name, text) -> {
                var file = longTerm.resolve(name);
                if (Integer.valueOf(text.hashCode()).equals(writtenSnapshots.put(file, text.hashCode()))) return;
                journals.write(file, text);
            });
        });
    }

    /** Snapshots only kingdoms marked changed since the last save (bounded by periodic full saves). */
    private void periodicSave() {
        if (stateFile == null) return;
        stateWriter.submit(stateFile, snapshot());
        writeMemorySnapshots();
    }

    /** Builds JSON trees on the server thread; turning them into text happens on the writer thread. */
    private java.util.function.Supplier<String> snapshot() {
        var trees = dirty.snapshot(kingdoms, WorldStateStore::tree);
        return () -> WorldStateStore.serializeTrees(trees);
    }

    /** Writes a debug report (status, performance, each King's inspection and event timeline) under the world folder. */
    java.nio.file.Path writeDebugReport(MinecraftServer server) throws java.io.IOException {
        if (stateFile == null) throw new java.io.IOException("No world is loaded.");
        journals.flush();
        var sections = new java.util.ArrayList<java.util.Map.Entry<String, String>>();
        sections.add(java.util.Map.entry("Status", status()));
        sections.add(java.util.Map.entry("Performance", performanceReport(server)));
        java.nio.file.Path events = stateFile.getParent().resolve(EventJournal.DIRECTORY);
        for (var settings : config.kings()) {
            KingdomState state = kingdoms.get(settings.id());
            if (state != null) sections.add(java.util.Map.entry("Inspect " + settings.id(), inspect(server, settings.id(), state)));
            sections.add(java.util.Map.entry("Timeline " + settings.id(), com.swishhyy.artificialsovereignty.world.admin.DebugReport.timeline(settings.id(),
                new EventJournal(events, settings.id()).tail(com.swishhyy.artificialsovereignty.world.admin.DebugReport.JOURNAL_BYTES))));
        }
        String stamp = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        String header = "Artificial Sovereignty debug report " + stamp + "; game day " + server.overworld().getGameTime() / 24000L
            + "; server tick " + server.getTickCount() + "; mod " + net.fabricmc.loader.api.FabricLoader.getInstance()
                .getModContainer(ArtificialSovereignty.MOD_ID).map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("?");
        java.nio.file.Path file = stateFile.getParent().resolve("as-debug").resolve("report-" + stamp + ".txt");
        java.nio.file.Files.createDirectories(file.getParent());
        java.nio.file.Files.writeString(file, com.swishhyy.artificialsovereignty.world.admin.DebugReport.document(header, sections));
        return file;
    }

    String performanceReport(MinecraftServer server) {
        int pending = (int) kingdoms.values().stream().filter(state -> state.requestPending).count();
        Runtime runtime = Runtime.getRuntime();
        var memory = com.swishhyy.artificialsovereignty.performance.MemoryCensus.sizes(dirty.cachedTrees());
        var census = new com.swishhyy.artificialsovereignty.performance.ServerCensus(pending, budget.active(),
            providers.settings().maxConcurrentRequests(), kingdoms.size(), kingdoms.values().stream().mapToInt(state -> state.workers.size()).sum(),
            runtime.totalMemory() - runtime.freeMemory(), runtime.maxMemory(), runtime.availableProcessors(),
            java.lang.management.ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage(),
            com.swishhyy.artificialsovereignty.performance.MemoryCensus.render(memory, journals.pending(), stateWriter.lastWrittenCharacters(),
                performance.scheduler().tracked()));
        return performance.report(server.getTickTimesNanos(), server.tickRateManager().tickrate(), census,
            com.swishhyy.artificialsovereignty.performance.WorkBudget.CITIZEN_WORK.averages());
    }
}
