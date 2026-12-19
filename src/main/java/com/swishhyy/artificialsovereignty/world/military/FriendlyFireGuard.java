package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.military.FriendlyFire;
import com.swishhyy.artificialsovereignty.military.WarfareSettings;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import com.swishhyy.artificialsovereignty.world.succession.Realm;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/**
 * Cancels damage a kingdom's citizen (blow, arrow or thrown potion) would deal to its own kingdom or to an
 * allied kingdom, unless warfare.json enables friendly fire, and any citizen arrow damage to someone the shooter's
 * kingdom may not attack. Damage from players and monsters is untouched.
 */
public final class FriendlyFireGuard {
    /** Live citizen arrows and their shooter's attack rule; server thread only, entries vanish with the arrow. */
    private static final Map<Entity, Predicate<LivingEntity>> SHOTS = new WeakHashMap<>();

    private FriendlyFireGuard() {}

    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(FriendlyFireGuard::allow);
    }

    /**
     * Remembers the shooter kingdom's attack rule for a citizen's arrow, so a stray arrow (spread and arc) cannot hurt
     * anyone the shooter may not attack: players it is not hostile to, protected areas, neutral kingdoms.
     * shortcut: arrows reloaded from disk mid-flight are not tracked and fall back to the friendly-fire check; persist a tag if that matters.
     */
    public static void track(Entity arrow, Predicate<LivingEntity> shooterMayAttack) {
        SHOTS.put(arrow, shooterMayAttack);
    }

    private static boolean allow(LivingEntity victim, DamageSource source, float amount) {
        boolean friendlyFireAllowed = WarfareSettings.active().friendlyFire();
        boolean friendly = friendly(victim, source);
        Predicate<LivingEntity> shot = source.getDirectEntity() == null ? null : SHOTS.get(source.getDirectEntity());
        if (shot != null && !shot.test(victim) && !(friendly && friendlyFireAllowed)) return false;
        return !friendly || friendlyFireAllowed;
    }

    /** True when a kingdom's King or citizen damages its own kingdom or a kingdom its King calls allied. */
    private static boolean friendly(LivingEntity victim, DamageSource source) {
        Entity attacker = source.getEntity();
        Realm realm = SovereigntyGame.realm();
        if (attacker == null || attacker == victim || realm == null) return false;
        String attackerKingdom = realm.kingdomOf(attacker.getUUID().toString());
        String victimKingdom = realm.kingdomOf(victim.getUUID().toString());
        if (attackerKingdom == null || victimKingdom == null) return false;
        KingdomState attackers = realm.kingdoms().get(attackerKingdom);
        String stance = attackers == null ? null : attackers.government.relationships.get("king:" + victimKingdom);
        return FriendlyFire.isFriendly(attackerKingdom.equals(victimKingdom), stance);
    }
}
