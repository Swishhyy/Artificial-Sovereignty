package com.swishhyy.artificialsovereignty.world.mining;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.navigation.FeatureKind;
import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.Cell;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import com.swishhyy.artificialsovereignty.world.navigation.FeatureScanner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * explore_cave: walks a cave in hops. Each hop goes to an open, sky-hidden standing spot the
 * explorer can see through connected air nearby, preferring spots far from where it has been, and
 * records the cave and any exposed ores, hazards and features it sees there.
 */
public final class ExploreCaveAction implements WorldAction {
    static final int HORIZONTAL_VIEW = 10;
    static final int VIEW_BELOW = 6;
    static final int VIEW_ABOVE = 4;
    static final int MAX_OPEN_CELLS = 2500;
    static final int MIN_HOP = 4;
    static final int MAX_HOPS = 32;
    private static final int DEFAULT_HOPS = 8;
    private static final int HOP_TIMEOUT_ATTEMPTS = 30;
    private static final int MAX_FAILED_HOPS = 4;
    private static final double ARRIVAL_RANGE = 1.5;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        CitizenState citizen = context.citizen();
        if (citizen.caveTrip != null && (citizen.caveTrip.expectedActionTicks != context.actionTicks()
            || !Objects.equals(citizen.caveTrip.actionKey, citizen.currentAction))) citizen.caveTrip = null;
        if (citizen.caveTrip == null) {
            citizen.caveTrip = new CaveTrip(cell(context.actor().blockPosition()),
                GatheringSupport.number(args, "hops", DEFAULT_HOPS, 1, MAX_HOPS));
            citizen.caveTrip.actionKey = citizen.currentAction;
        }
        Outcome result = step(context, citizen.caveTrip);
        if (result != Outcome.RUNNING) citizen.caveTrip = null;
        else citizen.caveTrip.expectedActionTicks = context.actionTicks() + 1;
        return result;
    }

    private Outcome step(ActionContext context, CaveTrip trip) {
        if (trip.target == null) {
            trip.target = CaveHops.choose(openSpots(context), trip.visited, MIN_HOP);
            trip.hopAttempts = 0;
            if (trip.target == null) return finish(context, trip, trip.reached == 0
                ? "explore_cave found no open underground space to walk into here" : "explore_cave reached a dead end");
        }
        BlockPos target = pos(trip.target);
        Outcome approach = GatheringSupport.approach(context, target, ARRIVAL_RANGE);
        if (approach == Outcome.RUNNING && ++trip.hopAttempts <= HOP_TIMEOUT_ATTEMPTS) return Outcome.RUNNING;
        trip.visited.add(trip.target);
        trip.target = null;
        // Each hop is its own unit of work; the action-attempt limit applies per hop.
        context.citizen().actionTicks = 0;
        if (approach != Outcome.SUCCESS) {
            if (++trip.failedHops > MAX_FAILED_HOPS) return finish(context, trip, "explore_cave could not reach further spots");
            return Outcome.RUNNING;
        }
        trip.reached++;
        trip.discoveries += FeatureScanner.scan(context);
        ServerLevel level = context.level();
        if (GeographyMemory.of(context.kingdom()).observe(FeatureKind.CAVE, FeatureKind.CAVE.label(), target.getX(), target.getY(),
            target.getZ(), level.dimension().identifier().toString(), GatheringSupport.day(level))) trip.discoveries++;
        if (--trip.hopsLeft > 0) return Outcome.RUNNING;
        return finish(context, trip, "explore_cave finished");
    }

    private static Outcome finish(ActionContext context, CaveTrip trip, String reason) {
        context.report().accept(reason + " at " + context.actor().blockPosition().toShortString() + " after " + trip.reached
            + " hops; " + trip.discoveries + " new features recorded.");
        return trip.reached > 0 ? Outcome.SUCCESS : Outcome.FAILURE;
    }

    /** Standing spots inside the open space connected to the explorer, within its view box, loaded and sky-hidden. */
    private static List<Cell> openSpots(ActionContext context) {
        ServerLevel level = context.level();
        BlockPos origin = context.actor().blockPosition();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        List<Cell> spots = new ArrayList<>();
        queue.add(origin);
        seen.add(origin);
        while (!queue.isEmpty() && seen.size() < MAX_OPEN_CELLS) {
            BlockPos open = queue.poll();
            if (standable(level, open)) spots.add(cell(open));
            for (Direction direction : Direction.values()) {
                BlockPos next = open.relative(direction);
                if (Math.abs(next.getX() - origin.getX()) > HORIZONTAL_VIEW || Math.abs(next.getZ() - origin.getZ()) > HORIZONTAL_VIEW
                    || next.getY() < origin.getY() - VIEW_BELOW || next.getY() > origin.getY() + VIEW_ABOVE
                    || !GatheringSupport.loaded(level, next) || !passable(level, next) || !seen.add(next)) continue;
                queue.add(next);
            }
        }
        return spots;
    }

    private static boolean passable(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).isAir() && level.getFluidState(pos).isEmpty();
    }

    private static boolean standable(ServerLevel level, BlockPos feet) {
        BlockPos below = feet.below(), head = feet.above();
        if (!GatheringSupport.loaded(level, below) || !GatheringSupport.loaded(level, head) || !passable(level, head)) return false;
        if (level.getBlockState(below).getCollisionShape(level, below).isEmpty() || !level.getFluidState(below).isEmpty()) return false;
        if (level.canSeeSky(feet)) return false;
        return !FeatureKind.isDangerous(BuiltInRegistries.BLOCK.getKey(level.getBlockState(below).getBlock()).toString())
            && MiningHazards.liquidAt(level, feet) == null;
    }

    private static Cell cell(BlockPos pos) {
        return new Cell(pos.getX(), pos.getY(), pos.getZ());
    }

    private static BlockPos pos(Cell cell) {
        return new BlockPos(cell.x(), cell.y(), cell.z());
    }
}
