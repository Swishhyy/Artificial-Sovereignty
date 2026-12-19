package com.swishhyy.artificialsovereignty.world.mining;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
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
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * mine_tunnel, mine_staircase and branch_mine: dig a planned shape one paced block per step from
 * where the miner stands, under survival tool rules and breaking time, collecting the real drops.
 * Stops before liquids (or walls them off with a carried block), unbreakable blocks, protected
 * blocks and open drops; can light the way with carried torches and take ores exposed in the walls.
 */
public final class ShaftAction implements WorldAction {
    public enum Shape { TUNNEL, STAIRCASE, BRANCH }

    static final int MAX_ATTEMPTS_PER_BLOCK = 60;
    static final int MAX_REFILLS = 8;
    static final int MAX_SEALS = 16;
    static final int MAX_EXTRA_ORES = 32;
    /** Torches go down where the combined light is below this, so mobs cannot spawn in the shaft. */
    static final int DARK_BELOW = 8;
    static final int SCAN_EVERY_SLICES = 4;
    private static final double STAND_RANGE = 1.2;
    private static final double ORE_REACH = 4.5;
    private static final int BOTTOM_MARGIN = 5;
    private static final int DEFAULT_TUNNEL = 16;
    private static final int DEFAULT_DEPTH = 16;
    private static final int DEFAULT_MAIN = 32;
    private static final int DEFAULT_SPACING = 3;
    private static final int DEFAULT_BRANCH = 8;
    private static final int DEFAULT_LIGHT_SPACING = 8;

    private final Shape shape;

    public ShaftAction(Shape shape) {
        this.shape = shape;
    }

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        CitizenState citizen = context.citizen();
        // The game can end an action (attempt limit) without calling us; never resume such a plan.
        if (citizen.mining != null && (citizen.mining.expectedActionTicks != context.actionTicks()
            || !Objects.equals(citizen.mining.actionKey, citizen.currentAction))) citizen.mining = null;
        if (citizen.mining == null) {
            MiningPlan plan = plan(context, args);
            plan.actionKey = citizen.currentAction;
            citizen.mining = plan;
        }
        Outcome result = step(context, citizen.mining);
        if (result != Outcome.RUNNING) citizen.mining = null;
        else citizen.mining.expectedActionTicks = context.actionTicks() + 1;
        return result;
    }

    private MiningPlan plan(ActionContext context, Map<String, String> args) {
        BlockPos feet = context.actor().blockPosition();
        Cell start = new Cell(feet.getX(), feet.getY(), feet.getZ());
        int[] step = direction(context, args);
        int height = GatheringSupport.number(args, "height", 2, 2, 3);
        List<ShaftPlanner.Dig> digs = switch (shape) {
            case TUNNEL -> ShaftPlanner.tunnel(start, step, GatheringSupport.number(args, "length", DEFAULT_TUNNEL, 1, ShaftPlanner.MAX_TUNNEL), height);
            case STAIRCASE -> {
                int depth = GatheringSupport.number(args, "depth", DEFAULT_DEPTH, 1, ShaftPlanner.MAX_STAIRCASE);
                if (feet.getY() - depth - 1 < context.level().getMinY() + BOTTOM_MARGIN)
                    throw new IllegalArgumentException("depth would reach the bottom of the world; use a smaller depth");
                yield ShaftPlanner.staircase(start, step, depth);
            }
            case BRANCH -> ShaftPlanner.branchMine(start, step,
                GatheringSupport.number(args, "length", DEFAULT_MAIN, 1, ShaftPlanner.MAX_TUNNEL),
                GatheringSupport.number(args, "spacing", DEFAULT_SPACING, ShaftPlanner.MIN_SPACING, ShaftPlanner.MAX_SPACING),
                GatheringSupport.number(args, "branch", DEFAULT_BRANCH, 1, ShaftPlanner.MAX_BRANCH), height);
        };
        Item seal = args.containsKey("seal") ? GatheringSupport.item(args.get("seal")) : null;
        if (seal != null && !(seal instanceof BlockItem block
            && block.getBlock().defaultBlockState().isCollisionShapeFullBlock(context.level(), feet)))
            throw new IllegalArgumentException("seal must be a full solid block item such as cobblestone");
        String site = args.get("site");
        if (site != null) checkSite(context, site);
        return new MiningPlan(digs, "true".equals(args.get("light")),
            GatheringSupport.number(args, "light_spacing", DEFAULT_LIGHT_SPACING, 4, 16), "true".equals(args.get("ores")), seal, site);
    }

    private static int[] direction(ActionContext context, Map<String, String> args) {
        if (args.containsKey("direction")) return ShaftPlanner.step(args.get("direction"));
        Direction facing = context.actor().getDirection();
        return new int[] {facing.getStepX(), facing.getStepZ()};
    }

    static ExtractionSites.Site checkSite(ActionContext context, String name) {
        return near(context, name, ExtractionSites.of(context.kingdom()).workable(name));
    }

    /** The site, if the actor stands within its radius in its dimension. */
    static ExtractionSites.Site near(ActionContext context, String name, ExtractionSites.Site site) {
        BlockPos feet = context.actor().blockPosition();
        if (!site.dimension.equals(context.level().dimension().identifier().toString())
            || Math.abs(feet.getX() - site.x) > ExtractionSites.SITE_RADIUS || Math.abs(feet.getZ() - site.z) > ExtractionSites.SITE_RADIUS
            || Math.abs(feet.getY() - site.y) > ExtractionSites.SITE_RADIUS)
            throw new IllegalArgumentException("Travel within " + ExtractionSites.SITE_RADIUS + " blocks of site " + name + " first");
        return site;
    }

    private Outcome step(ActionContext context, MiningPlan plan) {
        ServerLevel level = context.level();
        while (!plan.remaining.isEmpty()) {
            ShaftPlanner.Dig dig = plan.remaining.peek();
            BlockPos target = pos(dig.cell());
            boolean extra = plan.extras.contains(dig.cell());
            if (!GatheringSupport.loaded(level, target)) return stop(context, "reached unloaded terrain at " + target.toShortString());
            if (dig.floor() && MiningHazards.openBelow(level, target)) {
                recordCave(context, target);
                return stop(context, "an open drop or cave lies under " + target.toShortString() + "; stopped at its edge");
            }
            BlockState state = level.getBlockState(target);
            boolean cleared = state.isAir() || (extra && FeatureKind.classify(blockId(state)) != FeatureKind.ORE);
            if (cleared) {
                Outcome after = afterCleared(context, plan, dig);
                if (after != null) return after;
                continue;
            }
            if (plan.brokeCurrent && ++plan.refills > MAX_REFILLS)
                return stop(context, "falling blocks keep refilling " + target.toShortString());
            plan.brokeCurrent = false;
            // An ore found on the way is a bonus: skip it rather than abandon the shaft when it cannot be taken safely.
            if (extra && (!GatheringSupport.near(context, target, ORE_REACH) || MiningHazards.liquidAt(level, target) != null
                || !context.mayEdit().test(target)
                || (state.requiresCorrectToolForDrops() && !context.actor().getMainHandItem().isCorrectToolForDrops(state)))) {
                plan.remaining.poll();
                continue;
            }
            return dig(context, plan, dig, target, state);
        }
        context.report().accept(shapeName() + " finished: dug " + plan.mined + " blocks.");
        return Outcome.SUCCESS;
    }

    private Outcome dig(ActionContext context, MiningPlan plan, ShaftPlanner.Dig dig, BlockPos target, BlockState state) {
        ServerLevel level = context.level();
        if (!context.mayEdit().test(target)) return stop(context, "may not dig at " + target.toShortString());
        BlockPos liquid = MiningHazards.liquidAt(level, target);
        if (liquid != null) return seal(context, plan, liquid);
        if (state.getDestroySpeed(level, target) < 0) return stop(context, "unbreakable " + blockId(state) + " at " + target.toShortString());
        if (level.getBlockEntity(target) != null) return stop(context, "will not break the container or machine at " + target.toShortString());
        ItemStack tool = context.actor().getMainHandItem();
        if (state.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(state))
            return stop(context, blockId(state) + " at " + target.toShortString() + " needs a tool that can harvest it (select_tool block=" + blockId(state) + ")");
        Outcome approach = GatheringSupport.approach(context, pos(dig.stand()), STAND_RANGE);
        if (approach != Outcome.SUCCESS) return approach;
        if (MiningHazards.fallsOnMiner(level, target, context.actor().blockPosition()))
            return stop(context, "a falling block above " + target.toShortString() + " would land on the miner");
        int needed = GatheringSupport.breakAttempts(context, state, target);
        if (needed > MAX_ATTEMPTS_PER_BLOCK) return stop(context, "mining " + blockId(state) + " is too slow with the held tool");
        if (++plan.attempts < needed) return Outcome.RUNNING;
        if (!hasFreeSlot(context.actor().getInventory())) return stop(context, "inventory is full; deliver the haul first");
        String id = blockId(state);
        if (!GatheringSupport.breakAndCollect(context, target)) return stop(context, "could not break " + id + " at " + target.toShortString());
        plan.attempts = 0;
        plan.brokeCurrent = true;
        plan.mined++;
        if (plan.site != null) {
            ExtractionSites.Site site = ExtractionSites.of(context.kingdom()).get(plan.site);
            if (site != null) ExtractionSites.recordMined(site, id, FeatureKind.classify(id) == FeatureKind.ORE, GatheringSupport.day(level));
        }
        // Each block is its own paced unit of work, as in fell_tree; the action-attempt limit applies per block.
        context.citizen().actionTicks = 0;
        return Outcome.RUNNING;
    }

    /** Walls off liquid with a carried block when allowed, else stops. */
    private Outcome seal(ActionContext context, MiningPlan plan, BlockPos liquid) {
        ServerLevel level = context.level();
        String what = MiningHazards.liquidName(level, liquid);
        if (plan.seal == null) return stop(context, what + " at " + liquid.toShortString() + " would flow in (seal=<block item> walls it off)");
        if (plan.seals >= MAX_SEALS) return stop(context, what + " keeps flowing at " + liquid.toShortString());
        if (!context.mayEdit().test(liquid) || !level.getBlockState(liquid).canBeReplaced())
            return stop(context, what + " at " + liquid.toShortString() + " cannot be sealed");
        if (PhysicalInventory.count(context.actor().getInventory(), plan.seal) < 1)
            return stop(context, "no " + BuiltInRegistries.ITEM.getKey(plan.seal).getPath() + " left to seal " + what);
        if (!GatheringSupport.near(context, liquid, ORE_REACH)) return stop(context, what + " at " + liquid.toShortString() + " is out of reach to seal");
        if (!level.setBlock(liquid, ((BlockItem) plan.seal).getBlock().defaultBlockState(), 3))
            return stop(context, "could not seal " + what + " at " + liquid.toShortString());
        PhysicalInventory.take(context.actor().getInventory(), plan.seal, 1);
        plan.seals++;
        return Outcome.RUNNING;
    }

    /** Bookkeeping once a cell is open: exposed ores, torches and sightings. Returns an outcome only to end the step. */
    private Outcome afterCleared(ActionContext context, MiningPlan plan, ShaftPlanner.Dig dig) {
        plan.remaining.poll();
        plan.attempts = 0;
        plan.refills = 0;
        plan.brokeCurrent = false;
        BlockPos cell = pos(dig.cell());
        if (plan.ores) queueExposedOres(context, plan, dig);
        if (!dig.floor()) return null;
        if (++plan.slicesSinceScan >= SCAN_EVERY_SLICES) {
            plan.slicesSinceScan = 0;
            FeatureScanner.scan(context);
        }
        if (!plan.light || ++plan.slicesSinceTorch < plan.lightSpacing) return null;
        ServerLevel level = context.level();
        if (level.getMaxLocalRawBrightness(cell) >= DARK_BELOW) {
            plan.slicesSinceTorch = 0;
            return null;
        }
        if (!level.getBlockState(cell).isAir() || !context.mayEdit().test(cell) || !Blocks.TORCH.defaultBlockState().canSurvive(level, cell))
            return null;
        if (PhysicalInventory.count(context.actor().getInventory(), Items.TORCH) < 1)
            return stop(context, "out of torches to light the shaft");
        if (!level.setBlock(cell, Blocks.TORCH.defaultBlockState(), 3)) return null;
        PhysicalInventory.take(context.actor().getInventory(), Items.TORCH, 1);
        plan.slicesSinceTorch = 0;
        return Outcome.RUNNING;
    }

    private static void queueExposedOres(ActionContext context, MiningPlan plan, ShaftPlanner.Dig dig) {
        ServerLevel level = context.level();
        for (Direction direction : Direction.values()) {
            if (plan.extras.size() >= MAX_EXTRA_ORES) return;
            Cell next = dig.cell().offset(direction.getStepX(), direction.getStepY(), direction.getStepZ());
            BlockPos pos = pos(next);
            if (!GatheringSupport.loaded(level, pos) || FeatureKind.classify(blockId(level.getBlockState(pos))) != FeatureKind.ORE
                || plan.planned(next)) continue;
            plan.extras.add(next);
            plan.remaining.addFirst(new ShaftPlanner.Dig(next, dig.stand(), false));
        }
    }

    private static void recordCave(ActionContext context, BlockPos pos) {
        ServerLevel level = context.level();
        GeographyMemory.of(context.kingdom()).observe(FeatureKind.CAVE, FeatureKind.CAVE.label(), pos.getX(), pos.getY(), pos.getZ(),
            level.dimension().identifier().toString(), GatheringSupport.day(level));
    }

    private Outcome stop(ActionContext context, String reason) {
        context.report().accept(shapeName() + " stopped: " + reason + ".");
        return Outcome.FAILURE;
    }

    private String shapeName() {
        return switch (shape) {
            case TUNNEL -> "mine_tunnel";
            case STAIRCASE -> "mine_staircase";
            case BRANCH -> "branch_mine";
        };
    }

    private static boolean hasFreeSlot(SimpleContainer inventory) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) if (inventory.getItem(slot).isEmpty()) return true;
        return false;
    }

    private static String blockId(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }

    private static BlockPos pos(Cell cell) {
        return new BlockPos(cell.x(), cell.y(), cell.z());
    }
}
