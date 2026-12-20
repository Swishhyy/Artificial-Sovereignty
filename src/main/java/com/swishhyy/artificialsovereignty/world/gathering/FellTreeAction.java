package com.swishhyy.artificialsovereignty.world.gathering;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.mining.SiteWork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

/**
 * fell_tree: stands at the base of a natural tree and fells its connected logs one per paced
 * step, farthest first, collecting the real drops. Optionally replants a matching sapling.
 */
public final class FellTreeAction implements WorldAction {
    static final int MAX_LOGS = 64;
    static final int MAX_SPREAD = 8;
    static final int MAX_HEIGHT = 32;
    static final int MAX_ATTEMPTS_PER_LOG = 60;
    /** Logs inspected for attached leaves; wider than MAX_LOGS so tall bare trunks are still recognised. */
    static final int FOLIAGE_SCAN_LOGS = 256;
    /** Vanilla leaves decay beyond distance 6 from a log, so a tree's own leaves lie within this many steps. */
    static final int LEAF_DEPTH = 6;
    static final int MAX_LEAVES = 128;
    private static final int DEFAULT_SEARCH_RADIUS = 8;
    private static final int MAX_SEARCH_RADIUS = 16;
    private static final int SEARCH_HEIGHT = 4;
    /** Nearby logs considered per attempt, nearest first. */
    private static final int MAX_CANDIDATES = 96;
    /** Distinct trees or fallen logs tried per attempt before giving up. */
    private static final int MAX_TREES_TRIED = 6;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        CitizenState citizen = context.citizen();
        // The game can end an action (attempt limit) without calling us; never resume such a plan.
        if (citizen.felling != null && (citizen.felling.expectedActionTicks != context.actionTicks()
            || !java.util.Objects.equals(citizen.felling.actionKey, citizen.currentAction))) citizen.felling = null;
        if (citizen.felling == null) {
            FellingPlan plan = plan(context, args);
            if (plan == null) return Outcome.FAILURE;
            plan.actionKey = citizen.currentAction;
            citizen.felling = plan;
        }
        Outcome result = step(context, citizen.felling, "true".equals(args.get("replant")));
        if (result != Outcome.RUNNING) citizen.felling = null;
        else citizen.felling.expectedActionTicks = context.actionTicks() + 1;
        return result;
    }

    private FellingPlan plan(ActionContext context, Map<String, String> args) {
        String site = args.get("site");
        if (site != null) SiteWork.check(context, site);
        BlockPos chosen = chosenLog(context, args);
        if (chosen != null) return planAt(context, args, chosen, site);
        // No log named: try the nearest logs in turn, so a fallen log or a log in someone else's claim
        // beside a real tree does not fail the action every time.
        int radius = GatheringSupport.number(args, "radius", DEFAULT_SEARCH_RADIUS, 1, MAX_SEARCH_RADIUS);
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        int tried = 0;
        for (BlockPos candidate : nearbyLogs(context, radius)) {
            // Logs touching one already seen belong to the same tree or fallen log, which fails the same way.
            boolean sameTree = BlockPos.betweenClosedStream(candidate.offset(-1, -1, -1), candidate.offset(1, 1, 1)).anyMatch(seen::contains);
            seen.add(candidate);
            if (sameTree) continue;
            FellingPlan plan = planAt(context, args, candidate, site);
            if (plan != null && unreachable(context.citizen(), plan.base)) continue;
            if (plan != null) return plan;
            if (++tried >= MAX_TREES_TRIED) break;
        }
        var skipped = context.citizen().unreachableTrees;
        context.report().accept("fell_tree found no tree it may fell within " + radius + " blocks (fallen logs and logs without natural leaves are skipped"
            + (skipped == null || skipped.isEmpty() ? "" : ", as are " + skipped.size() + " trees it found no path to")
            + "); move closer to a standing tree or raise radius up to " + MAX_SEARCH_RADIUS + ".");
        if (skipped != null) skipped.clear(); // the land may have changed by the next try
        return null;
    }

    private FellingPlan planAt(ActionContext context, Map<String, String> args, BlockPos start, String site) {
        ServerLevel level = context.level();
        if (!GatheringSupport.loaded(level, start) || !level.getBlockState(start).is(BlockTags.LOGS)) {
            context.report().accept("fell_tree found no log to fell.");
            return null;
        }
        Block log = level.getBlockState(start).getBlock();
        BlockPos base = start;
        for (int i = 0; i < MAX_HEIGHT && isLog(level, base.below(), log); i++) base = base.below();
        BlockPos origin = base;
        java.util.function.Predicate<Cell> permittedLog = c -> isLog(level, pos(c), log) && context.mayEdit().test(pos(c));
        List<Cell> order = TreeScan.fellingOrder(cell(origin), permittedLog, MAX_LOGS, MAX_SPREAD, MAX_HEIGHT);
        if (order.isEmpty() || !order.getLast().equals(cell(origin))) {
            context.report().accept("fell_tree may not fell the tree at " + origin.toShortString() + ".");
            return null;
        }
        List<Cell> structure = TreeScan.fellingOrder(cell(origin), permittedLog, FOLIAGE_SCAN_LOGS, MAX_SPREAD, MAX_HEIGHT);
        if (!TreeScan.touchesFoliage(structure, c -> naturalFoliage(level, pos(c)))) {
            context.report().accept("Logs at " + origin.toShortString() + " have no natural leaves; not felled as a tree.");
            return null;
        }
        Deque<BlockPos> remaining = new ArrayDeque<>();
        for (Cell c : order) remaining.add(pos(c));
        Deque<BlockPos> leaves = new ArrayDeque<>();
        if ("true".equals(args.get("clear_leaves")))
            for (Cell c : TreeScan.foliage(order, c -> naturalFoliage(level, pos(c)) && context.mayEdit().test(pos(c)), LEAF_DEPTH, MAX_LEAVES))
                leaves.add(pos(c));
        return new FellingPlan(origin, log, remaining, leaves, site);
    }

    private Outcome step(ActionContext context, FellingPlan plan, boolean replant) {
        Outcome approach = GatheringSupport.approach(context, plan.base, GatheringSupport.REACH);
        if (approach == Outcome.FAILURE) rememberUnreachable(context.citizen(), plan.base);
        if (approach != Outcome.SUCCESS) return approach;
        ServerLevel level = context.level();
        while (!plan.remaining.isEmpty() && !isLog(level, plan.remaining.peek(), plan.log)) {
            plan.remaining.poll();
            plan.attemptsOnCurrent = 0;
        }
        if (plan.remaining.isEmpty()) return finishLeaves(context, plan, replant);
        BlockPos target = plan.remaining.peek();
        if (!GatheringSupport.loaded(level, target) || !context.mayEdit().test(target)) {
            context.report().accept("The tree's log at " + target.toShortString() + " is not loaded or outside the land you may change.");
            return Outcome.FAILURE;
        }
        BlockState state = level.getBlockState(target);
        int needed = GatheringSupport.breakAttempts(context, state, target);
        if (needed > MAX_ATTEMPTS_PER_LOG) {
            context.report().accept("Felling " + BuiltInRegistries.BLOCK.getKey(plan.log) + " is too slow with the held tool.");
            return Outcome.FAILURE;
        }
        if (++plan.attemptsOnCurrent < needed) return Outcome.RUNNING;
        if (!GatheringSupport.breakAndCollect(context, target)) {
            context.report().accept("Could not break the log at " + target.toShortString() + ".");
            return Outcome.FAILURE;
        }
        if (plan.site != null) SiteWork.record(context, plan.site, BuiltInRegistries.BLOCK.getKey(plan.log).toString());
        plan.remaining.poll();
        plan.attemptsOnCurrent = 0;
        // Each log is its own paced unit of work, as in build; the action-attempt limit applies per log.
        context.citizen().actionTicks = 0;
        return Outcome.RUNNING;
    }

    /** Breaks the remembered natural leaves one paced block per step, then replants if asked. */
    private Outcome finishLeaves(ActionContext context, FellingPlan plan, boolean replant) {
        ServerLevel level = context.level();
        while (!plan.leaves.isEmpty() && !naturalFoliage(level, plan.leaves.peek())) {
            plan.leaves.poll();
            plan.attemptsOnCurrent = 0;
        }
        if (plan.leaves.isEmpty()) return replant ? replant(context, plan) : Outcome.SUCCESS;
        BlockPos leaf = plan.leaves.peek();
        // The logs are already taken: a leaf it may not or should not break (one it stands on) is left, not a failure.
        if (context.mayEdit().test(leaf)) {
            if (++plan.attemptsOnCurrent < GatheringSupport.breakAttempts(context, level.getBlockState(leaf), leaf)) return Outcome.RUNNING;
            GatheringSupport.breakAndCollect(context, leaf);
        }
        plan.leaves.poll();
        plan.attemptsOnCurrent = 0;
        context.citizen().actionTicks = 0;
        return Outcome.RUNNING;
    }

    private Outcome replant(ActionContext context, FellingPlan plan) {
        Identifier logId = BuiltInRegistries.BLOCK.getKey(plan.log);
        String sapling = SaplingNames.forLog(logId.getPath());
        Item item = sapling == null ? Items.AIR
            : BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(logId.getNamespace(), sapling));
        // The logs are already collected; a tree with no sapling to replant is still felled.
        if (item == Items.AIR) {
            context.report().accept("Felled the tree; no sapling is known for " + logId + ", so nothing was replanted.");
            return Outcome.SUCCESS;
        }
        if (com.swishhyy.artificialsovereignty.economy.PhysicalInventory.count(context.actor().getInventory(), item) < 1) {
            context.report().accept("Felled the tree; no " + BuiltInRegistries.ITEM.getKey(item) + " carried, so nothing was replanted.");
            return Outcome.SUCCESS;
        }
        if (!context.mayEdit().test(plan.base)) {
            context.report().accept("Felled the tree; its spot is outside the land you may plant, so nothing was replanted.");
            return Outcome.SUCCESS;
        }
        return PlantSaplingAction.plant(context, plan.base, item);
    }

    /** Explicit x,y,z must be a log; otherwise the remembered block if it is a log, else the nearest log. */
    /** An explicit x,y,z, or a remembered position holding a log; null to search nearby. */
    private static BlockPos chosenLog(ActionContext context, Map<String, String> args) {
        boolean explicit = args.containsKey("x") && args.containsKey("y") && args.containsKey("z");
        if (explicit || context.citizen().targetBlock != null) {
            BlockPos candidate = GatheringSupport.position(context, args);
            if (explicit || (GatheringSupport.loaded(context.level(), candidate)
                && context.level().getBlockState(candidate).is(BlockTags.LOGS))) return candidate;
        }
        return null;
    }

    /** Logs within the search box, nearest first, at most {@link #MAX_CANDIDATES}. */
    private static List<BlockPos> nearbyLogs(ActionContext context, int radius) {
        ServerLevel level = context.level();
        BlockPos center = context.actor().blockPosition();
        List<BlockPos> logs = new ArrayList<>();
        for (BlockPos probe : BlockPos.betweenClosed(center.offset(-radius, -SEARCH_HEIGHT, -radius),
                center.offset(radius, SEARCH_HEIGHT, radius)))
            if (GatheringSupport.loaded(level, probe) && level.getBlockState(probe).is(BlockTags.LOGS) && context.mayEdit().test(probe))
                logs.add(probe.immutable());
        logs.sort(java.util.Comparator.comparingDouble(pos -> context.actor().distanceToSqr(pos.getX(), pos.getY(), pos.getZ())));
        return logs.size() > MAX_CANDIDATES ? logs.subList(0, MAX_CANDIDATES) : logs;
    }

    /** Trees remembered as out of reach; a short list, so the citizen tries the next tree instead of the same one forever. */
    private static final int MAX_UNREACHABLE = 16;

    private static boolean unreachable(CitizenState citizen, BlockPos base) {
        return citizen.unreachableTrees != null && citizen.unreachableTrees.contains(base.asLong());
    }

    private static void rememberUnreachable(CitizenState citizen, BlockPos base) {
        if (citizen.unreachableTrees == null || citizen.unreachableTrees.size() >= MAX_UNREACHABLE) citizen.unreachableTrees = new java.util.HashSet<>();
        citizen.unreachableTrees.add(base.asLong());
    }

    private static boolean isLog(ServerLevel level, BlockPos pos, Block log) {
        return GatheringSupport.loaded(level, pos) && level.getBlockState(pos).is(log);
    }

    private static boolean naturalFoliage(ServerLevel level, BlockPos pos) {
        if (!GatheringSupport.loaded(level, pos)) return false;
        BlockState state = level.getBlockState(pos);
        if (state.is(BlockTags.WART_BLOCKS)) return true;
        return state.is(BlockTags.LEAVES) && state.hasProperty(LeavesBlock.PERSISTENT) && !state.getValue(LeavesBlock.PERSISTENT);
    }

    private static Cell cell(BlockPos pos) {
        return new Cell(pos.getX(), pos.getY(), pos.getZ());
    }

    private static BlockPos pos(Cell cell) {
        return new BlockPos(cell.x(), cell.y(), cell.z());
    }
}
