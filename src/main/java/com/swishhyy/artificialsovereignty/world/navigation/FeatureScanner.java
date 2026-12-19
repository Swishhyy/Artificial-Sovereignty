package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.navigation.Feature;
import com.swishhyy.artificialsovereignty.navigation.FeatureKind;
import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import java.util.HashMap;
import java.util.Map;

/**
 * What one citizen can see around itself: a bounded box of loaded blocks, only blocks with an
 * exposed face, plus whose claim it is standing in. Updates the kingdom's geography memory.
 */
public final class FeatureScanner {
    private static final int RADIUS = 6;
    private static final int BELOW = 3;
    private static final int ABOVE = 4;

    private record Sighting(FeatureKind kind, String detail, BlockPos pos) {}

    private FeatureScanner() {}

    /** Returns how many features were new to the kingdom's memory. */
    public static int scan(ActionContext context) {
        ServerLevel level = context.level();
        BlockPos origin = context.actor().blockPosition();
        String dimension = Terrain.dimension(level);
        long day = Terrain.day(level);
        GeographyMemory memory = GeographyMemory.of(context.kingdom());
        Map<String, Sighting> nearest = new HashMap<>();
        BlockPos min = origin.offset(-RADIUS, -BELOW, -RADIUS), max = origin.offset(RADIUS, ABOVE, RADIUS);
        for (BlockPos probe : BlockPos.betweenClosed(min, max)) {
            if (!level.hasChunkAt(probe) || level.isOutsideBuildHeight(probe)) continue;
            String id = Terrain.blockId(level, probe);
            FeatureKind kind = FeatureKind.classify(id);
            if (kind == null || !exposed(level, probe)) continue;
            String detail = FeatureKind.detail(kind, id);
            Sighting previous = nearest.get(kind + detail);
            if (previous == null || origin.distSqr(probe) < origin.distSqr(previous.pos()))
                nearest.put(kind + detail, new Sighting(kind, detail, probe.immutable()));
        }
        memory.forgetMissing(dimension, min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ(),
            feature -> stillPresent(level, feature));
        String owner = SovereigntyGame.claimOwnerAt(level, origin);
        if (owner != null && !owner.equals(context.kingId()))
            nearest.put("claim", new Sighting(FeatureKind.CLAIM, owner, origin));
        int discovered = 0;
        for (Sighting s : nearest.values())
            if (memory.observe(s.kind(), s.detail(), s.pos().getX(), s.pos().getY(), s.pos().getZ(), dimension, day)) discovered++;
        return discovered;
    }

    private static boolean exposed(ServerLevel level, BlockPos pos) {
        for (Direction direction : Direction.values()) {
            BlockPos side = pos.relative(direction);
            if (level.hasChunkAt(side) && level.getBlockState(side).isAir()) return true;
        }
        return false;
    }

    private static boolean stillPresent(ServerLevel level, Feature feature) {
        BlockPos pos = new BlockPos(feature.x, feature.y, feature.z);
        if (!level.hasChunkAt(pos)) return true;
        if (feature.kind == FeatureKind.CAVE) return level.getBlockState(pos).isAir();
        if (feature.kind == FeatureKind.CLAIM) return feature.detail.equals(SovereigntyGame.claimOwnerAt(level, pos));
        String id = Terrain.blockId(level, pos);
        return FeatureKind.classify(id) == feature.kind && FeatureKind.detail(feature.kind, id).equals(feature.detail);
    }
}
