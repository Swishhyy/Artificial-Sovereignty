package com.swishhyy.artificialsovereignty.entity;

import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

/** The mod's own entity types. */
public final class ModEntities {
    private static final ResourceKey<EntityType<?>> CITIZEN_KEY = ResourceKey.create(Registries.ENTITY_TYPE, ArtificialSovereignty.id("citizen"));
    /** Player-sized: 0.6 x 1.8 blocks, eyes at 1.62. */
    public static final EntityType<Citizen> CITIZEN = EntityType.Builder.<Citizen>of(Citizen::new, MobCategory.MISC)
        .sized(0.6F, 1.8F).eyeHeight(1.62F).clientTrackingRange(10).build(CITIZEN_KEY);

    private ModEntities() {}

    public static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE, CITIZEN_KEY, CITIZEN);
        FabricDefaultAttributeRegistry.register(CITIZEN, Citizen.createAttributes());
        VillagerConversion.register();
        HostileTargets.register();
    }
}
