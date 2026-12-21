package com.swishhyy.artificialsovereignty.world.players;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.swishhyy.artificialsovereignty.network.KingdomViewPayload;
import com.swishhyy.artificialsovereignty.players.CitizenSpeech;
import com.swishhyy.artificialsovereignty.players.Petition;
import com.swishhyy.artificialsovereignty.players.PlayerSettings;
import com.swishhyy.artificialsovereignty.players.PlayerView;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.diplomacy.DiplomacyWatch;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import com.swishhyy.artificialsovereignty.entity.Citizen;

/**
 * Wires player interaction and diplomacy into the server: citizen dialogue, chat requests, the
 * player's kingdom screen, contract verification, reputation events and treaty checks. Everything
 * runs on the server thread and stays idle while no world state is loaded.
 */
public final class PlayerInteractions {
    private static final int TICKS_PER_SECOND = 20;
    private static final int PETITION_SWEEP_TICKS = 1200;
    /** One dialogue line or screen per player per second; a click fires for both hands. */
    private static final int REQUEST_INTERVAL_TICKS = 20;
    // shortcut: one process-wide host for primitives, which the static ActionRegistry builds without game access.
    private static volatile KingdomHost current;
    private final KingdomHost host;
    private final ContractWork contracts;
    private final PlayerDesk desk;
    private final ReputationWatch reputation;
    private final DiplomacyWatch diplomacy;
    private final Map<UUID, Long> lastRequest = new HashMap<>();

    public PlayerInteractions(KingdomHost host) {
        this.host = host;
        this.contracts = new ContractWork(host);
        this.desk = new PlayerDesk(host, contracts);
        this.reputation = new ReputationWatch(host);
        this.diplomacy = new DiplomacyWatch(host);
        current = host;
    }

    /** The game's host, for primitives; set when the game is constructed. */
    public static KingdomHost host() {
        if (current == null) throw new IllegalStateException("No game is running");
        return current;
    }

    public void install() {
        PayloadTypeRegistry.clientboundPlay().register(KingdomViewPayload.TYPE, KingdomViewPayload.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
            !level.isClientSide() && hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer speaker && entity instanceof Citizen villager
                ? (speaker.isShiftKeyDown() && host.kingdomOf(villager) != null ? peek(speaker, villager) : speak(speaker, villager)) : InteractionResult.PASS);
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            if (taken > 0 && host.active() && entity.level() instanceof ServerLevel level) hurt(level.getServer(), entity, com.swishhyy.artificialsovereignty.world.diplomacy.Culprit.of(source));
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (host.active() && com.swishhyy.artificialsovereignty.world.diplomacy.Culprit.of(source) instanceof ServerPlayer killer
                && entity.level() instanceof ServerLevel level) {
                reputation.playerKilled(level.getServer(), killer, entity);
                contracts.kill(level.getServer(), killer, entity);
            }
        });
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            if (host.active() && level instanceof ServerLevel serverLevel && player instanceof ServerPlayer breaker)
                reputation.containerBroken(serverLevel, breaker, pos, blockEntity);
            return true;
        });
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> {
            reputation.forget(listener.player);
            lastRequest.remove(listener.player.getUUID());
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) ->
            dispatcher.register(Commands.literal("kingdom").then(Commands.literal("screen")
                .then(Commands.argument("king", StringArgument.word()).executes(ctx -> screen(ctx.getSource(), StringArgumentType.getString(ctx, "king")))))));
    }

    /** Structured "@king" requests; true when answered here. */
    public boolean handleChat(ServerPlayer player, String kingId, String text) {
        return host.active() && desk.handle(player, kingId, text);
    }

    /** Whether free speech may reach the King's provider now (administrator switch and cooldown). */
    public boolean mayAskKing(ServerPlayer player, String kingId, String text) {
        return desk.mayAskKing(player, kingId, text);
    }

    public void recordReply(String kingId, ServerPlayer player, String speech) {
        desk.recordReply(kingId, player, speech);
    }

    private void tick(MinecraftServer server) {
        if (!host.active()) return;
        int tick = server.getTickCount();
        if (tick % TICKS_PER_SECOND == 0) diplomacy.tick(server);
        if (tick % ContractWork.SAMPLE_TICKS == 0) contracts.sample(server);
        if (tick % PETITION_SWEEP_TICKS == 0) expirePetitions(server);
    }

    private void hurt(MinecraftServer server, LivingEntity victim, Entity attacker) {
        if (victim instanceof Citizen citizen) {
            String kingdom = host.kingdomOf(citizen);
            if (kingdom == null) return;
            if (attacker instanceof ServerPlayer player) reputation.playerHurtCitizen(server, player, kingdom);
            else if (attacker instanceof Citizen other && host.kingdomOf(other) != null)
                diplomacy.attack(server, kingdom, host.kingdomOf(other), victim.blockPosition());
        } else if (victim instanceof ServerPlayer player && attacker instanceof Citizen citizen && host.kingdomOf(citizen) != null) {
            reputation.citizenHurtPlayer(server, host.kingdomOf(citizen), player);
        }
    }

    private InteractionResult peek(ServerPlayer player, Citizen villager) {
        String id = host.kingdomOf(villager);
        boolean editable = id != null && PlayerSettings.forKing(id).allowCitizenInventoryEdit();
        InventoryPeek.open(player, villager, editable);
        return InteractionResult.SUCCESS;
    }

    private InteractionResult speak(ServerPlayer player, Citizen villager) {
        if (!host.active() || !PlayerSettings.active().allowCitizenDialogue()) return InteractionResult.PASS;
        String id = host.kingdomOf(villager);
        if (id == null) return InteractionResult.PASS;
        if (!allowRequest(player)) return InteractionResult.SUCCESS;
        KingdomState state = host.kingdoms().get(id);
        String name = player.getName().getString(), uuid = player.getUUID().toString();
        String villagerUuid = villager.getUUID().toString();
        CitizenState citizen = state.workers.stream().filter(worker -> villagerUuid.equals(worker.uuid)).findFirst().orElse(null);
        var names = com.swishhyy.artificialsovereignty.world.chat.KingdomChat.namesOf(id);
        String speaker = citizen == null ? names.king() + " of " + names.realm()
            : ("Citizen".equals(citizen.title) ? "" : citizen.title + " ")
                + com.swishhyy.artificialsovereignty.identity.PersonalNames.of(citizen.uuid, citizen.givenName) + " of " + names.realm();
        String line = citizen == null ? CitizenSpeech.king(id, state, name, uuid) : CitizenSpeech.citizen(id, state, citizen, name, uuid);
        PlayerContact.tell(player, "[" + speaker + "] " + line);
        state.relations().players().conversations.add(uuid, name, host.day(player.level().getServer()), speaker, line);
        return InteractionResult.SUCCESS;
    }

    private int screen(CommandSourceStack source, String id) {
        ServerPlayer player = source.getPlayer();
        KingdomState state = host.kingdoms().get(id);
        boolean visible = state != null && host.configuration().kings().stream().anyMatch(king -> king.enabled() && king.id().equals(id));
        if (player == null || !host.active() || !visible) {
            source.sendFailure(Component.literal("No kingdom " + (id.length() > 32 ? id.substring(0, 32) : id) + " to show. Try /kingdom list."));
            return 0;
        }
        if (!allowRequest(player)) return 0;
        PlayerView view = PlayerView.build(id, state, new PlayerView.Viewer(player.getName().getString(), player.getUUID().toString(),
            host.day(source.getServer())));
        if (ServerPlayNetworking.canSend(player, KingdomViewPayload.TYPE)) ServerPlayNetworking.send(player, new KingdomViewPayload(view.toJson()));
        else PlayerContact.tell(player, view.toText());
        return 1;
    }

    private boolean allowRequest(ServerPlayer player) {
        long now = player.level().getServer().getTickCount();
        Long last = lastRequest.get(player.getUUID());
        if (last != null && now - last < REQUEST_INTERVAL_TICKS) return false;
        lastRequest.put(player.getUUID(), now);
        return true;
    }

    private void expirePetitions(MinecraftServer server) {
        long day = host.day(server);
        for (String id : host.kingdoms().keySet()) {
            KingdomState state = host.standing(id);
            if (state == null) continue;
            for (Petition petition : state.relations().players().petitions.expire(day)) {
                state.relations().players().conversations.add(petition.player, petition.name, day, "King", "petition " + petition.id + " lapsed");
                host.event(server, id, "petition", "Petition " + petition.id + " of " + petition.name + " lapsed");
                ServerPlayer player = PlayerContact.online(server, petition.player);
                if (player != null) PlayerContact.tell(player, "[" + id + "] Your petition " + petition.id + " lapsed.");
            }
        }
    }
}
