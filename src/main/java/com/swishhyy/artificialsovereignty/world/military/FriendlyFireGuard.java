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

/**
 * Cancels damage a kingdom's citizen (blow, arrow or thrown potion) would deal to its own kingdom or to an
 * allied kingdom, unless warfare.json enables friendly fire. Damage from players and monsters is untouched.
 */
public final class FriendlyFireGuard {
    private FriendlyFireGuard() {}

    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(FriendlyFireGuard::allow);
    }

    private static boolean allow(LivingEntity victim, DamageSource source, float amount) {
        if (WarfareSettings.active().friendlyFire()) return true;
        Entity attacker = source.getEntity();
        Realm realm = SovereigntyGame.realm();
        if (attacker == null || attacker == victim || realm == null) return true;
        String attackerKingdom = realm.kingdomOf(attacker.getUUID().toString());
        String victimKingdom = realm.kingdomOf(victim.getUUID().toString());
        if (attackerKingdom == null || victimKingdom == null) return true;
        KingdomState attackers = realm.kingdoms().get(attackerKingdom);
        String stance = attackers == null ? null : attackers.government.relationships.get("king:" + victimKingdom);
        return !FriendlyFire.isFriendly(attackerKingdom.equals(victimKingdom), stance);
    }
}
