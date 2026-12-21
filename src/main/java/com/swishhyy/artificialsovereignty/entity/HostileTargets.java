package com.swishhyy.artificialsovereignty.entity;

import com.swishhyy.artificialsovereignty.mixin.MobTargetsAccessor;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.zombie.ZombifiedPiglin;

/**
 * Citizens face every threat a player does: each hostile mob (zombies, skeletons, creepers, spiders, illagers,
 * slimes and the rest) picks them as targets the way it picks players. Spiders keep their daylight truce, and mobs
 * that are neutral to players (endermen, zombified piglins, piglins) stay neutral. Goals are not saved, so they are
 * added on every load.
 */
public final class HostileTargets {
    /** Same priority vanilla gives these mobs' player target goals. */
    private static final int TARGET_PRIORITY = 2;
    /** Spiders ignore targets while their own spot is this bright, as they do players. */
    private static final float SPIDER_TRUCE_BRIGHTNESS = 0.5F;

    private HostileTargets() {}

    public static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (!(entity instanceof Mob mob) || !hostile(entity)) return;
            var goal = mob instanceof Spider
                ? new NearestAttackableTargetGoal<>(mob, Citizen.class, true, (target, world) -> mob.getLightLevelDependentMagicValue() < SPIDER_TRUCE_BRIGHTNESS)
                : new NearestAttackableTargetGoal<>(mob, Citizen.class, true);
            ((MobTargetsAccessor) mob).sovereignty$targetSelector().addGoal(TARGET_PRIORITY, goal);
        });
    }

    /** A mob that attacks players on sight; mobs neutral until provoked do not count. */
    public static boolean hostile(Entity entity) {
        return entity instanceof Enemy && entity instanceof Mob
            && !(entity instanceof Enderman || entity instanceof ZombifiedPiglin || entity instanceof Piglin);
    }

    /** A hostile mob citizens may walk up and strike; creepers are left alone because melee sets them off. */
    public static boolean fightOnSight(Entity entity) {
        return hostile(entity) && !(entity instanceof Creeper);
    }
}
