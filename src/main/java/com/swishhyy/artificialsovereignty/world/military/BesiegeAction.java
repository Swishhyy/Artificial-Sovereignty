package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.military.Military;
import com.swishhyy.artificialsovereignty.military.Siege;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.succession.Realm;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.Vec3;
import java.util.Map;

/**
 * "besiege": hold a position inside the claim of a King we declared war on for a watch, engaging permitted
 * hostiles within radius. Each step keeps our siege of that kingdom alive (both Kings see it); a besieger
 * standing on the enemy's seat (claim center) with no defender in sight occupies it. Sieges lapse when no
 * besieger has held for two minutes. Changes no blocks.
 */
public final class BesiegeAction implements WorldAction {
    private static final int DEFAULT_RADIUS = 12;
    private static final int DEFAULT_WATCH = 60;
    /** Within this many blocks of the enemy claim's center a besieger holds the seat. */
    static final int SEAT_RADIUS = 8;

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        if (!arguments.containsKey("x") || !arguments.containsKey("y") || !arguments.containsKey("z"))
            throw new IllegalArgumentException("besiege needs the x,y,z position to hold inside the enemy claim");
        int radius = GuardAction.bounded(arguments, "radius", DEFAULT_RADIUS, GuardAction.MIN_RADIUS, GuardAction.MAX_RADIUS);
        int watch = GuardAction.bounded(arguments, "watch", DEFAULT_WATCH, GuardAction.MIN_WATCH, GuardAction.MAX_WATCH);
        BlockPos spot = new BlockPos(Integer.parseInt(arguments.get("x")), Integer.parseInt(arguments.get("y")), Integer.parseInt(arguments.get("z")));
        String enemy = WarZone.enemyClaim(context, spot, false);
        Station.requireNear(context, spot, "the siege position");
        Villager actor = context.actor();
        if (actor.blockPosition().distSqr(spot) <= Station.TOLERANCE_SQR) hold(context, enemy);
        return Station.hold(context, spot, Vec3.atCenterOf(spot), radius, watch, "Besieger");
    }

    private static void hold(ActionContext context, String enemyId) {
        long now = context.server().overworld().getGameTime();
        Military military = context.kingdom().military();
        military.sieges.entrySet().removeIf(entry -> entry.getValue().lapsed(now) && !entry.getKey().equals(enemyId));
        Siege siege = military.sieges.get(enemyId);
        Realm realm = WarZone.realm();
        if (siege == null || siege.lapsed(now)) {
            siege = Siege.begin(now);
            military.sieges.put(enemyId, siege);
            WarZone.announce(context, enemyId, "lays siege to " + enemyId + "'s claim");
        }
        siege.hold(context.citizen().uuid, now);
        KingdomState enemy = realm.kingdoms().get(enemyId);
        Villager actor = context.actor();
        boolean onSeat = enemy != null && Math.abs(actor.getBlockX() - enemy.centerX) <= SEAT_RADIUS && Math.abs(actor.getBlockZ() - enemy.centerZ) <= SEAT_RADIUS;
        if (!onSeat) return;
        boolean defended = !context.level().getEntitiesOfClass(LivingEntity.class, actor.getBoundingBox().inflate(Engagement.SIGHT_RANGE),
            entity -> entity.isAlive() && enemyId.equals(realm.kingdomOf(entity.getUUID().toString())) && !Captivity.isPrisoner(entity)
                && actor.hasLineOfSight(entity)).isEmpty();
        boolean wasOccupied = siege.occupiedSince >= 0;
        siege.occupy(!defended, now);
        if (!wasOccupied && siege.occupiedSince >= 0) WarZone.announce(context, enemyId, "occupies the seat of " + enemyId);
    }
}
