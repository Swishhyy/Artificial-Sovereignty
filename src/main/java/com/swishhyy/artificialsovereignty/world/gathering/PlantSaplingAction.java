package com.swishhyy.artificialsovereignty.world.gathering;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.AABB;
import java.util.Map;

/** plant_sapling: places one real sapling from inventory where it can survive. */
public final class PlantSaplingAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        Item sapling = GatheringSupport.item(args.get("item"));
        BlockPos pos = GatheringSupport.position(context, args);
        if (!GatheringSupport.loaded(context.level(), pos)) return Outcome.FAILURE;
        // A remembered soil block means "plant on top of it".
        if (!context.level().getBlockState(pos).isAir()) pos = pos.above();
        return plant(context, pos, sapling);
    }

    static Outcome plant(ActionContext context, BlockPos pos, Item sapling) {
        if (!(sapling instanceof BlockItem blockItem) || !blockItem.getBlock().defaultBlockState().is(BlockTags.SAPLINGS))
            throw new IllegalArgumentException("Not a sapling");
        ServerLevel level = context.level();
        if (!GatheringSupport.loaded(level, pos) || !context.mayEdit().test(pos) || !level.getBlockState(pos).isAir()
            || !level.getEntitiesOfClass(LivingEntity.class, new AABB(pos), LivingEntity::isAlive).isEmpty()) return Outcome.FAILURE;
        var state = blockItem.getBlock().defaultBlockState();
        if (!state.canSurvive(level, pos)) {
            context.report().accept("A sapling cannot grow at " + pos.toShortString() + " (needs suitable soil).");
            return Outcome.FAILURE;
        }
        if (PhysicalInventory.count(context.actor().getInventory(), sapling) < 1) {
            context.report().accept("No " + BuiltInRegistries.ITEM.getKey(sapling) + " in inventory to plant.");
            return Outcome.FAILURE;
        }
        Outcome approach = GatheringSupport.approach(context, pos, GatheringSupport.REACH);
        if (approach != Outcome.SUCCESS) return approach;
        if (!level.setBlock(pos, state, 3)) return Outcome.FAILURE;
        PhysicalInventory.take(context.actor().getInventory(), sapling, 1);
        return Outcome.SUCCESS;
    }
}
