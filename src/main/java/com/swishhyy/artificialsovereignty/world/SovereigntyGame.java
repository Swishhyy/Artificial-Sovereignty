package com.swishhyy.artificialsovereignty.world;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.llm.InferenceClient;
import com.swishhyy.artificialsovereignty.memory.EventJournal;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.llm.KingPrompt;
import com.swishhyy.artificialsovereignty.llm.KingDecision;
import com.swishhyy.artificialsovereignty.llm.RequestBudget;
import com.swishhyy.artificialsovereignty.behavior.Blueprint;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import com.swishhyy.artificialsovereignty.network.AdminSnapshot;
import com.swishhyy.artificialsovereignty.network.AdminView;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Runnable vertical slice. Uses vanilla villagers as physical kings/workers.
 * All world mutation is confined to server tick/event callbacks.
 * An LLM can propose declarative behaviors but never execute Java or commands.
 */
public final class SovereigntyGame {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final InferenceClient INFERENCE = new InferenceClient();
    private static SovereigntyGame active;
    private final Map<UUID, String> managed = new HashMap<>();

    public static boolean isControlled(Villager villager) {
        if (active == null || active.stateFile == null) return false;
        String id = active.managed.get(villager.getUUID());
        if (id == null) return false;
        KingdomState state = active.kingdoms.get(id);
        return state != null && !state.collapsed && active.config.kings().stream().anyMatch(k -> k.enabled() && k.id().equals(id));
    }

    private void indexEntities() {
        managed.clear();
        for (var entry : kingdoms.entrySet()) {
            if (entry.getValue().kingUuid != null) managed.put(UUID.fromString(entry.getValue().kingUuid), entry.getKey());
            for (var citizen : entry.getValue().workers) managed.put(UUID.fromString(citizen.uuid), entry.getKey());
        }
    }


    private final Path configDirectory;
    private ModConfiguration config;
    private Map<String, KingdomState> kingdoms = new HashMap<>();
    private Path stateFile;
    private long lastSavedTick;
    private long session;
    private final RequestBudget budget = new RequestBudget();
    private final Map<String, Long> lastTerritoryNotice = new HashMap<>();
    private record SpawnSite(ServerLevel level, int x, int z) {}
    private final java.util.ArrayDeque<SpawnSite> generatedSites = new java.util.ArrayDeque<>();

    private SovereigntyGame(Path configDirectory, ModConfiguration config) {
        this.configDirectory = configDirectory;
        this.config = config;
    }

    public static void install(Path directory, ModConfiguration config) {
        var game = new SovereigntyGame(directory, config);
        active = game;
        PayloadTypeRegistry.clientboundPlay().register(AdminSnapshot.TYPE, AdminSnapshot.CODEC);
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> {
            if (generated && game.config.world().automaticSpawn() && game.generatedSites.size() < 64) {
                var center = chunk.getPos().getWorldPosition().offset(8, 0, 8);
                game.generatedSites.addLast(new SpawnSite(level, center.getX(), center.getZ()));
            }
        });
        ServerLifecycleEvents.SERVER_STARTED.register(game::onStarted);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            game.save();
            game.session++;
            game.kingdoms.clear();
            game.managed.clear();
            game.generatedSites.clear();
            game.stateFile = null;
        });
        ServerPlayConnectionEvents.JOIN.register((listener, sender, server) ->
            server.execute(() -> { if (game.config.world().automaticSpawn()) game.ensureKingsNearPlayer(listener.player); }));
        ServerTickEvents.END_SERVER_TICK.register(game::onTick);
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            if (entity instanceof Villager villager && villager.level() instanceof ServerLevel level && taken > 0)
                game.onDamage(level.getServer(), villager, source.getEntity());
        });
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, block, blockEntity) -> {
            if (level instanceof ServerLevel serverLevel) game.onLocalBreak(serverLevel, player.getName().getString(), pos);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof Villager villager && villager.level() instanceof ServerLevel level)
                game.onDeath(level.getServer(), villager);
        });
        ServerMessageEvents.CHAT_MESSAGE.register((message, player, boundType) -> {
            String content = message.signedContent().trim();
            int separator = content.indexOf(' ');
            if (!content.startsWith("@") || separator <= 1) return;
            String kingId = content.substring(1, separator);
            String text = content.substring(separator + 1).trim();
            if (text.length() > 0 && text.length() <= 300) {
                game.request(player.level().getServer(), kingId, "Player "
                    + player.getName().getString() + " says: " + text, player);
            }
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) ->
            dispatcher.register(Commands.literal("sovereignty")
                .then(Commands.literal("status").executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(game.status()), false);
                    return 1;
                }))
                .then(Commands.literal("reload").executes(ctx -> {
                    if (!isAdmin(ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_MODERATOR))) return 0;
                    try { game.config = ModConfiguration.load(game.configDirectory); }
                    catch (RuntimeException e) { ctx.getSource().sendFailure(Component.literal("Invalid configuration; previous settings kept.")); return 0; }
                    game.session++;
                    game.kingdoms.values().forEach(k -> k.requestPending = false);
                    if (ctx.getSource().getPlayer() != null) game.ensureKingsNearPlayer(ctx.getSource().getPlayer());
                    ctx.getSource().sendSuccess(() -> Component.literal("Artificial Sovereignty configuration reloaded."), false);
                    return 1;
                }))
                .then(Commands.literal("panel").executes(ctx -> {
                    if (!ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_MODERATOR) || ctx.getSource().getPlayer() == null) return 0;
                    return game.panel(ctx.getSource().getServer(), ctx.getSource().getPlayer());
                }))
                .then(Commands.literal("configure")
                    .then(Commands.argument("king", StringArgumentType.word())
                    .then(Commands.argument("field", StringArgumentType.word())
                    .then(Commands.argument("value", StringArgumentType.greedyString()).executes(ctx -> {
                        if (!ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_MODERATOR)) return 0;
                        try {
                            var next = game.config.editKing(StringArgumentType.getString(ctx, "king"),
                                StringArgumentType.getString(ctx, "field"), StringArgumentType.getString(ctx, "value"));
                            next.save(game.configDirectory);
                            game.config = next;
                            game.session++;
                            game.kingdoms.values().forEach(k -> k.requestPending = false);
                            ctx.getSource().sendSuccess(() -> Component.literal("King configuration saved."), false);
                            if (ctx.getSource().getPlayer() != null) game.panel(ctx.getSource().getServer(), ctx.getSource().getPlayer());
                            return 1;
                        } catch (Exception e) {
                            ctx.getSource().sendFailure(Component.literal("Invalid configuration: " + safe(e.getMessage(), 160)));
                            return 0;
                        }
                    })))))
                .then(Commands.literal("laws").then(Commands.argument("king", StringArgumentType.word()).executes(ctx -> {
                    var kingdom = game.kingdoms.get(StringArgumentType.getString(ctx, "king"));
                    if (kingdom == null) return 0;
                    ctx.getSource().sendSuccess(() -> Component.literal(game.laws(kingdom)), false);
                    return 1;
                })))
                .then(Commands.literal("inspect").then(Commands.argument("king", StringArgumentType.word()).executes(ctx -> {
                    if (!ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_MODERATOR)) return 0;
                    String id = StringArgumentType.getString(ctx, "king");
                    var kingdom = game.kingdoms.get(id);
                    if (kingdom == null) return 0;
                    ctx.getSource().sendSuccess(() -> Component.literal(game.inspect(ctx.getSource().getServer(), id, kingdom)), false);
                    return 1;
                })))
                .then(Commands.literal("spawn").executes(ctx -> {
                    if (!isAdmin(ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_MODERATOR))
                            || ctx.getSource().getPlayer() == null) return 0;
                    game.ensureKingsNearPlayer(ctx.getSource().getPlayer());
                    ctx.getSource().sendSuccess(() -> Component.literal(game.status()), false);
                    return 1;
                }))
                .then(Commands.literal("review").executes(ctx -> {
                    if (!isAdmin(ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_MODERATOR))) return 0;
                    for (var king : game.config.kings()) {
                        if (king.enabled()) game.request(ctx.getSource().getServer(), king.id(),
                            "Administrator requested a strategic review.", ctx.getSource().getPlayer());
                    }
                    ctx.getSource().sendSuccess(() -> Component.literal("Requested review for enabled Kings."), false);
                    return 1;
                }))
                .then(Commands.literal("recruit").executes(ctx -> {
                    if (!isAdmin(ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_MODERATOR))) return 0;
                    int recruited = 0;
                    for (var king : game.config.kings()) {
                        if (king.enabled() && game.recruit(ctx.getSource().getServer(), king.id())) recruited++;
                    }
                    int result = recruited;
                    ctx.getSource().sendSuccess(() -> Component.literal("Recruited " + result
                        + " villagers. Requires a safe unclaimed bed (light >=5) and actual bread."), false);
                    return 1;
                }))
            ));
    }

    private static boolean isAdmin(boolean allowed) { return allowed; }

    private void onStarted(MinecraftServer server) {
        session++;
        budget.reset();
        lastTerritoryNotice.clear();
        lastSavedTick = 0;
        kingdoms = new HashMap<>();
        stateFile = server.getWorldPath(LevelResource.ROOT).resolve("data/artificial-sovereignty.json");
        try {
            kingdoms = WorldStateStore.load(stateFile);
        } catch (IOException | RuntimeException exception) {
            ArtificialSovereignty.LOGGER.error("Could not load world King state; refusing to overwrite it.", exception);
            stateFile = null;
            return;
        }
        for (var king : config.kings()) kingdoms.computeIfAbsent(king.id(), unused -> new KingdomState());
        for (var state : kingdoms.values()) {
            state.nextReviewTick = 100;
            if (state.government == null) state.government = new Government();
            if (state.kingBehavior == null) state.kingBehavior = new CitizenState();
            if (state.generation < 1) state.generation = 1;
        }
        indexEntities();
    }

    private int panel(MinecraftServer server, ServerPlayer player) {
        if (!ServerPlayNetworking.canSend(player, AdminSnapshot.TYPE)) {
            player.sendSystemMessage(Component.literal(status()));
            return 1;
        }
        var rows = new ArrayList<AdminView.KingRow>();
        for (var settings : config.kings()) {
            var state = kingdoms.get(settings.id());
            rows.add(new AdminView.KingRow(settings.id(), settings.enabled(), settings.provider(), settings.model(),
                settings.endpoint(), settings.deathPolicy(), state == null ? "Not spawned" : safe(inspect(server, settings.id(), state), 1100)));
            if (rows.size() >= 12) break;
        }
        var view = new AdminView(rows, safe(status(), 1200), config.limits().toString());
        ServerPlayNetworking.send(player, new AdminSnapshot(GSON.toJson(view)));
        return 1;
    }

    private String status() {
        StringBuilder status = new StringBuilder("Artificial Sovereignty:");
        for (var settings : config.kings()) {
            KingdomState state = kingdoms.get(settings.id());
            status.append("\n").append(settings.id())
                .append(" [").append(settings.enabled() ? settings.provider() : "disabled").append("]")
                .append(" king=").append(state == null ? "not started" :
                    state.collapsed ? "collapsed" : state.kingUuid == null ? "not spawned" : "spawned")
                .append(" workers=").append(state == null ? 0 : state.workers.size())
                .append(" objective=").append(state == null ? "" : safe(state.objective, 80));
        }
        int processors = Runtime.getRuntime().availableProcessors();
        long heapGb = Runtime.getRuntime().maxMemory() / (1024L * 1024L * 1024L);
        long recommendation = Math.max(8, Math.min(128, Math.min(processors * 8L, heapGb * 16)));
        return status.append("\nEstimated starting population cap: ").append(recommendation)
            .append(" (").append(processors).append(" CPUs, ").append(heapGb).append(" GiB Java heap; tune using TPS)").toString();
    }

    private static String safe(String value, int max) {
        if (value == null) return "";
        return value.length() > max ? value.substring(0, max) : value;
    }

    private void ensureKingsNearPlayer(ServerPlayer player) {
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
            spawnKing(server, settings, state, level, x, z);

        }
    }

    private boolean spawnKing(MinecraftServer server, ModConfiguration.King settings, KingdomState state,
                              ServerLevel level, int x, int z) {
        if (!level.hasChunkAt(new BlockPos(x, 0, z))) return false;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos pos = new BlockPos(x, y, z);
        if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()
            || !level.getBlockState(pos.below()).isSolid()) return false;
        for (var other : kingdoms.values()) {
            if (other != state && other.claimEstablished && !other.collapsed && other.kingDimension.equals(dimension(level))
                && Government.contains(other.centerX, other.centerZ, x, z, other.government.radius + 40)) return false;
        }
        for (var area : config.world().protectedAreas()) if (area.dimension().equals(dimension(level))
            && Government.contains(area.x(), area.z(), x, z, area.radius() + 32)) return false;
        Entity spawned = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(
            net.minecraft.resources.Identifier.withDefaultNamespace("villager")).spawn(level, pos, EntitySpawnReason.COMMAND);
        if (!(spawned instanceof Villager villager)) return false;
        villager.addTag("artificial_sovereignty_king");
        villager.addTag("as_" + settings.id());
        villager.setCustomName(Component.literal("AS King " + settings.id()));
        villager.setCustomNameVisible(true);
        villager.setPersistenceRequired();
        PhysicalInventory.put(villager.getInventory(), Items.BREAD,
            Math.min(settings.startingBread(), PhysicalInventory.capacity(villager.getInventory(), Items.BREAD)));
        state.kingUuid = villager.getUUID().toString();
        managed.put(villager.getUUID(), settings.id());
        state.kingBehavior.uuid = state.kingUuid;
        state.kingDimension = dimension(level);
        state.centerX = x;
        state.centerZ = z;
        state.claimEstablished = true;
        state.government.radius = Math.min(32, config.world().maxClaimRadius());
        state.lastUpkeepDay = level.getGameTime() / 24000L;
        state.nextReviewTick = server.getTickCount() + 100;
        appendEvent(server, settings.id(), "spawn", "King entered the world at " + x + "," + y + "," + z);
        for (int i = 1; i < settings.startingVillagers(); i++) if (!recruit(server, settings.id())) break;
        save();
        return true;
    }

    private void spawnFromGeneration(MinecraftServer server) {
        for (int attempt = 0; attempt < 4 && !generatedSites.isEmpty(); attempt++) {
            SpawnSite site = generatedSites.removeFirst();
            if (site.level.getServer() != server || !site.level.hasChunkAt(new BlockPos(site.x, 0, site.z))) continue;
            for (var settings : config.kings()) {
                var state = kingdoms.computeIfAbsent(settings.id(), unused -> new KingdomState());
                if (!settings.enabled() || state.kingUuid != null || state.collapsed || state.successionPending
                    || population() >= config.limits().maxTotalVillagers()) continue;
                if (spawnKing(server, settings, state, site.level, site.x, site.z)) break;
            }
        }
    }

    private void onTick(MinecraftServer server) {
        if (stateFile == null || server.getTickCount() % 20 != 0) return;
        if (config.world().automaticSpawn()) spawnFromGeneration(server);
        if (config.world().automaticSpawn() && server.getTickCount() % 200 == 0)
            for (ServerPlayer player : server.getPlayerList().getPlayers()) ensureKingsNearPlayer(player);
        for (var settings : config.kings()) {
            if (!settings.enabled()) continue;
            KingdomState state = kingdoms.get(settings.id());
            if (state == null || state.collapsed) continue;
            if (state.successionPending) { succeed(server, settings, state); continue; }
            if (state.kingUuid == null) continue;
            Villager king = kingEntity(server, state);
            if (king == null) {
                // An unloaded King is NOT dead. Never resurrect or duplicate unloaded entities.
                continue;
            }
            if (king.getCustomName() == null || !king.getCustomName().getString().startsWith("AS King "))
                king.setCustomName(Component.literal("AS King " + settings.id() + " #" + state.generation));
            if (!state.claimEstablished) {
                state.centerX = king.blockPosition().getX();
                state.centerZ = king.blockPosition().getZ();
                state.kingDimension = dimension((ServerLevel) king.level());
                state.claimEstablished = true;
            }
            long nowDay = king.level().getGameTime() / 24000L;
            if (nowDay > state.lastUpkeepDay) {
                long elapsed = Math.min(7, nowDay - Math.max(0, state.lastUpkeepDay));
                for (int day = 0; day < elapsed; day++) processUpkeep(server, settings, state, king);
                state.lastUpkeepDay = nowDay;
                save();
            }
            tickCitizen(server, settings, state, state.kingBehavior, king);
            for (CitizenState worker : List.copyOf(state.workers)) {
                Villager villager = villagerEntity(server, worker.uuid);
                if (villager != null && villager.isAlive()) {
                    if (villager.getCustomName() == null || !villager.getCustomName().getString().startsWith("AS "))
                        villager.setCustomName(Component.literal("AS " + worker.title + " [" + settings.id() + "] " + worker.uuid.substring(0, 8)));
                    villager.setCustomNameVisible(true);
                    tickCitizen(server, settings, state, worker, villager);
                }
            }
            notifyTerritory(server, settings.id(), state);
            if (server.getTickCount() >= state.nextReviewTick && !state.requestPending) {
                request(server, settings.id(), state.inbox.isEmpty() ? "Scheduled strategic review." : "New diplomatic correspondence.", null);
            }
        }
        if (server.getTickCount() - lastSavedTick > 1200) {
            save();
            lastSavedTick = server.getTickCount();
        }
    }

    private void tickCitizen(MinecraftServer server, ModConfiguration.King settings, KingdomState state,
                             CitizenState citizen, Villager villager) {
        if (citizen.template == null || citizen.completed) return;
        BehaviorMachine machine = state.templates.get(citizen.template);
        if (machine == null) return;
        if (citizen.interpreter == null) citizen.interpreter = new BehaviorInterpreter(machine, citizen.savedState);
        if (citizen.hungerDays > 0 && server.getTickCount() % 60 != 0) return;
        try {
            citizen.interpreter.tick((action, args) -> {
                String key = citizen.interpreter.currentState();
                if (!key.equals(citizen.currentAction)) {
                    citizen.currentAction = key;
                    citizen.actionTicks = 0;
                    citizen.waiting = 0;
                }
                citizen.actionTicks++;
                var result = citizen.actionTicks > 130 ? BehaviorInterpreter.Outcome.FAILURE
                    : perform(server, settings, state, citizen, villager, action, args);
                if (result != BehaviorInterpreter.Outcome.RUNNING) citizen.currentAction = null;
                return result;
            }, 1);
            citizen.savedState = citizen.interpreter.currentState();
            if (citizen.interpreter.finished()) citizen.completed = true;
        } catch (RuntimeException exception) {
            citizen.completed = true;
            appendEvent(server, settings.id(), "behavior_error", safe(exception.getMessage(), 200));
        }
    }

    private int population() {
        return kingdoms.values().stream().mapToInt(k -> k.workers.size() + (k.kingUuid == null ? 0 : 1)).sum();
    }

    private static String dimension(ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    private void onDamage(MinecraftServer server, Villager entity, Entity attacker) {
        String id = managed.get(entity.getUUID());
        if (id == null) return;
        var state = kingdoms.get(id);
        if (state == null || state.collapsed || server.getTickCount() - state.lastIncidentTick < 100) return;
        state.lastIncidentTick = server.getTickCount();
        appendEvent(server, id, "damage", (attacker == null ? "Environmental hazard" : attacker.getName().getString())
            + " hurt " + entity.getName().getString());
        state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + 20);
    }

    private void onLocalBreak(ServerLevel level, String player, BlockPos pos) {
        for (var entry : kingdoms.entrySet()) {
            var state = entry.getValue();
            if (state.collapsed || !inClaim(state, level, pos)
                || level.getServer().getTickCount() - state.lastIncidentTick < 100) continue;
            state.lastIncidentTick = level.getServer().getTickCount();
            appendEvent(level.getServer(), entry.getKey(), "territory_activity", player + " broke a block at " + pos);
            state.nextReviewTick = Math.min(state.nextReviewTick, level.getServer().getTickCount() + 20);
        }
    }

    private void onDeath(MinecraftServer server, Villager entity) {
        String uuid = entity.getUUID().toString();
        managed.remove(entity.getUUID());
        for (var entry : kingdoms.entrySet()) {
            var state = entry.getValue();
            if (uuid.equals(state.kingUuid)) {
                state.kingUuid = null;
                state.kingBehavior = new CitizenState();
                state.requestPending = false;
                var settings = config.kings().stream().filter(k -> k.id().equals(entry.getKey())).findFirst().orElse(null);
                state.successionPending = settings != null && settings.deathPolicy().equals("succession");
                state.collapsed = !state.successionPending;
                appendEvent(server, entry.getKey(), "king_death", "The sovereign died.");
                if (state.collapsed) for (CitizenState citizen : state.workers) citizen.assign(null);
                save();
                return;
            }
            if (state.workers.removeIf(c -> uuid.equals(c.uuid))) {
                appendEvent(server, entry.getKey(), "citizen_death", uuid);
                save();
                return;
            }
        }
    }

    private void succeed(MinecraftServer server, ModConfiguration.King settings, KingdomState state) {
        for (CitizenState citizen : List.copyOf(state.workers)) {
            Villager successor = villagerEntity(server, citizen.uuid);
            if (successor == null || !successor.isAlive()) continue;
            state.workers.remove(citizen);
            successor.removeTag("artificial_sovereignty_worker");
            successor.addTag("artificial_sovereignty_king");
            state.generation++;
            successor.setCustomName(Component.literal("AS King " + settings.id() + " #" + state.generation));
            successor.setCustomNameVisible(true);
            state.kingUuid = citizen.uuid;
            state.kingBehavior = citizen;
            state.kingBehavior.bedDimension = dimension((ServerLevel) successor.level());
            citizen.assign(null);
            state.objective = "";
            state.memory = "";
            if (!config.world().inheritHistory()) state.history = "";
            state.government = new Government();
            state.successionPending = false;
            state.nextReviewTick = server.getTickCount() + 20;
            appendEvent(server, settings.id(), "succession", "New independent sovereign #" + state.generation + "; devise your own ideals.");
            save();
            return;
        }
        if (state.workers.isEmpty()) {
            state.collapsed = true;
            state.successionPending = false;
            save();
        }
    }

    private String laws(KingdomState state) {
        return state.government.name + "\n" + state.government.constitution + "\nLaws: " + state.government.laws
            + "\nClaim radius: " + state.government.radius;
    }

    private String inspect(MinecraftServer server, String id, KingdomState state) {
        var king = kingEntity(server, state);
        StringBuilder result = new StringBuilder(id + "\n" + laws(state) + "\nRelationships: "
            + state.government.relationships + "\nMembership: " + state.members + "\nRequests: " + state.requests + " failures: " + state.failedRequests
            + " prompt/response characters: " + state.promptCharacters + "/" + state.responseCharacters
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

    private boolean inClaim(KingdomState state, ServerLevel level, BlockPos position) {
        return state.claimEstablished && state.kingDimension.equals(dimension(level))
            && Government.contains(state.centerX, state.centerZ, position.getX(), position.getZ(), state.government.radius);
    }

    private boolean mayEdit(KingdomState state, ServerLevel level, BlockPos position) {
        if (!config.world().allowWorldEdits() || !inClaim(state, level, position)) return false;
        for (var area : config.world().protectedAreas())
            if (area.dimension().equals(dimension(level)) && Government.contains(area.x(), area.z(), position.getX(), position.getZ(), area.radius())) return false;
        for (var other : kingdoms.values()) if (other != state && !other.collapsed && inClaim(other, level, position)) return false;
        return true;
    }

    private boolean mayAttack(KingdomState state, LivingEntity entity) {
        if (entity instanceof ServerPlayer player) {
            for (var area : config.world().protectedAreas())
                if (area.dimension().equals(dimension(player.level())) && Government.contains(area.x(), area.z(),
                    player.blockPosition().getX(), player.blockPosition().getZ(), area.radius())) return false;
            return config.rules().allowPlayerHostility()
            && !player.isCreative() && !player.isSpectator() && state.government.hostileTo("player:" + player.getName().getString());
        }
        if (entity instanceof Villager) {
            if (!config.rules().allowKingWarfare()) return false;
            for (var entry : kingdoms.entrySet())
                if (entry.getValue() != state && (entity.getUUID().toString().equals(entry.getValue().kingUuid) || entry.getValue().workers.stream().anyMatch(w -> entity.getUUID().toString().equals(w.uuid))))
                    return state.government.hostileTo("king:" + entry.getKey());
            return false;
        }
        return entity instanceof Monster;
    }

    private void notifyTerritory(MinecraftServer server, String id, KingdomState state) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            String key = id + ":" + player.getUUID();
            if (!inClaim(state, player.level(), player.blockPosition())) {
                lastTerritoryNotice.remove(key);
                continue;
            }
            if (lastTerritoryNotice.putIfAbsent(key, (long) server.getTickCount()) == null) {
                player.sendSystemMessage(Component.literal("Entering " + id + ". " + laws(state)));
                appendEvent(server, id, "visitor", player.getName().getString() + " entered territory");
                state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + 20);
            }
        }
    }

    private Villager kingEntity(MinecraftServer server, KingdomState state) {
        return villagerEntity(server, state.kingUuid);
    }

    private Villager villagerEntity(MinecraftServer server, String rawUuid) {
        if (rawUuid == null) return null;
        try {
            UUID uuid = UUID.fromString(rawUuid);
            for (ServerLevel level : server.getAllLevels()) {
                Entity entity = level.getEntity(uuid);
                if (entity instanceof Villager villager) return villager;
            }
        } catch (IllegalArgumentException ignored) { }
        return null;
    }

    private void processUpkeep(MinecraftServer server, ModConfiguration.King settings,
                               KingdomState state, Villager king) {
        for (CitizenState worker : List.copyOf(state.workers)) {
            Villager villager = villagerEntity(server, worker.uuid);
            if (villager == null || !villager.isAlive()) continue;
            if (consumeBread(villager, config.rules().dailyUpkeepBread()) || (villager.level() == king.level() && villager.distanceToSqr(king) < 9 && consumeBread(king, config.rules().dailyUpkeepBread()))) {
                worker.hungerDays = 0;
            } else {
                worker.hungerDays++;
                if (worker.hungerDays >= 3) {
                    // Starvation is enforced only while the villager is actually loaded.
                    villager.kill((ServerLevel) villager.level());
                    appendEvent(server, settings.id(), "starvation", "CitizenState died after 3 unpaid days.");
                } else {
                    appendEvent(server, settings.id(), "shortage", "Insufficient bread for worker upkeep.");
                }
            }
        }
    }

    private boolean consumeBread(Villager king, int amount) {
        return PhysicalInventory.take(king.getInventory(), Items.BREAD, amount);
    }

    private boolean recruit(MinecraftServer server, String kingId) {
        KingdomState state = kingdoms.get(kingId);
        if (state == null || state.collapsed) return false;
        Villager king = kingEntity(server, state);
        if (king == null) return false;
        if (state.workers.size() >= config.limits().maxVillagersPerKing() - 1) return false;
        int total = population();
        if (total >= config.limits().maxTotalVillagers()) return false;
        BlockPos bed = availableBed(king, state);
        if (bed == null || !consumeBread(king, config.rules().recruitmentBread())) return false;
        Entity spawnedWorker = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("villager")).spawn((ServerLevel) king.level(), bed.above(), EntitySpawnReason.COMMAND);
        Villager worker = spawnedWorker instanceof Villager candidate ? candidate : null;
        if (worker == null) {
            // Refunding in the physical inventory avoids creating resources from nowhere.
            king.getInventory().addItem(new ItemStack(Items.BREAD, config.rules().recruitmentBread()));
            return false;
        }
        worker.addTag("artificial_sovereignty_worker");
        worker.addTag("as_" + kingId);
        worker.setCustomName(Component.literal("AS Citizen " + kingId + " " + worker.getUUID().toString().substring(0, 8)));
        worker.setCustomNameVisible(true);
        worker.setPersistenceRequired();
        CitizenState data = new CitizenState();
        data.uuid = worker.getUUID().toString();
        data.bed = bed.asLong() + "";
        data.bedDimension = dimension((ServerLevel) worker.level());
        data.template = null;
        state.workers.add(data);
        managed.put(worker.getUUID(), kingId);
        appendEvent(server, kingId, "recruitment", "Recruited a citizen at bed " + bed);
        save();
        return true;
    }

    private BlockPos availableBed(Villager king, KingdomState state) {
        var used = new java.util.HashSet<String>();
        for (var kingdom : kingdoms.values()) {
            for (CitizenState worker : kingdom.workers)
                if (worker.bed != null && (worker.bedDimension == null || worker.bedDimension.equals(dimension((ServerLevel) king.level())))) used.add(worker.bed);
        }
        BlockPos center = king.blockPosition();
        // The King only recruits around its actual location and may not fabricate housing.
        for (BlockPos probe : BlockPos.betweenClosed(center.offset(-12, -5, -12),
                center.offset(12, 5, 12))) {
            BlockPos pos = probe.immutable();
            if (!((ServerLevel) king.level()).hasChunkAt(pos)) continue;
            var block = king.level().getBlockState(pos);
            if (!(block.getBlock() instanceof BedBlock) || !block.hasProperty(BedBlock.PART)
                    || block.getValue(BedBlock.PART) != BedPart.FOOT
                    || (config.rules().requireDedicatedBed() && used.contains(Long.toString(pos.asLong())))) continue;
            if (king.level().getBrightness(LightLayer.BLOCK, pos) < config.rules().minimumBedLight()) continue;
            if (config.rules().requireSafeBed()
                    && (!king.level().getBlockState(pos.above()).isAir()
                    || !king.level().getBlockState(pos.below()).isSolid())) continue;
            return pos;
        }
        return null;
    }

    private BehaviorInterpreter.Outcome perform(MinecraftServer server, ModConfiguration.King settings,
            KingdomState state, CitizenState worker, Villager villager, String action, Map<String, String> args) {
        return switch (action) {
            case "move_to" -> {
                String target = args.getOrDefault("target", "");
                if (!target.startsWith("king:")) yield worldAction(server, settings, state, worker, villager, action, args);
                KingdomState other = kingdoms.get(target.substring(5));
                Villager recipient = other == null ? null : kingEntity(server, other);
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
                } else broadcast(server, "[Citizen of " + settings.id() + "] " + message);
                yield BehaviorInterpreter.Outcome.SUCCESS;
            }
            case "delegate" -> {
                String template = args.get("template");
                if (!state.templates.containsKey(template)) yield BehaviorInterpreter.Outcome.FAILURE;
                CitizenState subordinate = state.workers.stream().filter(w -> w != worker && w.uuid.equals(args.get("citizen"))).findFirst().orElse(null);
                if (subordinate == null) yield BehaviorInterpreter.Outcome.FAILURE;
                subordinate.assign(template);
                yield BehaviorInterpreter.Outcome.SUCCESS;
            }
            default -> worldAction(server, settings, state, worker, villager, action, args);
        };
    }

    private BehaviorInterpreter.Outcome worldAction(MinecraftServer server, ModConfiguration.King settings,
            KingdomState state, CitizenState worker, Villager villager, String action, Map<String, String> args) {
        return new WorldActions(villager, worker, kingEntity(server, state),
            pos -> mayEdit(state, (ServerLevel) villager.level(), pos),
            entity -> mayAttack(state, entity),
            summary -> {
                if (server.getTickCount() - worker.lastObservation >= 200 || worker.lastObservation == 0) {
                    worker.lastObservation = server.getTickCount();
                    appendEvent(server, settings.id(), "observation", summary);
                }
            }, state.blueprints).perform(action, args);
    }

    private static int boundedInt(String input, int fallback, int minimum, int maximum) {
        try {
            return Math.max(minimum, Math.min(maximum, Integer.parseInt(input)));
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    private void request(MinecraftServer server, String id, String reason, ServerPlayer replyTo) {
        if (stateFile == null) return;
        ModConfiguration.King settings = config.kings().stream()
            .filter(k -> k.enabled() && k.id().equals(id)).findFirst().orElse(null);
        KingdomState state = kingdoms.get(id);
        if (settings == null || state == null || state.collapsed || state.requestPending) {
            if (replyTo != null) replyTo.sendSystemMessage(Component.literal("King unavailable or currently considering a decision."));
            return;
        }
        Villager king = kingEntity(server, state);
        if (king == null) return;
        if (server.getTickCount() - state.lastRequestTick < Math.max(20, 1200 / config.limits().maxRequestsPerMinute())) {
            if (replyTo != null) replyTo.sendSystemMessage(Component.literal("King is on a configured strategic cooldown."));
            return;
        }
        if (!budget.acquire(System.currentTimeMillis(), config.limits().maxRequestsPerMinute(), 2)) {
            if (replyTo != null) replyTo.sendSystemMessage(Component.literal("Strategic request budget busy; try again shortly."));
            return;
        }
        state.lastRequestTick = server.getTickCount();
        state.requestPending = true;
        state.nextReviewTick = server.getTickCount() +
            Math.max(1200L, config.limits().reviewIntervalDays() * 24000L);
        String prompt = KingPrompt.system(config);
        String observation = "King ID: " + id + "; model: " + settings.model()
            + "; location: " + king.blockPosition()
            + "; day: " + king.level().getGameTime() / 24000L
            + "; your physical inventory: " + WorldActions.describe(king.getInventory())
            + "; citizens: " + state.workers.stream().map(w -> w.uuid + ":" + w.title + ":" + w.template).toList()
            + "; behavior templates: " + state.templates.keySet() + "; building blueprints: " + state.blueprints.keySet()
            + "; objective: " + safe(state.objective, 400)
            + "; memory: " + safe(state.memory, 1500)
            + "; recent events: " + state.history
            + "; government: " + safe(GSON.toJson(state.government), 3000) + "; memberships: " + state.members
            + "; generation: " + state.generation + "; other kingdoms: " + kingdoms.entrySet().stream().filter(e -> e.getValue().claimEstablished).map(e -> e.getKey() + " at " + e.getValue().centerX + "," + e.getValue().centerZ + " (" + e.getValue().kingDimension + ")").toList()
            + "; nearby blocks: " + safe(WorldActions.scan(king), 1600) + "; correspondence: " + safe(state.inbox.toString(), 2000)
            + "; trigger: " + safe(reason, 500);
        state.requests++;
        state.promptCharacters += prompt.length() + observation.length();
        long expectedSession = session;
        String expectedKing = state.kingUuid;
        List<String> sentInbox = List.copyOf(state.inbox);
        INFERENCE.request(settings, prompt, observation).whenComplete((response, failure) ->
            server.execute(() -> {
                budget.release();
                if (session != expectedSession || kingdoms.get(id) != state || !Objects.equals(expectedKing, state.kingUuid)) return;
                state.requestPending = false;
                if (failure != null) {
                    state.failedRequests++;
                    state.nextReviewTick = server.getTickCount() + 1200;
                    appendEvent(server, id, "llm_error", safe(failure.getMessage(), 200));
                    if (replyTo != null) replyTo.sendSystemMessage(Component.literal(
                        "King " + id + " is unavailable (check server logs and provider settings)."));
                    ArtificialSovereignty.LOGGER.warn("King {} request failed: {}",
                        id, safe(failure.getMessage(), 200));
                    return;
                }
                state.inbox.removeAll(sentInbox);
                state.responseCharacters += response.length();
                apply(server, settings, state, response, replyTo);
            }));
    }

    private static int countBread(Villager villager) {
        int total = 0;
        var inventory = villager.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i).is(Items.BREAD)) total += inventory.getItem(i).getCount();
        }
        return total;
    }

    private void apply(MinecraftServer server, ModConfiguration.King settings, KingdomState state,
                       String raw, ServerPlayer replyTo) {
        try {
            JsonObject response = KingDecision.parse(raw);
            if (response.has("blueprint")) {
                Blueprint blueprint = GSON.fromJson(response.get("blueprint"), Blueprint.class);
                if (state.blueprints.size() >= 64 && !state.blueprints.containsKey(blueprint.id()))
                    throw new IllegalArgumentException("Blueprint limit reached");
                state.blueprints.put(blueprint.id(), blueprint);
            }
            if (config.rules().allowPlayerJoining() && response.has("membership")) {
                for (var entry : response.getAsJsonObject("membership").entrySet()) {
                    if (state.members.size() >= 128 && !state.members.containsKey(entry.getKey())) break;
                    if ("none".equals(entry.getValue().getAsString())) state.members.remove(entry.getKey());
                    else state.members.put(entry.getKey(), entry.getValue().getAsString());
                }
            }
            if (response.has("objective") && response.get("objective").isJsonPrimitive())
                state.objective = safe(response.get("objective").getAsString(), 500);
            if (response.has("memory") && response.get("memory").isJsonPrimitive())
                state.memory = safe(response.get("memory").getAsString(), 2500);
            if (response.has("behavior") && response.get("behavior").isJsonObject()) {
                BehaviorMachine machine = BehaviorMachine.parse(response.get("behavior").toString());
                if (state.templates.size() >= 128 && !state.templates.containsKey(machine.id()))
                    throw new IllegalArgumentException("Template limit reached");
                state.templates.put(machine.id(), machine);
                boolean assignAll = response.has("assignAll")
                    && response.get("assignAll").getAsBoolean();
                if (assignAll) {
                    for (CitizenState worker : state.workers) {
                        worker.assign(machine.id());
                    }
                }
                appendEvent(server, settings.id(), "template", "King created behavior " + machine.id());
            }
            applyAssignments(server, settings, state, response);
            applyGovernment(state, response);
            if (response.has("diplomacy") && response.get("diplomacy").isJsonObject()) {
                for (var entry : response.getAsJsonObject("diplomacy").entrySet())
                    deliver(server, settings.id(), entry.getKey(), safe(entry.getValue().getAsString(), 300), kingEntity(server, state));
            }
            if (response.has("recruit") && response.get("recruit").getAsInt() > 0) {
                if (!recruit(server, settings.id())) {
                    appendEvent(server, settings.id(), "recruitment_failed",
                        "Recruitment requires bread, room under population cap and safe unclaimed bed.");
                } else if (response.has("recruitTemplate")) {
                    String template = response.get("recruitTemplate").getAsString();
                    if (state.templates.containsKey(template)) state.workers.getLast().assign(template);
                }
            }
            if (response.has("message") && response.get("message").isJsonPrimitive()) {
                String speech = safe(response.get("message").getAsString(), 200);
                if (!speech.isBlank()) {
                    if (replyTo != null) replyTo.sendSystemMessage(Component.literal(
                        "[King " + settings.id() + "] " + speech));
                    else broadcast(server, "[King " + settings.id() + "] " + speech);
                }
            }
            appendEvent(server, settings.id(), "decision", "Objective: " + safe(state.objective, 200));
            save();
        } catch (RuntimeException exception) {
            appendEvent(server, settings.id(), "decision_rejected", safe(exception.getMessage(), 200));
            ArtificialSovereignty.LOGGER.warn("Rejected King {} decision: {}", settings.id(),
                safe(exception.getMessage(), 300));
            if (replyTo != null) replyTo.sendSystemMessage(Component.literal(
                "King " + settings.id() + " produced an invalid decision; inspect server logs."));
        }
    }

    private void applyAssignments(MinecraftServer server, ModConfiguration.King settings, KingdomState state, JsonObject response) {
        if (response.has("kingBehavior")) {
            String template = response.get("kingBehavior").getAsString();
            if (state.templates.containsKey(template)) state.kingBehavior.assign(template);
        }
        if (response.has("assignments") && response.get("assignments").isJsonObject()) {
            var assignments = response.getAsJsonObject("assignments");
            for (var citizen : state.workers) if (assignments.has(citizen.uuid)) {
                String template = assignments.get(citizen.uuid).getAsString();
                if (state.templates.containsKey(template)) citizen.assign(template);
            }
        }
        if (response.has("titles") && response.get("titles").isJsonObject()) {
            var titles = response.getAsJsonObject("titles");
            for (var citizen : state.workers) if (titles.has(citizen.uuid)) {
                citizen.title = safe(titles.get(citizen.uuid).getAsString(), 40);
                Villager entity = villagerEntity(server, citizen.uuid);
                if (entity != null) entity.setCustomName(Component.literal("AS " + citizen.title + " [" + settings.id() + "] " + citizen.uuid.substring(0, 8)));
            }
        }
    }

    private void applyGovernment(KingdomState state, JsonObject response) {
        if (!response.has("government") || !response.get("government").isJsonObject()) return;
        JsonObject decision = response.getAsJsonObject("government");
        Government government = state.government;
        if (decision.has("name")) government.name = safe(decision.get("name").getAsString(), 80);
        if (decision.has("constitution")) government.constitution = safe(decision.get("constitution").getAsString(), 500);
        if (decision.has("radius")) government.radius = Math.max(8, Math.min(config.world().maxClaimRadius(), decision.get("radius").getAsInt()));
        if (decision.has("laws") && decision.get("laws").isJsonObject())
            for (var law : decision.getAsJsonObject("laws").entrySet()) government.setLaw(law.getKey(), law.getValue().getAsString());
        if (decision.has("relationships") && decision.get("relationships").isJsonObject())
            for (var relation : decision.getAsJsonObject("relationships").entrySet()) government.setRelationship(relation.getKey(), relation.getValue().getAsString());
        if (decision.has("offices") && decision.get("offices").isJsonObject()) {
            for (var office : decision.getAsJsonObject("offices").entrySet()) {
                if (government.offices.size() >= 32 && !government.offices.containsKey(office.getKey())) break;
                government.offices.put(safe(office.getKey(), 40), safe(office.getValue().getAsString(), 200));
            }
        }
    }

    private boolean deliver(MinecraftServer server, String source, String destination, String message, Villager messenger) {
        var target = kingdoms.get(destination);
        if (target == null || target.collapsed || source.equals(destination) || target.inbox.size() >= 32 || message.isBlank()) return false;
        if (config.world().communication().equals("messenger")) {
            Villager recipient = kingEntity(server, target);
            if (messenger == null || recipient == null || recipient.level() != messenger.level() || messenger.distanceToSqr(recipient) > 16) return false;
        }
        target.inbox.add(source + ": " + safe(message, 300));
        target.nextReviewTick = Math.min(target.nextReviewTick, server.getTickCount() + 20);
        appendEvent(server, destination, "diplomacy", source + " sent " + message);
        return true;
    }

    private void appendEvent(MinecraftServer server, String id, String category, String summary) {
        KingdomState state = kingdoms.get(id);
        if (state != null) {
            String updated = (state.history == null ? "" : state.history) + "\n" + category + ": " + safe(summary, 500);
            state.history = updated.substring(Math.max(0, updated.length() - 4000));
        }
        if (stateFile == null) return;
        try {
            new EventJournal(stateFile.getParent().resolve("as-events"), id).append(id, category, summary);
        } catch (IOException exception) {
            ArtificialSovereignty.LOGGER.warn("Cannot write King journal", exception);
        }
    }

    private static void broadcast(MinecraftServer server, String text) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.sendSystemMessage(Component.literal(text));
        }
    }

    private void save() {
        if (stateFile == null) return;
        try {
            WorldStateStore.save(stateFile, kingdoms);
        } catch (IOException exception) {
            ArtificialSovereignty.LOGGER.error("Failed saving civilization state", exception);
        }
    }
}
