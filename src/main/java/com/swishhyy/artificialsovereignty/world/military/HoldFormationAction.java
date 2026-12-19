package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.military.Formation;
import com.swishhyy.artificialsovereignty.military.Squad;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import java.util.Map;

/**
 * "hold_formation": every squad member (leader included) takes its slot of the squad's formation around
 * x,y,z (a circle of spacing 2 when the squad has none), facing the given direction, and holds it for a watch,
 * engaging permitted hostiles that come within radius of the point. A defensive ring or line.
 */
public final class HoldFormationAction implements WorldAction {
    private static final int DEFAULT_RADIUS = 8;
    private static final int DEFAULT_WATCH = 60;
    private static final Formation DEFAULT_FORMATION = new Formation(Formation.Shape.CIRCLE.id(), Formation.DEFAULT_SPACING);
    private static final Map<String, Float> FACING_YAW = Map.of("south", 0f, "west", 90f, "north", 180f, "east", -90f);

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        if (!arguments.containsKey("x") || !arguments.containsKey("y") || !arguments.containsKey("z"))
            throw new IllegalArgumentException("hold_formation needs the x,y,z point to hold");
        int radius = GuardAction.bounded(arguments, "radius", DEFAULT_RADIUS, GuardAction.MIN_RADIUS, GuardAction.MAX_RADIUS);
        int watch = GuardAction.bounded(arguments, "watch", DEFAULT_WATCH, GuardAction.MIN_WATCH, GuardAction.MAX_WATCH);
        Float yaw = FACING_YAW.get(arguments.getOrDefault("facing", "north"));
        if (yaw == null) throw new IllegalArgumentException("facing must be north, south, east or west");
        BlockPos point = new BlockPos(Integer.parseInt(arguments.get("x")), Integer.parseInt(arguments.get("y")), Integer.parseInt(arguments.get("z")));
        Station.requireNear(context, point, "the formation point");
        Squad squad = RallyAction.squad(context);
        Formation formation = squad.formation() == null ? DEFAULT_FORMATION : squad.formation();
        int index = squad.members().indexOf(context.citizen().uuid);
        Vec3 slot = Station.slot(Vec3.atBottomCenterOf(point), yaw, formation.slot(index, squad.members().size()));
        return Station.hold(context, BlockPos.containing(slot), Vec3.atCenterOf(point), radius, watch, "Formation member");
    }
}
