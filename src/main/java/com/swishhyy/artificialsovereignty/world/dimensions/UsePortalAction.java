package com.swishhyy.artificialsovereignty.world.dimensions;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import java.util.Map;

/**
 * use_portal: walks into a nearby portal block (nether, end or configured modded portal; not end gateways) and lets vanilla move the actor once its portal
 * cooldown allows. Succeeds when the actor is found in another dimension; never teleports by itself.
 */
public final class UsePortalAction implements WorldAction {
    static final int DEFAULT_RADIUS = 8;
    static final int MAX_RADIUS = 16;
    /** Scheduler steps to wait; covers the 300-tick vanilla cooldown and stays under the runtime's 130-step cap. */
    static final int MAX_STEPS = 100;
    /** Within this distance the actor steps straight into the portal instead of pathfinding. */
    private static final double FINAL_STEP = 2.5;
    private static final int ARRIVAL_SEARCH = 2;
    private static final int STEP_OUT = 2;
    private static final double WALK_SPEED = 0.9;
    private static final String NETHER = "minecraft:the_nether";
    private static final String OVERWORLD = "minecraft:overworld";

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        CitizenState citizen = context.citizen();
        ServerLevel level = context.level();
        String here = Portals.dimension(level);
        if (context.actionTicks() == 1 || citizen.portalDeparture == null) {
            // Nether portals link the overworld and the nether; world-access.json may forbid the far side.
            String destination = here.equals(NETHER) ? OVERWORLD : NETHER;
            if (!com.swishhyy.artificialsovereignty.config.WorldAccessSettings.active().allows(destination))
                return fail(context, "use_portal: this server does not allow kingdoms into " + destination + ".");
            BlockPos portal = locate(context, args);
            if (portal == null) return Outcome.FAILURE;
            citizen.portalDeparture = here;
            citizen.portalBlock = portal.asLong();
            Portals.sighted(context, portal);
        }
        if (!here.equals(citizen.portalDeparture)) return arrived(context, citizen, here);
        BlockPos portal = BlockPos.of(citizen.portalBlock);
        if (context.actionTicks() > MAX_STEPS) return fail(context, "use_portal: vanilla did not move the actor through "
            + portal.toShortString() + " in time.");
        if (!Portals.isPortal(level, portal)) {
            Portals.forget(context, portal);
            return fail(context, "use_portal: the portal at " + portal.toShortString() + " is gone or unloaded.");
        }
        Villager actor = context.actor();
        // Standing in a portal while on cooldown restarts the cooldown, so wait beside it instead.
        if (actor.isOnPortalCooldown()) {
            if (Portals.isPortal(level, actor.blockPosition())) stepOut(actor, level);
            return Outcome.RUNNING;
        }
        if (GatheringSupport.near(context, portal, FINAL_STEP)) {
            actor.getNavigation().stop();
            actor.getMoveControl().setWantedPosition(portal.getX() + .5, portal.getY(), portal.getZ() + .5, WALK_SPEED);
            return Outcome.RUNNING;
        }
        Outcome walk = GatheringSupport.approach(context, portal, FINAL_STEP);
        return walk == Outcome.FAILURE ? fail(context, "use_portal: cannot walk to " + portal.toShortString() + ".") : Outcome.RUNNING;
    }

    /** Explicit x,y,z naming a portal block, else the nearest loaded portal block within the radius. */
    private static BlockPos locate(ActionContext context, Map<String, String> args) {
        ServerLevel level = context.level();
        if (args.containsKey("x") || args.containsKey("y") || args.containsKey("z")) {
            BlockPos pos = GatheringSupport.position(context, args);
            if (!Portals.withinSight(context, pos, "use_portal")) return null;
            if (Portals.isPortal(level, pos)) return pos;
            Portals.forget(context, pos);
            context.report().accept("use_portal: no lit portal at " + pos.toShortString() + ".");
            return null;
        }
        int radius = GatheringSupport.number(args, "radius", DEFAULT_RADIUS, 1, MAX_RADIUS);
        BlockPos found = Portals.nearest(level, context.actor().blockPosition(), radius);
        if (found == null) context.report().accept("use_portal: no lit portal within " + radius + " blocks.");
        return found;
    }

    private static Outcome arrived(ActionContext context, CitizenState citizen, String here) {
        ServerLevel level = context.level();
        BlockPos entry = BlockPos.of(citizen.portalBlock);
        var memory = context.kingdom().portals();
        long day = Portals.day(level);
        memory.entered(citizen.portalDeparture, entry.getX(), entry.getY(), entry.getZ(), here, day);
        BlockPos exit = Portals.nearest(level, context.actor().blockPosition(), ARRIVAL_SEARCH);
        if (exit != null) memory.exited(here, exit.getX(), exit.getY(), exit.getZ(), citizen.portalDeparture, day).kind = Portals.kind(level, exit);
        context.report().accept("Arrived in " + here + " at " + context.actor().blockPosition().toShortString() + ".");
        // Remembered positions and routes belong to the dimension just left; the same coordinates here are another place.
        citizen.targetBlock = null;
        citizen.journey = null;
        clear(citizen);
        return Outcome.SUCCESS;
    }

    /** Walks to the first open spot two blocks away that is not itself portal. */
    private static void stepOut(Villager actor, ServerLevel level) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos spot = actor.blockPosition().relative(direction, STEP_OUT);
            if (GatheringSupport.loaded(level, spot) && !Portals.isPortal(level, spot)
                && actor.getNavigation().moveTo(spot.getX() + .5, spot.getY(), spot.getZ() + .5, WALK_SPEED)) return;
        }
    }

    private static Outcome fail(ActionContext context, String reason) {
        context.report().accept(reason);
        clear(context.citizen());
        return Outcome.FAILURE;
    }

    private static void clear(CitizenState citizen) {
        citizen.portalDeparture = null;
        citizen.portalBlock = null;
    }
}
