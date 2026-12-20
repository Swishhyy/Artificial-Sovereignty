package com.swishhyy.artificialsovereignty.world.farming;

import com.swishhyy.artificialsovereignty.farming.FarmField;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.FarmlandBlock;

/** Reads the real state of one column of a named field: soil at the field's y, plant just above. */
final class FieldColumns {
    enum Kind { UNLOADED, UNTILLED, EMPTY, PLANTED, MATURE }

    /** One column's state, whether its soil is farmland and whether that farmland lacks water. */
    record Column(Kind kind, boolean farmland, boolean dry) {}

    private FieldColumns() {}

    static ServerLevel level(MinecraftServer server, FarmField field) {
        for (ServerLevel level : server.getAllLevels())
            if (level.dimension().identifier().toString().equals(field.dimension)) return level;
        return null;
    }

    static Column read(ServerLevel level, int x, int z, int y) {
        BlockPos soil = new BlockPos(x, y, z);
        BlockPos plant = soil.above();
        if (!level.hasChunkAt(soil) || level.isOutsideBuildHeight(plant)) return new Column(Kind.UNLOADED, false, false);
        var ground = level.getBlockState(soil);
        boolean farmland = ground.getBlock() instanceof FarmlandBlock;
        // The moisture vanilla itself keeps; scanning for water around every column would cost too much per survey.
        boolean dry = farmland && ground.getValue(FarmlandBlock.MOISTURE) == 0;
        // Soil-level plants (cocoa on logs aside) sit at y+1; sugar cane, cactus and berries need no farmland.
        if (Ripeness.plant(level.getBlockState(plant)))
            return new Column(Ripeness.mature(level, plant) ? Kind.MATURE : Kind.PLANTED, farmland, dry);
        return new Column(farmland ? Kind.EMPTY : Kind.UNTILLED, farmland, dry);
    }
}
