package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.construction.SiteMining;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import com.swishhyy.artificialsovereignty.world.gathering.SelectToolAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * When no path leads on, a citizen works its way like a player: digs through what blocks it, digs down to a goal
 * below, pillars up to a goal above, or bridges a gap. Mining takes survival time with real tools and drops; placing
 * uses carried blocks and needs the server's navigation building. It works on the kingdom's own and unclaimed land, and
 * only natural ground is dug: walls and floors someone built are never tunnelled through on the way.
 */
public final class Pathmaker {
    /** Goals within this many blocks sideways are reached straight up (pillar) or straight down (dig). */
    /** Within this many blocks the body steps toward a blocker itself. */
    private static final int NEAR_GOAL = 16;
    private static final int OVERHEAD = 2;
    /** A gap is bridged only when stepping in would drop farther than a body may safely fall. */
    private static final int GAP_DEPTH = 4;

    private Pathmaker() {}

    /**
     * Starts walking toward pos when a path gets it somewhere: all the way, or at least partway. False when the only
     * path ends where the body already stands (a wall or cliff between them), so the caller can work its way on.
     */
    public static boolean walk(Citizen actor, BlockPos pos, double speed) {
        var path = actor.getNavigation().createPath(pos, 0);
        if (path == null) return false;
        if (!path.canReach() && path.getEndNode() != null && path.getEndNode().asBlockPos().distManhattan(actor.blockPosition()) <= 1) return false;
        return actor.getNavigation().moveTo(path, speed);
    }

    /** True while a climb started here is under way; the walk waits for it instead of planning a path. */
    public static boolean climbing(ActionContext context) {
        PillarTask task = CitizenMotion.task(context.actor(), PillarTask.class);
        if (task == null) return false;
        if (task.status() == MotionTask.Status.RUNNING) return true;
        if (task.status() == MotionTask.Status.FAILED) context.report().accept("Climb stopped: " + task.failure());
        CitizenMotion.stop(context.actor());
        return false;
    }

    /** One step of working the way toward goal: RUNNING when it dug, placed or began a climb; null when nothing applies. */
    public static Outcome step(ActionContext given, BlockPos goal) {
        ActionContext context = given.passing();
        Citizen actor = context.actor();
        if (!actor.onGround() || actor.getVehicle() != null) return null;
        ServerLevel level = context.level();
        BlockPos feet = actor.blockPosition();
        int dx = goal.getX() - feet.getX(), dy = goal.getY() - feet.getY(), dz = goal.getZ() - feet.getZ();
        boolean overhead = Math.abs(dx) <= OVERHEAD && Math.abs(dz) <= OVERHEAD;
        if (overhead && dy < -1) return dig(context, feet.below());
        if (overhead && dy > 1) return pillar(context, dy);
        if (dx == 0 && dz == 0) return null;
        Direction way = Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
        BlockPos ahead = feet.relative(way);
        // Like a player, dig the first blocker within arm's reach rather than walking up to touch it.
        for (int reach = 1; reach < GatheringSupport.REACH; reach++) {
            BlockPos at = feet.relative(way, reach);
            if (!open(level, at.above())) return dig(context, at.above());
            if (!open(level, at)) return dig(context, at);
            if (open(level, at.below())) break;
        }
        // Open floor ahead: a step nearer, so the next blocker is within reach to dig. Vanilla pathing refuses a
        // one-block path, so the body steps there directly; for far goals the normal walkers take whole strides instead.
        if (!open(level, ahead.below())) {
            if (Math.abs(dx) + Math.abs(dz) > NEAR_GOAL) return null;
            actor.getNavigation().stop();
            actor.getMoveControl().setWantedPosition(ahead.getX() + .5, ahead.getY(), ahead.getZ() + .5, 1.0);
            return Outcome.RUNNING;
        }
        if (dy < -1) return null; // the goal is below: bridging out at this height leads nowhere
        for (int depth = 1; depth <= GAP_DEPTH; depth++)
            if (!open(level, ahead.below(depth)) || !level.getFluidState(ahead.below(depth)).isEmpty()) return null;
        return bridge(context, ahead.below());
    }

    private static boolean open(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static Outcome dig(ActionContext context, BlockPos pos) {
        ServerLevel level = context.level();
        // Sand or gravel above would fall into the hole and onto the digger.
        BlockState state = level.getBlockState(pos);
        String name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        String refusal = !natural(state) ? name + " was placed by someone, so it is not dug through"
            : level.getBlockState(pos.above()).getBlock() instanceof FallingBlock ? "sand or gravel above it would fall"
            : !SiteMining.mineable(context, pos) ? "the kingdom may not dig there (outside its claim or protected)" : null;
        if (refusal != null) {
            context.report().accept("Way blocked by " + name + " at " + pos.toShortString() + ": " + refusal + ".");
            return null;
        }
        SelectToolAction.equipBest(context, state);
        return SiteMining.step(context, pos) == Outcome.FAILURE ? null : Outcome.RUNNING;
    }

    /** Stone, deepslate, netherrack, dirt, sand, gravel, clay, terracotta, end stone, ores, snow and unplaced leaves, as the world made them. */
    static boolean natural(BlockState state) {
        return state.is(BlockTags.SCULK_REPLACEABLE) || state.is(BlockTags.ORES) || state.is(BlockTags.SNOW)
            || state.is(BlockTags.BADLANDS_TERRACOTTA) || state.is(BlockTags.NYLIUM)
            || state.is(BlockTags.LEAVES) && !state.getValueOrElse(BlockStateProperties.PERSISTENT, false);
    }

    private static Outcome pillar(ActionContext context, int rise) {
        if (!NavigationSettings.active().allowBuilding()) return null;
        Citizen actor = context.actor();
        int height = Math.min(rise, NavigationSettings.active().maxScaffoldHeight());
        if (!open(context.level(), actor.blockPosition().above(2))) return null;
        var item = TemporaryBlocks.carried(actor, height);
        if (item == null) {
            context.report().accept("Climbing " + height + " blocks needs that many carried full blocks (dirt, cobblestone...).");
            return null;
        }
        actor.getNavigation().stop();
        CitizenMotion.start(actor, new PillarTask(actor.blockPosition(), height, item, context.mayEdit(), NavigationRecord.of(context.citizen())));
        return Outcome.RUNNING;
    }

    private static Outcome bridge(ActionContext context, BlockPos floor) {
        if (!NavigationSettings.active().allowBuilding()) return null;
        var item = TemporaryBlocks.carried(context.actor(), 1);
        if (item == null) return null;
        String refusal = TemporaryBlocks.place(context.level(), context.actor(), context.mayEdit(), NavigationRecord.of(context.citizen()), item, floor);
        if (refusal == null) return Outcome.RUNNING;
        context.report().accept("Bridge stopped: " + refusal);
        return null;
    }
}
