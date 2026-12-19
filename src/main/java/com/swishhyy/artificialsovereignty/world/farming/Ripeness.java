package com.swishhyy.artificialsovereignty.world.farming;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Whether a plant can be harvested now, and whether farmland is watered, read from the real block
 * states the way vanilla grows them. Callers check the position is loaded first.
 */
public final class Ripeness {
    /** Vanilla farmland stays moist with water up to this far sideways, on its level or one above. */
    static final int HYDRATION_RANGE = 4;
    private static final int BERRY_PICKABLE_AGE = 2;

    private Ripeness() {}

    /** Any crop, bush, stem, fruit, mushroom, vine or growing column the kingdom might farm. */
    public static boolean plant(BlockState state) {
        Block block = state.getBlock();
        return block instanceof CropBlock || block instanceof StemBlock || block instanceof AttachedStemBlock
            || block instanceof CocoaBlock || block instanceof NetherWartBlock || block instanceof SweetBerryBushBlock
            || block instanceof SugarCaneBlock || block instanceof CactusBlock || block instanceof BambooStalkBlock
            || block instanceof MushroomBlock || block instanceof CaveVines || state.is(Blocks.MELON) || state.is(Blocks.PUMPKIN)
            || age(state) != null;
    }

    /** Whether the plant at {@code pos} yields a harvest now (the primitive to use differs by plant). */
    public static boolean mature(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();
        if (block instanceof CropBlock crop) return crop.isMaxAge(state);
        if (block instanceof SweetBerryBushBlock) return state.getValue(SweetBerryBushBlock.AGE) >= BERRY_PICKABLE_AGE;
        if (block instanceof CaveVines) return CaveVines.hasGlowBerries(state);
        if (block instanceof CocoaBlock) return state.getValue(CocoaBlock.AGE) == CocoaBlock.MAX_AGE;
        if (block instanceof NetherWartBlock) return state.getValue(NetherWartBlock.AGE) == NetherWartBlock.MAX_AGE;
        if (block instanceof SugarCaneBlock || block instanceof CactusBlock || block instanceof BambooStalkBlock)
            return level.getBlockState(pos.above()).is(block) || level.getBlockState(pos.below()).is(block);
        if (block instanceof StemBlock) return false;
        if (block instanceof AttachedStemBlock || block instanceof MushroomBlock || state.is(Blocks.MELON) || state.is(Blocks.PUMPKIN)) return true;
        IntegerProperty age = age(state);
        return age != null && state.getValue(age) == age.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElseThrow();
    }

    /** Farmland that is moist now or has water within vanilla's hydration range. */
    public static boolean hydrated(ServerLevel level, BlockPos farmland) {
        BlockState state = level.getBlockState(farmland);
        if (!(state.getBlock() instanceof FarmlandBlock)) return false;
        if (state.getValue(FarmlandBlock.MOISTURE) > 0) return true;
        for (BlockPos probe : BlockPos.betweenClosed(farmland.offset(-HYDRATION_RANGE, 0, -HYDRATION_RANGE),
                farmland.offset(HYDRATION_RANGE, 1, HYDRATION_RANGE)))
            if (level.hasChunkAt(probe) && level.getFluidState(probe).is(FluidTags.WATER)) return true;
        return false;
    }

    /** The growth stage of plants that mature at their highest age (cocoa, nether wart, pitcher and similar). */
    private static IntegerProperty age(BlockState state) {
        if (state.getBlock() instanceof net.minecraft.world.level.block.GrowingPlantHeadBlock) return null; // age is a growth timer, not ripeness
        if (!(state.getBlock() instanceof net.minecraft.world.level.block.BonemealableBlock)) return null;
        for (Property<?> property : state.getProperties())
            if (property instanceof IntegerProperty integer && property.getName().equals("age")) return integer;
        return null;
    }
}
