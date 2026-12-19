package com.swishhyy.artificialsovereignty.world.players;

import com.swishhyy.artificialsovereignty.players.Agreements;
import com.swishhyy.artificialsovereignty.players.PlayerRelations;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Reputation facts from what players observably do around a kingdom: defending its people,
 * fighting beside it, breaking stocked containers in its claim, and breaking agreements.
 */
public final class ReputationWatch {
    /** Kills this close to a kingdom's loaded citizens count as help to that kingdom. */
    public static final double NEARBY_RADIUS = 16;
    /** One assisted/fought_alongside fact per player, kingdom and kind per minute, so the short fact list is not flooded. */
    public static final long NOTE_INTERVAL_TICKS = 1200;
    private final KingdomHost host;
    private final Map<String, Long> lastNoted = new HashMap<>();

    public ReputationWatch(KingdomHost host) {
        this.host = host;
    }

    /** A player killed something: a monster near a kingdom's people, or that kingdom's enemy. */
    public void playerKilled(MinecraftServer server, ServerPlayer killer, LivingEntity victim) {
        if (!(victim.level() instanceof ServerLevel level)) return;
        Set<String> nearby = kingdomsNear(level, victim);
        long day = host.day(server);
        if (victim instanceof Enemy) {
            for (String id : nearby)
                noteLimited(server, id, killer, "assisted", "killed " + BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).getPath(), day);
            return;
        }
        String enemyKingdom = victim instanceof Villager villager ? host.kingdomOf(villager) : null;
        for (String id : nearby) {
            KingdomState state = host.standing(id);
            boolean enemy = enemyKingdom != null && state.military != null && state.military.wars.containsKey(enemyKingdom)
                || victim instanceof ServerPlayer prey && prey != killer
                && state.government.hostileToPlayer(prey.getName().getString(), prey.getUUID().toString());
            if (enemy) noteLimited(server, id, killer, "fought_alongside", "killed " + victim.getName().getString(), day);
        }
    }

    /** A player hurt a kingdom's citizen: any agreement between them is broken by the player. */
    public void playerHurtCitizen(MinecraftServer server, ServerPlayer player, String kingdom) {
        KingdomState state = host.standing(kingdom);
        if (state == null) return;
        long day = host.day(server);
        Agreements.Agreement broken = state.relations().players().agreements.breakBy(player.getUUID().toString(), "player", day);
        if (broken == null) return;
        PlayerContact.endAgreementStance(state.government, player.getName().getString(), player.getUUID().toString(), broken.kind.stance());
        PlayerContact.note(state, player, day, "betrayed", broken.kind.id() + " " + broken.id);
        host.event(server, kingdom, "player_agreement", player.getName().getString() + " broke " + broken.kind.id() + " agreement " + broken.id + " by harming a citizen");
        PlayerContact.tell(player, "[" + kingdom + "] You broke your " + broken.kind.id() + " agreement by harming its people.");
        host.nudge(server, state);
    }

    /** A kingdom's citizen hurt a player it had an agreement with: the kingdom broke it. */
    public void citizenHurtPlayer(MinecraftServer server, String kingdom, ServerPlayer player) {
        KingdomState state = host.standing(kingdom);
        if (state == null) return;
        PlayerRelations relations = state.relations().players();
        Agreements.Agreement broken = relations.agreements.breakBy(player.getUUID().toString(), "king", host.day(server));
        if (broken == null) return;
        host.event(server, kingdom, "player_agreement", "Our citizen harmed " + player.getName().getString() + ", breaking " + broken.kind.id()
            + " agreement " + broken.id);
        PlayerContact.tell(player, "[" + kingdom + "] Its people harmed you, breaking your " + broken.kind.id() + " agreement.");
        host.nudge(server, state);
    }

    /** A player who is not a member is breaking one of a kingdom's registered storage containers while it still holds items. */
    public void containerBroken(ServerLevel level, ServerPlayer player, BlockPos pos, BlockEntity blockEntity) {
        if (!(blockEntity instanceof Container container) || container.isEmpty() || player.isSpectator()) return;
        MinecraftServer server = level.getServer();
        for (String id : host.kingdoms().keySet()) {
            KingdomState state = host.standing(id);
            if (state == null || !registeredStorage(state, level, pos) || "member".equals(state.members.get(player.getName().getString()))) continue;
            String block = BuiltInRegistries.BLOCK.getKey(blockEntity.getBlockState().getBlock()).getPath();
            PlayerContact.note(state, player, host.day(server), "stole", "broke stocked " + block + " at " + pos.toShortString());
            host.event(server, id, "theft", player.getName().getString() + " broke a stocked " + block + " at " + pos.toShortString());
            host.nudge(server, state);
        }
    }

    public void forget(ServerPlayer player) {
        String suffix = "|" + player.getUUID();
        lastNoted.keySet().removeIf(key -> key.endsWith(suffix));
    }

    private static boolean registeredStorage(KingdomState state, ServerLevel level, BlockPos pos) {
        if (state.construction == null) return false;
        String dimension = level.dimension().identifier().toString();
        return state.construction.storage().sites.values().stream()
            .anyMatch(site -> site.x == pos.getX() && site.y == pos.getY() && site.z == pos.getZ() && dimension.equals(site.dimension));
    }

    /** Kingdoms whose claim holds the spot or whose loaded citizens stand near it. */
    private Set<String> kingdomsNear(ServerLevel level, LivingEntity victim) {
        Set<String> kingdoms = new LinkedHashSet<>();
        for (String id : host.kingdoms().keySet()) {
            KingdomState state = host.standing(id);
            if (state != null && host.inClaim(state, level, victim.blockPosition())) kingdoms.add(id);
        }
        for (Villager villager : level.getEntitiesOfClass(Villager.class, victim.getBoundingBox().inflate(NEARBY_RADIUS), Villager::isAlive)) {
            String id = host.kingdomOf(villager);
            if (id != null) kingdoms.add(id);
        }
        return kingdoms;
    }

    private void noteLimited(MinecraftServer server, String id, ServerPlayer player, String kind, String detail, long day) {
        String key = id + "|" + kind + "|" + player.getUUID();
        Long last = lastNoted.get(key);
        if (last != null && server.getTickCount() - last < NOTE_INTERVAL_TICKS) return;
        lastNoted.put(key, (long) server.getTickCount());
        KingdomState state = host.standing(id);
        PlayerContact.note(state, player, day, kind, detail);
        host.event(server, id, "player_" + kind, player.getName().getString() + " " + detail + " near our people");
    }
}
