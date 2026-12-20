package com.swishhyy.artificialsovereignty.entity;

import com.swishhyy.artificialsovereignty.mixin.MobTargetsAccessor;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.illager.AbstractIllager;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.zombie.Zombie;

/**
 * Citizens face the threats a player does: zombies (which hunted the villagers citizens used to be),
 * skeletons, spiders and illagers pick them as targets. Goals are not saved, so they are added on every load.
 */
public final class HostileTargets {
    /** Same priority vanilla gives these mobs' player target goals. */
    private static final int TARGET_PRIORITY = 2;

    private HostileTargets() {}

    public static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof Zombie || entity instanceof AbstractSkeleton || entity instanceof Spider || entity instanceof AbstractIllager) {
                Mob mob = (Mob) entity;
                ((MobTargetsAccessor) mob).sovereignty$targetSelector().addGoal(TARGET_PRIORITY,
                    new NearestAttackableTargetGoal<>(mob, Citizen.class, true));
            }
        });
    }
}
