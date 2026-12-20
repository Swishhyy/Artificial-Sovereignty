package com.swishhyy.artificialsovereignty.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets hostile mobs be given a target goal for citizens. */
@Mixin(Mob.class)
public interface MobTargetsAccessor {
    @Accessor("targetSelector")
    GoalSelector sovereignty$targetSelector();
}
