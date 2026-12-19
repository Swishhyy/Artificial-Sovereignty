package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.military.Sighting;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.succession.Realm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import java.util.Map;
import java.util.TreeMap;

/**
 * "scout": count what the scout can see from where it stands (line of sight, within radius): people of each
 * other kingdom and how many of them are armed, players and monsters. The report goes to the military
 * observation's intel list; positions are only the scout's own.
 */
public final class ScoutAction implements WorldAction {
    private static final int MIN_RADIUS = 8;
    private static final int MAX_RADIUS = (int) Engagement.SIGHT_RANGE;
    private static final int DEFAULT_RADIUS = 16;

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        int radius = GuardAction.bounded(arguments, "radius", DEFAULT_RADIUS, MIN_RADIUS, MAX_RADIUS);
        Villager actor = context.actor();
        Realm realm = WarZone.realm();
        Map<String, int[]> foreign = new TreeMap<>();
        int players = 0;
        int monsters = 0;
        for (LivingEntity seen : context.level().getEntitiesOfClass(LivingEntity.class, actor.getBoundingBox().inflate(radius),
                entity -> entity != actor && entity.isAlive() && actor.distanceTo(entity) <= radius && actor.hasLineOfSight(entity))) {
            if (seen instanceof Player player) {
                if (!player.isSpectator()) players++;
                continue;
            }
            if (seen instanceof Enemy) {
                monsters++;
                continue;
            }
            String kingdom = realm.kingdomOf(seen.getUUID().toString());
            if (kingdom == null || kingdom.equals(context.kingId())) continue;
            int[] counts = foreign.computeIfAbsent(kingdom, unused -> new int[2]);
            counts[0]++;
            if (!seen.getMainHandItem().isEmpty()) counts[1]++;
        }
        StringBuilder summary = new StringBuilder();
        foreign.forEach((kingdom, counts) -> summary.append(kingdom).append(' ').append(counts[0]).append(" (").append(counts[1]).append(" armed), "));
        summary.append(players).append(" player(s), ").append(monsters).append(" monster(s)");
        long day = context.server().overworld().getGameTime() / 24000L;
        context.kingdom().military().report(new Sighting(day, context.citizen().uuid, actor.getBlockX(), actor.getBlockZ(),
            context.level().dimension().identifier().toString(), summary.toString()));
        return Outcome.SUCCESS;
    }
}
