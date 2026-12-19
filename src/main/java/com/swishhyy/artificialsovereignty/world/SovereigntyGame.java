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

    public static final class Worker {
        public String uuid;
        public String template;
        public String bed;
        public int hungerDays;
        public transient BehaviorInterpreter interpreter;
        public transient int waiting;
        public transient long lastSpoken;
    }
    public static final class Kingdom {
        public String kingUuid;
        public String kingDimension = "minecraft:overworld";
        public String objective = "";
        public String memory = "";
        public String history = "";
        public boolean collapsed;
        public long lastUpkeepDay = -1;
        public long nextReviewTick;
        public Map<String, BehaviorMachine> templates = new HashMap<>();
        public List<Worker> workers = new ArrayList<>();
        public transient boolean requestPending;
        public transient long lastRequestTick = -10000;
    }

    private final Path configDirectory;
    private ModConfiguration config;
    private Map<String, Kingdom> kingdoms = new HashMap<>();
    private Path stateFile;
    private long lastSavedTick;

    private SovereigntyGame(Path configDirectory, ModConfiguration config) {
        this.configDirectory = configDirectory;
        this.config = config;
    }

    public static void install(Path directory, ModConfiguration config) {
        var game = new SovereigntyGame(directory, config);
        active = game;
        ServerLifecycleEvents.SERVER_STARTED.register(game::onStarted);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            game.save();
            game.kingdoms.clear();
            game.stateFile = null;
        });
        ServerPlayConnectionEvents.JOIN.register((listener, sender, server) ->
            server.execute(() -> game.ensureKingsNearPlayer(listener.player)));
        ServerTickEvents.END_SERVER_TICK.register(game::onTick);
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
                    game.config = ModConfiguration.load(game.configDirectory);
                    if (ctx.getSource().getPlayer() != null) game.ensureKingsNearPlayer(ctx.getSource().getPlayer());
                    ctx.getSource().sendSuccess(() -> Component.literal("Artificial Sovereignty configuration reloaded."), false);
                    return 1;
                }))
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
        kingdoms = new HashMap<>();
        stateFile = server.getWorldPath(LevelResource.ROOT).resolve("data/artificial-sovereignty.json");
        if (Files.exists(stateFile)) {
            try {
                var type = new TypeToken<Map<String, Kingdom>>() {}.getType();
                Map<String, Kingdom> stored = GSON.fromJson(
                    Files.readString(stateFile, StandardCharsets.UTF_8), type);
                if (stored != null) kingdoms.putAll(stored);
            } catch (IOException | RuntimeException exception) {
                ArtificialSovereignty.LOGGER.error("Could not load world King state; refusing to overwrite it.", exception);
                stateFile = null;
            }
        }
        for (var king : config.kings()) kingdoms.computeIfAbsent(king.id(), unused -> new Kingdom());
    }

    private String status() {
        StringBuilder status = new StringBuilder("Artificial Sovereignty:");
        for (var settings : config.kings()) {
            Kingdom state = kingdoms.get(settings.id());
            status.append("\n").append(settings.id())
                .append(" [").append(settings.enabled() ? settings.provider() : "disabled").append("]")
                .append(" king=").append(state == null ? "not started" :
                    state.collapsed ? "collapsed" : state.kingUuid == null ? "not spawned" : "spawned")
                .append(" workers=").append(state == null ? 0 : state.workers.size())
                .append(" objective=").append(state == null ? "" : safe(state.objective, 80));
        }
        return status.toString();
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
            int offset = 7 + index++ * 12;
            if (!settings.enabled()) continue;
            Kingdom state = kingdoms.computeIfAbsent(settings.id(), unused -> new Kingdom());
            if (state.kingUuid != null || state.collapsed) continue;
            ServerLevel level = player.level();
            int x = player.blockPosition().getX() + offset;
            int z = player.blockPosition().getZ() + 4;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            Entity spawnedKing = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("villager")).spawn(level, new BlockPos(x, y, z), EntitySpawnReason.COMMAND);
            Villager villager = spawnedKing instanceof Villager candidate ? candidate : null;
            if (villager == null) {
                ArtificialSovereignty.LOGGER.warn("Could not spawn King {}", settings.id());
                continue;
            }
            villager.addTag("artificial_sovereignty_king");
            villager.addTag("as_" + settings.id());
            villager.setCustomName(Component.literal("King " + settings.id()));
            villager.setCustomNameVisible(true);
            villager.setPersistenceRequired();
            if (settings.startingBread() > 0) {
                villager.getInventory().addItem(new ItemStack(Items.BREAD, Math.min(settings.startingBread(), 64)));
            }
            state.kingUuid = villager.getUUID().toString();
            state.lastUpkeepDay = level.getGameTime() / 24000L;
            state.nextReviewTick = server.getTickCount() + 100;
            appendEvent(server, settings.id(), "spawn", "King entered the world at " + x + "," + y + "," + z);
            save();
        }
    }

    private void onTick(MinecraftServer server) {
        if (stateFile == null || server.getTickCount() % 20 != 0) return;
        for (var settings : config.kings()) {
            if (!settings.enabled()) continue;
            Kingdom state = kingdoms.get(settings.id());
            if (state == null || state.collapsed || state.kingUuid == null) continue;
            Villager king = kingEntity(server, state);
            if (king == null) {
                // An unloaded King is NOT dead. Never resurrect or duplicate unloaded entities.
                continue;
            }
            long nowDay = king.level().getGameTime() / 24000L;
            if (nowDay > state.lastUpkeepDay) {
                long elapsed = Math.min(7, nowDay - Math.max(0, state.lastUpkeepDay));
                for (int day = 0; day < elapsed; day++) processUpkeep(server, settings, state, king);
                state.lastUpkeepDay = nowDay;
                save();
            }
            for (Worker worker : state.workers) {
                Villager villager = villagerEntity(server, worker.uuid);
                if (villager == null || !villager.isAlive() || worker.template == null) continue;
                BehaviorMachine machine = state.templates.get(worker.template);
                if (machine == null) continue;
                if (worker.interpreter == null || worker.interpreter.finished()) {
                    worker.interpreter = new BehaviorInterpreter(machine);
                }
                // Hungry villagers have lower productivity without needing a model call.
                if (worker.hungerDays > 0 && server.getTickCount() % 60 != 0) continue;
                try {
                    worker.interpreter.tick((action, args) ->
                        perform(server, settings, state, worker, villager, action, args),
                        Math.min(3, config.limits().maxBehaviorStepsPerTick()));
                } catch (RuntimeException exception) {
                    worker.interpreter = null;
                    appendEvent(server, settings.id(), "behavior_error",
                        safe(exception.getMessage(), 200));
                }
            }
            if (server.getTickCount() >= state.nextReviewTick && !state.requestPending) {
                request(server, settings.id(), "Scheduled strategic review.", null);
            }
        }
        if (server.getTickCount() - lastSavedTick > 1200) {
            save();
            lastSavedTick = server.getTickCount();
        }
    }

    private Villager kingEntity(MinecraftServer server, Kingdom state) {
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
                               Kingdom state, Villager king) {
        for (Worker worker : state.workers) {
            Villager villager = villagerEntity(server, worker.uuid);
            if (villager == null || !villager.isAlive()) continue;
            if (consumeBread(king, config.rules().dailyUpkeepBread())) {
                worker.hungerDays = 0;
            } else {
                worker.hungerDays++;
                if (worker.hungerDays >= 3) {
                    // Starvation is enforced only while the villager is actually loaded.
                    villager.kill((ServerLevel) king.level());
                    appendEvent(server, settings.id(), "starvation", "Worker died after 3 unpaid days.");
                } else {
                    appendEvent(server, settings.id(), "shortage", "Insufficient bread for worker upkeep.");
                }
            }
        }
    }

    private boolean consumeBread(Villager king, int amount) {
        if (amount <= 0) return true;
        Container inventory = king.getInventory();
        // This vertical slice uses the King's real inventory. Chests and hauling come later.
        int available = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(Items.BREAD)) available += stack.getCount();
        }
        if (available < amount) return false;
        int left = amount;
        for (int slot = 0; slot < inventory.getContainerSize() && left > 0; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.is(Items.BREAD)) continue;
            int consumed = Math.min(left, stack.getCount());
            stack.shrink(consumed);
            left -= consumed;
        }
        inventory.setChanged();
        return true;
    }

    private boolean recruit(MinecraftServer server, String kingId) {
        Kingdom state = kingdoms.get(kingId);
        if (state == null || state.collapsed) return false;
        Villager king = kingEntity(server, state);
        if (king == null) return false;
        if (state.workers.size() >= config.limits().maxVillagersPerKing() - 1) return false;
        int total = kingdoms.values().stream().mapToInt(k -> k.workers.size() + (k.kingUuid == null ? 0 : 1)).sum();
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
        worker.setCustomName(Component.literal("Citizen of " + kingId));
        worker.setPersistenceRequired();
        Worker data = new Worker();
        data.uuid = worker.getUUID().toString();
        data.bed = bed.asLong() + "";
        data.template = state.templates.isEmpty() ? null : state.templates.keySet().iterator().next();
        state.workers.add(data);
        appendEvent(server, kingId, "recruitment", "Recruited a citizen at bed " + bed);
        save();
        return true;
    }

    private BlockPos availableBed(Villager king, Kingdom state) {
        var used = new java.util.HashSet<String>();
        for (Worker worker : state.workers) if (worker.bed != null) used.add(worker.bed);
        BlockPos center = king.blockPosition();
        // The King only recruits around its actual location and may not fabricate housing.
        for (BlockPos probe : BlockPos.betweenClosed(center.offset(-12, -5, -12),
                center.offset(12, 5, 12))) {
            BlockPos pos = probe.immutable();
            var block = king.level().getBlockState(pos);
            if (!(block.getBlock() instanceof BedBlock) || !block.hasProperty(BedBlock.PART)
                    || block.getValue(BedBlock.PART) != BedPart.FOOT
                    || used.contains(Long.toString(pos.asLong()))) continue;
            if (king.level().getBrightness(LightLayer.BLOCK, pos) < config.rules().minimumBedLight()) continue;
            if (config.rules().requireSafeBed()
                    && (!king.level().getBlockState(pos.above()).isAir()
                    || !king.level().getBlockState(pos.below()).isSolid())) continue;
            return pos;
        }
        return null;
    }

    private BehaviorInterpreter.Outcome perform(MinecraftServer server, ModConfiguration.King settings,
            Kingdom state, Worker worker, Villager villager, String action, Map<String, String> args) {
        return switch (action) {
            case "wait" -> {
                int target = boundedInt(args.get("ticks"), 40, 20, 2400);
                worker.waiting += 20;
                if (worker.waiting >= target) {
                    worker.waiting = 0;
                    yield BehaviorInterpreter.Outcome.SUCCESS;
                }
                yield BehaviorInterpreter.Outcome.RUNNING;
            }
            case "observe" -> {
                appendEvent(server, settings.id(), "observation",
                    "Citizen at " + villager.blockPosition() + " sees biome and blocks; detailed scanning pending.");
                yield BehaviorInterpreter.Outcome.SUCCESS;
            }
            case "move_to" -> {
                String target = args.getOrDefault("target", "king");
                Villager king = kingEntity(server, state);
                if (king == null) yield BehaviorInterpreter.Outcome.FAILURE;
                double x = king.getX(), y = king.getY(), z = king.getZ();
                if (target.equals("nearest_player")) {
                    ServerPlayer nearest = server.getPlayerList().getPlayers().stream()
                        .filter(p -> p.level() == villager.level() && p.distanceToSqr(villager) <= 1024)
                        .min(java.util.Comparator.comparingDouble(p -> p.distanceToSqr(villager)))
                        .orElse(null);
                    if (nearest == null) yield BehaviorInterpreter.Outcome.FAILURE;
                    x = nearest.getX();
                    y = nearest.getY();
                    z = nearest.getZ();
                } else if (!target.equals("king")) {
                    yield BehaviorInterpreter.Outcome.FAILURE;
                }
                if (villager.distanceToSqr(x, y, z) <= 9.0) yield BehaviorInterpreter.Outcome.SUCCESS;
                boolean navigating = villager.getNavigation().moveTo(x, y, z, 0.8);
                yield navigating ? BehaviorInterpreter.Outcome.RUNNING : BehaviorInterpreter.Outcome.FAILURE;
            }
            case "send_message" -> {
                String message = safe(args.getOrDefault("text", ""), 160);
                if (message.isBlank()) yield BehaviorInterpreter.Outcome.FAILURE;
                if (server.getTickCount() - worker.lastSpoken < 600) {
                    yield BehaviorInterpreter.Outcome.RUNNING;
                }
                worker.lastSpoken = server.getTickCount();
                broadcast(server, "[Citizen of " + settings.id() + "] " + message);
                yield BehaviorInterpreter.Outcome.SUCCESS;
            }
            default -> BehaviorInterpreter.Outcome.FAILURE;
        };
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
        Kingdom state = kingdoms.get(id);
        if (settings == null || state == null || state.collapsed || state.requestPending) return;
        Villager king = kingEntity(server, state);
        if (king == null) return;
        if (server.getTickCount() - state.lastRequestTick < 200) {
            if (replyTo != null) replyTo.sendSystemMessage(Component.literal("King is on a 10-second cooldown."));
            return;
        }
        state.lastRequestTick = server.getTickCount();
        state.requestPending = true;
        state.nextReviewTick = server.getTickCount() +
            Math.max(1200L, config.limits().reviewIntervalDays() * 24000L);
        String prompt = """
            You are a physical King villager in Minecraft. You have never played before.
            You can discover mechanics, decide your own objectives, speak to players and create
            reusable worker state machines. There are no predetermined professions, technology
            goals, enemies or victory requirements. Only world rules and tool capabilities.
            Your output MUST be a JSON object, without markdown:
            {"message":"optional <=200 character speech","objective":"your current goal",
             "memory":"short personal notes","behavior":{"id":"new_unique_name",
             "initialState":"state_id","states":{"state_id":{"action":"wait",
             "arguments":{"ticks":"40"},"onSuccess":"STOP","onFailure":"STOP"}}},
             "assignAll":true,"recruit":0}
            Every property is optional. Behavior supports only actions:
            wait (ticks 20-2400), observe (no arguments), move_to (target king
            or nearest_player), send_message (text <=160). States choose onSuccess
            and onFailure as another existing state ID or STOP. Each machine has <=128 states.
            A citizen follows state machines locally; you are NOT consulted per action.
            Recruit costs %d bread from your physical inventory; needs a dedicated safe
            unclaimed bed within 12 blocks with block light >= %d.
            Daily worker upkeep is %d bread. You can recruit 0 or 1 citizen per decision.
            Failed orders are not free; save and adapt designs in later reviews.
            You cannot execute code, shell commands, arbitrary server commands, or teleport.
            """.formatted(config.rules().recruitmentBread(), config.rules().minimumBedLight(),
                config.rules().dailyUpkeepBread());
        String observation = "King ID: " + id + "; model: " + settings.model()
            + "; location: " + king.blockPosition()
            + "; day: " + king.level().getGameTime() / 24000L
            + "; stored bread in your inventory: " + countBread(king)
            + "; citizens: " + state.workers.size()
            + "; behavior templates: " + state.templates.keySet()
            + "; objective: " + safe(state.objective, 400)
            + "; memory: " + safe(state.memory, 1500)
            + "; recent events: " + safe(state.history, 1600)
            + "; trigger: " + safe(reason, 500);
        INFERENCE.request(settings, prompt, observation).whenComplete((response, failure) ->
            server.execute(() -> {
                state.requestPending = false;
                if (failure != null) {
                    appendEvent(server, id, "llm_error", safe(failure.getMessage(), 200));
                    if (replyTo != null) replyTo.sendSystemMessage(Component.literal(
                        "King " + id + " is unavailable (check server logs and provider settings)."));
                    ArtificialSovereignty.LOGGER.warn("King {} request failed: {}",
                        id, safe(failure.getMessage(), 200));
                    return;
                }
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

    private void apply(MinecraftServer server, ModConfiguration.King settings, Kingdom state,
                       String raw, ServerPlayer replyTo) {
        try {
            String json = raw.trim();
            if (json.startsWith("```")) {
                int newline = json.indexOf('\n');
                int end = json.lastIndexOf("```");
                if (newline >= 0 && end > newline) json = json.substring(newline + 1, end).trim();
            }
            JsonObject response = JsonParser.parseString(json).getAsJsonObject();
            if (response.has("objective") && response.get("objective").isJsonPrimitive())
                state.objective = safe(response.get("objective").getAsString(), 500);
            if (response.has("memory") && response.get("memory").isJsonPrimitive())
                state.memory = safe(response.get("memory").getAsString(), 2500);
            if (response.has("behavior") && response.get("behavior").isJsonObject()) {
                BehaviorMachine machine = BehaviorMachine.parse(response.get("behavior").toString());
                if (machine.states().values().stream().anyMatch(s -> !List.of(
                    "wait", "observe", "move_to", "send_message").contains(s.action()))) {
                    throw new IllegalArgumentException("Behavior contains unimplemented Minecraft actions");
                }
                state.templates.put(machine.id(), machine);
                boolean assignAll = response.has("assignAll")
                    && response.get("assignAll").getAsBoolean();
                if (assignAll) {
                    for (Worker worker : state.workers) {
                        worker.template = machine.id();
                        worker.interpreter = null;
                    }
                }
                appendEvent(server, settings.id(), "template", "King created behavior " + machine.id());
            }
            if (response.has("recruit") && response.get("recruit").getAsInt() > 0) {
                if (!recruit(server, settings.id())) {
                    appendEvent(server, settings.id(), "recruitment_failed",
                        "Recruitment requires bread, room under population cap and safe unclaimed bed.");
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

    private void appendEvent(MinecraftServer server, String id, String category, String summary) {
        Kingdom state = kingdoms.get(id);
        if (state != null) {
            state.history = safe((state.history == null ? "" : state.history) + "\n"
                + category + ": " + safe(summary, 180), 1600);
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
            Files.createDirectories(stateFile.getParent());
            Path temporary = stateFile.resolveSibling(stateFile.getFileName() + ".tmp");
            Files.writeString(temporary, GSON.toJson(kingdoms) + "\n", StandardCharsets.UTF_8);
            Files.move(temporary, stateFile, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException exception) {
            ArtificialSovereignty.LOGGER.error("Failed saving civilization state", exception);
        }
    }
}
