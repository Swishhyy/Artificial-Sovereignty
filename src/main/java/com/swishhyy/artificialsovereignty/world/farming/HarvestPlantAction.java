package com.swishhyy.artificialsovereignty.world.farming;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import java.util.List;
import java.util.Map;

/**
 * harvest_plant: harvests a mature non-crop plant the way a player would, keeping the plant
 * productive. Sweet and glow berries are picked, cocoa and nether wart replanted from their own drops, cane,
 * bamboo and cactus cut above the base, and melons or pumpkins broken off their stems.
 */
public final class HarvestPlantAction implements WorldAction {
    private static final int MAX_COLUMN = 16;
    private static final int BERRY_PICKABLE_AGE = 2;
    private static final int BERRY_AGE_AFTER_PICKING = 1;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        BlockPos pos = GatheringSupport.position(context, args);
        ServerLevel level = context.level();
        if (!GatheringSupport.loaded(level, pos) || !context.mayEdit().test(pos)) return Outcome.FAILURE;
        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();
        if (block instanceof SweetBerryBushBlock) return pickBerries(context, pos, state);
        if (block instanceof CaveVines) return pickGlowBerries(context, pos, state);
        if (block instanceof CocoaBlock) return replantFromDrops(context, pos, state, CocoaBlock.AGE, CocoaBlock.MAX_AGE, Items.COCOA_BEANS);
        if (block instanceof NetherWartBlock) return replantFromDrops(context, pos, state, NetherWartBlock.AGE, NetherWartBlock.MAX_AGE, Items.NETHER_WART);
        if (block instanceof SugarCaneBlock || block instanceof BambooStalkBlock || block instanceof CactusBlock) return cutColumn(context, pos, block);
        if (state.is(Blocks.MELON) || state.is(Blocks.PUMPKIN)) {
            Outcome approach = GatheringSupport.approach(context, pos, GatheringSupport.REACH);
            return approach == Outcome.SUCCESS ? breakPaced(context, pos, state) : approach;
        }
        context.report().accept("harvest_plant does not handle " + state.getBlock().getName().getString() + "; use harvest for field crops.");
        return Outcome.FAILURE;
    }

    private Outcome pickBerries(ActionContext context, BlockPos pos, BlockState state) {
        if (state.getValue(SweetBerryBushBlock.AGE) < BERRY_PICKABLE_AGE) return Outcome.FAILURE;
        Outcome approach = GatheringSupport.approach(context, pos, GatheringSupport.REACH);
        if (approach != Outcome.SUCCESS) return approach;
        ServerLevel level = context.level();
        boolean dropped = Block.dropFromBlockInteractLootTable(level, BuiltInLootTables.HARVEST_SWEET_BERRY_BUSH, pos, state, null,
            context.actor().getMainHandItem(), context.actor(), (ignored, stack) -> GatheringSupport.giveOrDrop(context, List.of(stack)));
        return dropped && level.setBlock(pos, state.setValue(SweetBerryBushBlock.AGE, BERRY_AGE_AFTER_PICKING), Block.UPDATE_CLIENTS)
            ? Outcome.SUCCESS : Outcome.FAILURE;
    }

    /** Vanilla picking: the glow berries drop beside the vine (collect them with collect_items) and the vine keeps growing. */
    private Outcome pickGlowBerries(ActionContext context, BlockPos pos, BlockState state) {
        if (!CaveVines.hasGlowBerries(state)) return Outcome.FAILURE;
        Outcome approach = GatheringSupport.approach(context, pos, GatheringSupport.REACH);
        if (approach != Outcome.SUCCESS) return approach;
        return CaveVines.use(context.actor(), state, context.level(), pos).consumesAction() ? Outcome.SUCCESS : Outcome.FAILURE;
    }

    /** Collects the real drops and keeps one seed item to restart the plant at age zero in place. */
    private Outcome replantFromDrops(ActionContext context, BlockPos pos, BlockState state,
                                     IntegerProperty age, int maxAge, Item seed) {
        if (state.getValue(age) < maxAge) return Outcome.FAILURE;
        Outcome approach = GatheringSupport.approach(context, pos, GatheringSupport.REACH);
        if (approach != Outcome.SUCCESS) return approach;
        ServerLevel level = context.level();
        List<ItemStack> drops = Block.getDrops(state, level, pos, null, context.actor(), context.actor().getMainHandItem());
        var replant = drops.stream().filter(stack -> stack.is(seed) && !stack.isEmpty()).findFirst();
        if (replant.isEmpty() || !level.setBlock(pos, state.setValue(age, 0), Block.UPDATE_ALL)) return Outcome.FAILURE;
        replant.get().shrink(1);
        GatheringSupport.giveOrDrop(context, drops);
        return Outcome.SUCCESS;
    }

    /**
     * Cuts the top segment of a column each step, keeping the bottom block so the plant regrows.
     * The actor works from the base, so tall bamboo is cut without climbing.
     */
    private Outcome cutColumn(ActionContext context, BlockPos pos, Block plant) {
        ServerLevel level = context.level();
        BlockPos base = pos;
        for (int i = 0; i < MAX_COLUMN && level.getBlockState(base.below()).is(plant); i++) base = base.below();
        BlockPos top = base;
        for (int i = 0; i < MAX_COLUMN && level.getBlockState(top.above()).is(plant); i++) top = top.above();
        if (top.equals(base)) return Outcome.FAILURE;
        Outcome approach = GatheringSupport.approach(context, base, GatheringSupport.REACH);
        if (approach != Outcome.SUCCESS) return approach;
        if (!context.mayEdit().test(top)) return Outcome.FAILURE;
        Outcome cut = breakPaced(context, top, level.getBlockState(top));
        if (cut != Outcome.SUCCESS) return cut;
        return top.below().equals(base) ? Outcome.SUCCESS : Outcome.RUNNING;
    }

    /** Breaks a block the actor is already working on once the held tool's breaking time has passed. */
    private Outcome breakPaced(ActionContext context, BlockPos pos, BlockState state) {
        var citizen = context.citizen();
        // Count only attempts made while in reach of this block, so walking time is not mining time.
        if (citizen.breakingBlock == null || citizen.breakingBlock != pos.asLong()) {
            citizen.breakingBlock = pos.asLong();
            citizen.breakingAttempts = 0;
        }
        if (++citizen.breakingAttempts < GatheringSupport.breakAttempts(context, state, pos)) return Outcome.RUNNING;
        citizen.breakingBlock = null;
        if (!GatheringSupport.breakAndCollect(context, pos)) return Outcome.FAILURE;
        return Outcome.SUCCESS;
    }
}
