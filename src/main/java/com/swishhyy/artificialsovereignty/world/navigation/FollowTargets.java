package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import java.util.UUID;

/**
 * Resolves who a citizen follows or escorts: its own King, a citizen of its own kingdom, or a player
 * by name. Only loaded, living entities in the same dimension and within reach are ever returned;
 * nobody is tracked beyond that.
 */
final class FollowTargets {
    /** Farthest a followed entity may be and still be kept in view. */
    static final double REACH = 48;

    private FollowTargets() {}

    /** The target entity, or null when it is not loaded, dead, elsewhere or out of reach. */
    static Entity resolve(ActionContext context, String target) {
        if (target == null || target.isBlank()) throw new IllegalArgumentException("target must be king, citizen:<uuid> or player:<name>");
        Entity entity;
        if (target.equals("king")) entity = context.king();
        else if (target.startsWith("citizen:")) entity = citizen(context, target.substring("citizen:".length()));
        else if (target.startsWith("player:")) {
            ServerPlayer player = context.server().getPlayerList().getPlayerByName(target.substring("player:".length()));
            entity = player == null || player.isSpectator() ? null : player;
        } else throw new IllegalArgumentException("target must be king, citizen:<uuid> or player:<name>");
        if (entity == null || entity == context.actor() || !entity.isAlive() || entity.level() != context.level()
            || context.actor().distanceTo(entity) > REACH) return null;
        return entity;
    }

    private static Entity citizen(ActionContext context, String uuid) {
        if (context.kingdom().workers.stream().noneMatch(c -> c.uuid.equals(uuid)))
            throw new IllegalArgumentException("citizen " + uuid + " is not in your kingdom");
        return context.level().getEntity(UUID.fromString(uuid));
    }
}
