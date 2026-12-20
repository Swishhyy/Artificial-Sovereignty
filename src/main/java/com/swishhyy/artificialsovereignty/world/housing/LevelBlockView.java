package com.swishhyy.artificialsovereignty.world.housing;

import com.swishhyy.artificialsovereignty.world.gathering.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import java.util.Set;

/** {@link BlockView} over a live level. Callers check {@link #loaded} before any other read. */
final class LevelBlockView implements BlockView {
    /** Blocks that hurt a sleeper beside them; deliberately narrower than travel's hazard list, so campfires may light a room. */
    private static final Set<String> HAZARDS = Set.of("minecraft:lava", "minecraft:fire", "minecraft:soul_fire",
        "minecraft:cactus", "minecraft:magma_block");
    private final ServerLevel level;

    LevelBlockView(ServerLevel level) {
        this.level = level;
    }

    static BlockPos pos(Cell cell) {
        return new BlockPos(cell.x(), cell.y(), cell.z());
    }

    static Cell cell(BlockPos pos) {
        return new Cell(pos.getX(), pos.getY(), pos.getZ());
    }

    @Override public boolean loaded(Cell cell) {
        BlockPos pos = pos(cell);
        return level.hasChunkAt(pos);
    }

    @Override public boolean air(Cell cell) {
        return level.getBlockState(pos(cell)).isAir();
    }

    @Override public boolean solid(Cell cell) {
        return level.getBlockState(pos(cell)).isSolid();
    }

    @Override public boolean hazard(Cell cell) {
        return HAZARDS.contains(BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos(cell)).getBlock()).toString());
    }

    @Override public Bed bed(Cell cell) {
        var state = level.getBlockState(pos(cell));
        if (!(state.getBlock() instanceof BedBlock) || !state.hasProperty(BedBlock.PART)) return null;
        Direction facing = state.getValue(BedBlock.FACING);
        return new Bed(state.getValue(BedBlock.PART) == BedPart.HEAD, facing.getStepX(), facing.getStepZ(), state.getValue(BedBlock.OCCUPIED));
    }

    @Override public int blockLight(Cell cell) {
        return level.getBrightness(LightLayer.BLOCK, pos(cell));
    }

    @Override public boolean passable(Cell cell) {
        var state = level.getBlockState(pos(cell));
        return state.isAir() || state.getBlock() instanceof net.minecraft.world.level.block.DoorBlock
            || state.getBlock() instanceof net.minecraft.world.level.block.FenceGateBlock;
    }

    @Override public boolean skyVisible(Cell cell) {
        return level.canSeeSky(pos(cell));
    }
}
