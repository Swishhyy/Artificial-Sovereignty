package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.navigation.Point;
import com.swishhyy.artificialsovereignty.navigation.WaypointPlanner;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Enemy;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import java.util.Comparator;
import java.util.Map;

/** "retreat": move away from the nearest hostile creature, toward home when home lies away from it. */
public final class RetreatAction implements WorldAction {
    public static final int MIN_RADIUS = 4;
    public static final int MAX_RADIUS = 32;
    private static final int DEFAULT_RADIUS = 16;
    private static final int HOME_RANGE = 48;
    private static final int FLEE_HORIZONTAL = 16;
    private static final int FLEE_VERTICAL = 7;
    private static final int TIMEOUT_ATTEMPTS = 60;
    private static final double RUN_SPEED = 1.0;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        int radius = arguments.containsKey("radius") ? Integer.parseInt(arguments.get("radius")) : DEFAULT_RADIUS;
        if (radius < MIN_RADIUS || radius > MAX_RADIUS) throw new IllegalArgumentException("radius must be " + MIN_RADIUS + "-" + MAX_RADIUS);
        Citizen actor = context.actor();
        LivingEntity threat = context.level().getEntitiesOfClass(LivingEntity.class, actor.getBoundingBox().inflate(radius),
                e -> e != actor && e.isAlive() && (e instanceof Enemy || context.mayAttack().test(e)))
            .stream().filter(e -> actor.distanceTo(e) <= radius).min(Comparator.comparingDouble(actor::distanceToSqr)).orElse(null);
        if (threat == null) {
            actor.getNavigation().stop();
            return Outcome.SUCCESS;
        }
        BlockPos home = home(context);
        if (home != null && actor.blockPosition().closerThan(home, WaypointDriver.ARRIVAL_DISTANCE)) return Outcome.SUCCESS;
        if (context.actionTicks() > TIMEOUT_ATTEMPTS) {
            context.report().accept("Could not get away from " + threat.getName().getString() + " near " + actor.blockPosition().toShortString());
            return Outcome.FAILURE;
        }
        // A path left over from the previous action may lead toward the threat; replace it on the first attempt.
        if (context.actionTicks() > 1 && !actor.getNavigation().isDone()) return Outcome.RUNNING;
        boolean homeIsAway = home != null && WaypointPlanner.leadsAway(Terrain.column(actor.blockPosition()),
            Terrain.column(threat.blockPosition()), Terrain.column(home));
        BlockPos refuge = homeIsAway ? home : awayFrom(context, threat);
        if (refuge == null || !actor.getNavigation().moveTo(refuge.getX() + .5, refuge.getY(), refuge.getZ() + .5, RUN_SPEED))
            context.report().accept("No safe retreat found from " + threat.getName().getString());
        return Outcome.RUNNING;
    }

    /** The bed, or else the claim center, if loaded, safe and in range. */
    private static BlockPos home(ActionContext context) {
        ServerLevel level = context.level();
        var citizen = context.citizen();
        var kingdom = context.kingdom();
        BlockPos home = null;
        if (citizen.bed != null && Terrain.dimension(level).equals(citizen.bedDimension)) home = BlockPos.of(Long.parseLong(citizen.bed));
        else if (kingdom.claimEstablished && Terrain.dimension(level).equals(kingdom.kingDimension))
            home = Terrain.surface(level, new Point(kingdom.centerX, kingdom.centerZ));
        Point actor = Terrain.column(context.actor().blockPosition());
        if (home == null || !Terrain.active(level, Terrain.column(home)) || actor.distanceTo(Terrain.column(home)) > HOME_RANGE
            || Terrain.hazard(level, home) != null) return null;
        return home;
    }

    private static BlockPos awayFrom(ActionContext context, LivingEntity threat) {
        var target = DefaultRandomPos.getPosAway(context.actor(), FLEE_HORIZONTAL, FLEE_VERTICAL, threat.position());
        if (target == null) return null;
        BlockPos pos = BlockPos.containing(target);
        return Terrain.active(context.level(), Terrain.column(pos)) && Terrain.hazard(context.level(), pos) == null ? pos : null;
    }
}
