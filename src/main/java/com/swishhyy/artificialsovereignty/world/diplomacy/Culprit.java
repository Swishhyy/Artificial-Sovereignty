package com.swishhyy.artificialsovereignty.world.diplomacy;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;

/**
 * Who is responsible for damage. The damage source already names a projectile's shooter, a thrown
 * potion's thrower and the igniter of primed TNT; a tamed animal's attack is laid at its owner's door.
 * Unattributable harm (lava, fire spread, fall, a placed hazard) stays null.
 */
public final class Culprit {
    private Culprit() {}

    public static Entity of(DamageSource source) {
        Entity cause = source.getEntity();
        if (cause instanceof OwnableEntity pet && pet.getOwner() != null) return pet.getOwner();
        return cause;
    }
}
