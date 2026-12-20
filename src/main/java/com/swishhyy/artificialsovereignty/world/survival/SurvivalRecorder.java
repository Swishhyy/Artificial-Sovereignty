package com.swishhyy.artificialsovereignty.world.survival;

import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/** Records harm and deaths of managed members for the hurt_recently condition and the King's "harm and deaths" observation. */
public final class SurvivalRecorder {
    private SurvivalRecorder() {}

    /** The attacking entity's type (never a player name), else the damage type such as fall, lava or drown. */
    public static String cause(DamageSource source) {
        if (source.getEntity() != null) return BuiltInRegistries.ENTITY_TYPE.getKey(source.getEntity().getType()).getPath();
        return source.type().msgId();
    }

    public static void hurt(KingdomState kingdom, LivingEntity member, DamageSource source, long tick, long day) {
        HurtMemory.hurt(member.getUUID(), tick);
        kingdom.survival().hurt(day, cause(source), member.getUUID().toString().equals(kingdom.kingUuid));
    }

    public static void died(KingdomState kingdom, LivingEntity member, DamageSource source, long day, boolean king) {
        HurtMemory.forget(member.getUUID());
        SurvivalReflex.forget(member.getUUID());
        com.swishhyy.artificialsovereignty.world.military.SelfDefense.forget(member.getUUID());
        kingdom.survival().died(day, source == null ? "unknown" : cause(source), king);
    }
}
