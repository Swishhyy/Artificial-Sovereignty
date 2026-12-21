package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A member's reflex against mobs, ahead of its job: fight back at a mob that just hurt it, and attack mob types the
 * King listed in "defend" on sight. Never players; they stay under the King's relationships and the server's hostility rule.
 */
public final class SelfDefense {
    static final double SIGHT = 10;
    static final double LEASH = 24;
    static final int SCAN_TICKS = 10;
    /** Interval at which active self-defense fights are stepped, decoupled from routine job intervals. */
    public static final int COMBAT_TICK_INTERVAL = 5;
    private static final int MAX_CHASE_FAILURES = 4;
    /** Ticks after a hit during which the attacker counts as the one to fight back at. */
    public static final int RETALIATE_TICKS = 100;

    // shortcut: process-wide and unsaved, like HurtMemory; a restart only drops a fight in progress.
    private static final Map<UUID, LivingEntity> FIGHTS = new HashMap<>();
    private static final Map<UUID, Integer> LAST_SCAN = new HashMap<>();
    private static final Map<UUID, Integer> CHASE_FAILURES = new HashMap<>();

    private SelfDefense() {}

    /** Immediately locks a member onto a mob that just damaged it. */
    public static void provoked(Citizen body, LivingEntity attacker) {
        if (attacker instanceof Mob && !(attacker instanceof Player) && attacker.isAlive()
                && attacker.level() == body.level() && body.distanceTo(attacker) <= LEASH) {
            FIGHTS.put(body.getUUID(), attacker);
            CHASE_FAILURES.remove(body.getUUID());
        }
    }

    public static boolean isTarget(Citizen body, LivingEntity entity) {
        return entity != null && FIGHTS.get(body.getUUID()) == entity;
    }

    public static java.util.List<UUID> activeFighters() {
        return FIGHTS.isEmpty() ? java.util.List.of() : java.util.List.copyOf(FIGHTS.keySet());
    }

    /** The mob this member should fight now, or null; cheap enough to call every tick. */
    public static LivingEntity target(KingdomState kingdom, Citizen body) {
        LivingEntity fight = FIGHTS.get(body.getUUID());
        if (fight != null && (!fight.isAlive() || fight.level() != body.level() || body.distanceTo(fight) > LEASH)) {
            FIGHTS.remove(body.getUUID());
            fight = null;
        }
        if (fight != null) return fight;
        Integer lastScan = LAST_SCAN.get(body.getUUID());
        if (lastScan != null && body.tickCount >= lastScan && body.tickCount - lastScan < SCAN_TICKS) return null;
        LAST_SCAN.put(body.getUUID(), body.tickCount);
        LivingEntity attacker = body.getLastHurtByMob();
        if (attacker instanceof Mob && !(attacker instanceof Player) && attacker.isAlive()
                && body.tickCount - body.getLastHurtByMobTimestamp() < RETALIATE_TICKS && body.distanceTo(attacker) <= LEASH) fight = attacker;
        // Every hostile mob is fought on sight, like a player would; defend adds others (wolves, endermen...).
        var listed = kingdom.defendAgainst;
        if (fight == null)
            fight = body.level().getEntitiesOfClass(Mob.class, new AABB(body.blockPosition()).inflate(SIGHT),
                    mob -> mob.isAlive() && (com.swishhyy.artificialsovereignty.entity.HostileTargets.fightOnSight(mob)
                        || listed != null && listed.contains(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath())) && body.hasLineOfSight(mob))
                .stream().min(Comparator.comparingDouble(body::distanceToSqr)).orElse(null);
        if (fight != null) FIGHTS.put(body.getUUID(), fight);
        return fight;
    }

    /** One step of the fight; false when the fight is over or not permitted, so the job carries on. */
    public static boolean fight(ActionContext context, LivingEntity target) {
        UUID id = context.actor().getUUID();
        if (!target.isAlive() || target.level() != context.actor().level()
                || context.actor().distanceTo(target) > LEASH || !context.mayAttack().test(target)) {
            FIGHTS.remove(id);
            CHASE_FAILURES.remove(id);
            return false;
        }
        Outcome outcome = Engagement.engage(context, target);
        if (outcome == Outcome.FAILURE) {
            int failures = CHASE_FAILURES.merge(id, 1, Integer::sum);
            if (failures >= MAX_CHASE_FAILURES) {
                FIGHTS.remove(id);
                CHASE_FAILURES.remove(id);
                return false;
            }
            return true;
        }
        CHASE_FAILURES.remove(id);
        if (!target.isAlive()) FIGHTS.remove(id);
        return true;
    }

    public static void forget(UUID member) {
        FIGHTS.remove(member);
        LAST_SCAN.remove(member);
        CHASE_FAILURES.remove(member);
    }

    public static void clear() {
        FIGHTS.clear();
        LAST_SCAN.clear();
        CHASE_FAILURES.clear();
    }
}
