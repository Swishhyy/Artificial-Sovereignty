package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.navigation.Feature;
import com.swishhyy.artificialsovereignty.navigation.FeatureKind;
import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.levelgen.Heightmap;
import java.util.HashMap;
import java.util.Map;

/**
 * What one citizen can see around itself: a bounded box of loaded blocks, only blocks with an
 * exposed face, cave air below the surface, whose claim it is standing in, and other kingdoms'
 * people in its line of sight. Updates the kingdom's geography memory.
 */
public final class FeatureScanner {
    private static final int RADIUS = 6;
    private static final int BELOW = 3;
    private static final int ABOVE = 4;
    /** Air this far under the surface, out of the sky, counts as cave air. */
    private static final int CAVE_DEPTH = 4;
    /** Enough cave air in view to call it a cave rather than a pocket. */
    private static final int CAVE_AIR = 24;
    /** Same reach as combat sight: other kingdoms' people beyond it are never noticed. */
    private static final double SIGHT_RANGE = 24;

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
        boolean caves = !level.dimensionType().hasCeiling();
        int caveAir = 0;
        BlockPos caveSpot = null;
        for (BlockPos probe : BlockPos.betweenClosed(min, max)) {
            if (!level.hasChunkAt(probe) || level.isOutsideBuildHeight(probe)) continue;
            if (caves && isCaveAir(level, probe)) {
                caveAir++;
                if (caveSpot == null || origin.distSqr(probe) < origin.distSqr(caveSpot)) caveSpot = probe.immutable();
            }
            String id = Terrain.blockId(level, probe);
            FeatureKind kind = FeatureKind.classify(id);
            if (kind == null || !exposed(level, probe)) continue;
            String detail = FeatureKind.detail(kind, id);
            Sighting previous = nearest.get(kind + detail);
            if (previous == null || origin.distSqr(probe) < origin.distSqr(previous.pos()))
                nearest.put(kind + detail, new Sighting(kind, detail, probe.immutable()));
        }
        memory.forgetMissing(dimension, min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ(),
            feature -> stillPresent(level, feature), day);
        if (caveAir >= CAVE_AIR) nearest.put("cave", new Sighting(FeatureKind.CAVE, FeatureKind.CAVE.label(), caveSpot));
        for (Villager stranger : level.getEntitiesOfClass(Villager.class, context.actor().getBoundingBox().inflate(SIGHT_RANGE),
                v -> v.isAlive() && context.actor().hasLineOfSight(v))) {
            String kingdom = SovereigntyGame.kingdomOf(stranger);
            if (kingdom != null && !kingdom.equals(context.kingId()))
                nearest.putIfAbsent("civ" + kingdom, new Sighting(FeatureKind.CIVILIZATION, kingdom, stranger.blockPosition()));
        }
        String owner = SovereigntyGame.claimOwnerAt(level, origin);
        if (owner != null && !owner.equals(context.kingId()))
            nearest.put("claim", new Sighting(FeatureKind.CLAIM, owner, origin));
        int discovered = 0;
        for (Sighting s : nearest.values())
            if (memory.observe(s.kind(), s.detail(), s.pos().getX(), s.pos().getY(), s.pos().getZ(), dimension, day)) discovered++;
        return discovered;
    }

    private static boolean isCaveAir(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).isAir() && !level.canSeeSky(pos)
            && pos.getY() < level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()) - CAVE_DEPTH;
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
        if (!FeatureKind.isBlockFeature(feature.kind, feature.detail)) return true;
        String id = Terrain.blockId(level, pos);
        return FeatureKind.classify(id) == feature.kind && FeatureKind.detail(feature.kind, id).equals(feature.detail);
    }
}
