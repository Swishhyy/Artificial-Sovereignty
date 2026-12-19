package com.swishhyy.artificialsovereignty.mixin;

import net.minecraft.world.entity.ExperienceOrb;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Vanilla merges nearby equal orbs into one entity with a count; absorbing one must credit all of them. */
@Mixin(ExperienceOrb.class)
public interface ExperienceOrbAccessor {
    @Accessor("count")
    int sovereignty$count();
}
