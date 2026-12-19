package com.swishhyy.artificialsovereignty.world.governance;

import com.swishhyy.artificialsovereignty.governance.Bounties;
import com.swishhyy.artificialsovereignty.governance.GovernanceSettings;
import com.swishhyy.artificialsovereignty.governance.Visit;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import java.util.HashMap;
import java.util.Map;

/**
 * Entry point of government and law mechanics for the game: law enforcement, territory checks, player
 * civic commands, the daily civic sweep, citizen custody and the Fabric events they need.
 */
public final class CivicAuthority {
    private static final int CHECK_INTERVAL_TICKS = 20;
    private static CivicAuthority active;
    private final CivicWorld world;
    private GovernanceSettings settings;
    private final Payments payments;
    private final LawEnforcement laws;
    private final Custody custody;
    private final TerritoryWatch territory;
    private final InteractionWatch interactions;
    private final CivicCommands commands;
    private final CivicDaily daily;
    /** Rate limits for interaction events, per kingdom and player; dropped when the player leaves. */
    private final Map<String, Visit> visits = new HashMap<>();

    public CivicAuthority(CivicWorld world, GovernanceSettings settings) {
        this.world = world;
        this.settings = settings;
        this.payments = new Payments(world);
        this.laws = new LawEnforcement(world, this::settings, payments);
        this.custody = new Custody(world, laws, this::settings);
        this.territory = new TerritoryWatch(laws, this::settings);
        this.interactions = new InteractionWatch(world, laws, key -> visits.computeIfAbsent(key, ignored -> new Visit()));
        this.commands = new CivicCommands(world, payments, custody);
        this.daily = new CivicDaily(world, laws, this::settings);
        active = this;
    }

    /** The running game's authority, for primitives and handlers registered statically. */
    public static CivicAuthority active() {
        if (active == null) throw new IllegalStateException("Civic mechanics are not installed");
        return active;
    }

    public GovernanceSettings settings() {
        return settings;
    }

    public void apply(GovernanceSettings updated) {
        settings = updated;
    }

    Custody custody() {
        return custody;
    }

    public Payments payments() {
        return payments;
    }

    boolean inClaim(KingdomState state, ServerPlayer player) {
        return world.inClaim(state, player.level(), player.blockPosition());
    }

    public void register() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel)
                interactions.onUseBlock(serverPlayer, serverLevel, hand, hit);
            return InteractionResult.PASS;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register(this::onDeath);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % CHECK_INTERVAL_TICKS == 0) interactions.checkClosed(server);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            visits.clear();
            interactions.clear();
        });
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> {
            String suffix = ":" + listener.player.getUUID();
            visits.keySet().removeIf(key -> key.endsWith(suffix));
            interactions.forget(listener.player.getUUID());
        });
    }

    /** Laws enforcing {@code event}; {@code where} is the event position, or null for the player's own. */
    public void enforce(MinecraftServer server, String id, KingdomState state, ServerPlayer player, String event, BlockPos where) {
        laws.enforce(server, id, state, player, event, where);
    }

    /** Harm to the King or a citizen: the general "harm" event plus the specific one. */
    public void harmed(MinecraftServer server, String id, KingdomState state, ServerPlayer player, boolean king) {
        laws.enforce(server, id, state, player, "harm", null);
        laws.enforce(server, id, state, player, king ? "harm_king" : "harm_citizen", null);
    }

    /** First entry into the claim on a visit: "entry", plus "trespass" for players who are neither members nor invited. */
    public void entered(MinecraftServer server, String id, KingdomState state, ServerPlayer player) {
        laws.enforce(server, id, state, player, "entry", null);
        String status = state.members.get(player.getName().getString());
        if (!"member".equals(status) && !"invited".equals(status)) laws.enforce(server, id, state, player, "trespass", null);
    }

    /** Held conditions of a player standing in the claim this pass. */
    public void observe(MinecraftServer server, String id, KingdomState state, ServerPlayer player, Visit visit) {
        followRename(state, player);
        territory.observe(server, id, state, player, visit);
    }

    public void daily(MinecraftServer server, String id, KingdomState state) {
        daily.run(server, id, state);
    }

    /** True when the citizen must not run its behavior this step (detained or on strike). */
    public boolean holdsCitizen(MinecraftServer server, KingdomState state, CitizenState citizen, Villager villager) {
        return CitizenCustody.hold(server, state, citizen, villager);
    }

    /** Answers a civic chat command; false when the text is not one. */
    public boolean command(ServerPlayer player, String id, KingdomState state, String text) {
        return commands.handle(player, id, state, text);
    }

    /** Keeps a renamed member's membership, tax record and payment day under their current name. */
    private void followRename(KingdomState state, ServerPlayer player) {
        String name = player.getName().getString();
        String previous = state.civic().citizenship.followRename(state.members, player.getUUID().toString(), name);
        if (previous == null) return;
        state.civic().taxes.rename(previous, name);
        Long paid = state.taxPaidDay.remove(previous);
        if (paid != null) state.taxPaidDay.put(name, paid);
    }

    /** A player killed by another player earns any open bounty this kingdom posted on the victim. */
    private void onDeath(LivingEntity entity, DamageSource source) {
        if (!(entity instanceof ServerPlayer victim) || !(source.getEntity() instanceof ServerPlayer killer) || killer == victim
            || !settings.allowBounties() || !world.config().rules().allowPlayerHostility()) return;
        MinecraftServer server = victim.level().getServer();
        long day = CivicWorld.day(server);
        for (var entry : world.kingdoms().entrySet()) {
            KingdomState state = entry.getValue();
            if (state.collapsed || !world.active(entry.getKey())) continue;
            Bounties.Bounty bounty = state.civic().bounties.earn(victim.getUUID().toString(), killer.getUUID().toString(),
                killer.getName().getString(), day);
            if (bounty == null) continue;
            world.event(server, entry.getKey(), "bounty", killer.getName().getString() + " killed " + victim.getName().getString()
                + " and earned the bounty of " + bounty.count + " " + bounty.item);
            state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + 40);
            LawEnforcement.tell(killer, entry.getKey(), "You earned the bounty on " + victim.getName().getString()
                + ". Collect it with \"@" + entry.getKey() + " claim bounty\" near the King.");
            world.save();
        }
    }
}
