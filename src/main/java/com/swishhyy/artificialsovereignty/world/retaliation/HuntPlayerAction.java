package com.swishhyy.artificialsovereignty.world.retaliation;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.server.level.ServerPlayer;
import java.util.Map;

/**
 * hunt_player: player=Name. Closes in on a player the hunter can see (within 48 blocks), or walks to where the
 * kingdom's people last saw them in the past ten minutes (within 64 blocks); there is no tracking beyond that.
 * Succeeds within 2.5 blocks, so a following attack, entomb or arrest state can act. Not a retaliation by itself.
 */
public final class HuntPlayerAction implements WorldAction {
    static final double SIGHT = 48;
    static final double TRAIL = 64;
    static final double CAUGHT = 2.5;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        ServerPlayer player = Retaliation.target(context, args, "hunt_player", false);
        if (player == null) return Outcome.FAILURE;
        var actor = context.actor();
        if (actor.distanceTo(player) <= SIGHT && actor.hasLineOfSight(player)) {
            Retaliation.saw(context, player);
            if (actor.distanceTo(player) <= CAUGHT) return Outcome.SUCCESS;
            return actor.getNavigation().moveTo(player, 1.0) ? Outcome.RUNNING : Outcome.FAILURE;
        }
        var sighting = Retaliation.log(context.kingdom()).fresh(player.getStringUUID(), context.server().overworld().getGameTime());
        if (sighting == null || !sighting.dimension.equals(context.level().dimension().identifier().toString())) {
            context.report().accept("hunt_player: nobody has seen " + player.getName().getString() + " recently; find them first.");
            return Outcome.FAILURE;
        }
        double distance = Math.sqrt(actor.distanceToSqr(sighting.x + 0.5, sighting.y, sighting.z + 0.5));
        if (distance > TRAIL) {
            context.report().accept("hunt_player: the last sighting is " + (int) distance + " blocks away; travel nearer first.");
            return Outcome.FAILURE;
        }
        if (distance <= CAUGHT) {
            context.report().accept("hunt_player: lost " + player.getName().getString() + "'s trail at the last sighting.");
            return Outcome.FAILURE;
        }
        return actor.getNavigation().moveTo(sighting.x + 0.5, sighting.y, sighting.z + 0.5, 1.0) ? Outcome.RUNNING : Outcome.FAILURE;
    }
}
