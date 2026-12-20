package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import net.minecraft.world.phys.Vec3;
import java.util.Map;

/**
 * "climb": walk to a ladder or vine column (any block of it, x,y,z or remembered) and climb it up to a
 * landing, or with direction=down step in at the top and slide down. Vanilla pathfinding never routes
 * up ladders, so this is the explicit way between floors.
 */
public final class ClimbAction implements WorldAction {
    /** Tallest column considered, so a vine-covered cliff cannot make one climb unbounded. */
    private static final int MAX_COLUMN = 48;
    private static final double START_DISTANCE = 1.2;
    private static final double TOP_DISTANCE = 2.5;
    private static final double WALK_SPEED = 0.9;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        boolean up = switch (arguments.getOrDefault("direction", "up")) {
            case "up" -> true;
            case "down" -> false;
            default -> throw new IllegalArgumentException("direction must be up or down");
        };
        Citizen actor = context.actor();
        if (context.actionTicks() > 1) {
            ClimbTask task = CitizenMotion.task(actor, ClimbTask.class);
            if (task != null) return poll(context, task);
        }
        ServerLevel level = context.level();
        BlockPos rung = GatheringSupport.position(context, arguments);
        if (!GatheringSupport.loaded(level, rung) || !level.getBlockState(rung).is(BlockTags.CLIMBABLE))
            throw new IllegalArgumentException("no ladder or vine at " + rung.toShortString());
        BlockPos bottom = end(level, rung, -1), top = end(level, rung, 1);
        BlockPos start = up ? bottom : top.above();
        if (actor.position().distanceTo(Vec3.atBottomCenterOf(start)) > (up ? START_DISTANCE : TOP_DISTANCE)) {
            if (actor.getNavigation().isDone() && !actor.getNavigation().moveTo(start.getX() + .5, start.getY(), start.getZ() + .5, WALK_SPEED)) {
                context.report().accept("No path to the " + (up ? "foot" : "top") + " of the ladder at " + rung.toShortString());
                return Outcome.FAILURE;
            }
            return Outcome.RUNNING;
        }
        actor.getNavigation().stop();
        CitizenMotion.start(actor, new ClimbTask(bottom, top, up));
        return Outcome.RUNNING;
    }

    private static Outcome poll(ActionContext context, ClimbTask task) {
        return switch (task.status()) {
            case RUNNING -> Outcome.RUNNING;
            case DONE -> {
                CitizenMotion.stop(context.actor());
                yield Outcome.SUCCESS;
            }
            case FAILED -> {
                CitizenMotion.stop(context.actor());
                context.report().accept("Climb stopped: " + task.failure());
                yield Outcome.FAILURE;
            }
        };
    }

    /** Last climbable block of the column in the given vertical direction. */
    private static BlockPos end(ServerLevel level, BlockPos rung, int step) {
        BlockPos end = rung;
        for (int i = 0; i < MAX_COLUMN; i++) {
            BlockPos next = end.above(step);
            if (!GatheringSupport.loaded(level, next) || !level.getBlockState(next).is(BlockTags.CLIMBABLE)) break;
            end = next;
        }
        return end;
    }
}
