package com.swishhyy.artificialsovereignty.world.dimensions;

import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/**
 * check_condition tests for hazards of other dimensions: lava around the citizen, any named creature nearby
 * (works for modded mobs too), and which dimension the citizen is in. Loaded blocks and entities only.
 */
public final class DimensionConditions {
    public static final int MAX_LAVA_RADIUS = 8;
    public static final int MAX_MOB_RADIUS = 32;

    private DimensionConditions() {}

    public static boolean lavaNearby(ServerLevel level, Entity actor, int radius) {
        BlockPos origin = actor.blockPosition();
        for (BlockPos probe : BlockPos.betweenClosed(origin.offset(-radius, -radius, -radius), origin.offset(radius, radius, radius)))
            if (GatheringSupport.loaded(level, probe) && level.getFluidState(probe).is(FluidTags.LAVA)) return true;
        return false;
    }

    /** True when a living entity of the given type id (e.g. ghast, minecraft:piglin) is within the radius. */
    public static boolean mobNearby(ServerLevel level, Entity actor, String entity, int radius) {
        if (entity == null || entity.isBlank()) throw new IllegalArgumentException("mob_nearby needs entity, e.g. ghast");
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(GatheringSupport.id(entity));
        if (!BuiltInRegistries.ENTITY_TYPE.getKey(type).equals(GatheringSupport.id(entity)))
            throw new IllegalArgumentException("Unknown entity " + entity);
        return !level.getEntitiesOfClass(LivingEntity.class, actor.getBoundingBox().inflate(radius),
            candidate -> candidate != actor && candidate.isAlive() && candidate.getType() == type).isEmpty();
    }

    /** Matches "the_nether" or "minecraft:the_nether" against the citizen's current dimension. */
    public static boolean inDimension(ServerLevel level, String dimension) {
        if (dimension == null || dimension.isBlank()) throw new IllegalArgumentException("in_dimension needs dimension, e.g. the_nether");
        return Portals.dimension(level).equals(GatheringSupport.id(dimension).toString());
    }
}
