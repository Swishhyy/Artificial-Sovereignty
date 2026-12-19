package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.military.Military;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.succession.Realm;
import net.minecraft.core.BlockPos;

/**
 * Where war-only primitives (raze, plunder, besiege) may act: inside the claim of a King this kingdom
 * formally declared war on, never in an administrator protected area or with world edits switched off.
 */
final class WarZone {
    /** War acts are written to both kingdoms' journals at most this often per citizen. */
    static final long RECORD_INTERVAL_TICKS = 200;

    private WarZone() {}

    static Realm realm() {
        Realm realm = SovereigntyGame.realm();
        if (realm == null) throw new IllegalStateException("No game is running");
        return realm;
    }

    /** As {@link #enemyClaim(ActionContext, BlockPos, boolean)} for acts that change blocks (raze, plunder). */
    static String enemyClaim(ActionContext context, BlockPos pos) {
        return enemyClaim(context, pos, true);
    }

    /**
     * King id owning the claim at {@code pos}, after checking we are at war with it and the server does not
     * protect the position (nor, for {@code edits}, forbid world edits); throws with the reason otherwise.
     */
    static String enemyClaim(ActionContext context, BlockPos pos, boolean edits) {
        String owner = SovereigntyGame.claimOwnerAt(context.level(), pos);
        if (owner == null || owner.equals(context.kingId())) throw new IllegalArgumentException(pos.toShortString() + " is not in a foreign claim");
        Military military = context.kingdom().military;
        if (military == null || !military.wars.containsKey(owner))
            throw new IllegalArgumentException(pos.toShortString() + " belongs to " + owner + ", on whom you have not declared war");
        if (edits ? realm().editRefused(context.level(), pos) : realm().isProtected(context.level(), pos)) throw new IllegalArgumentException(pos.toShortString() + " is protected by the server");
        return owner;
    }

    /** Writes a war act to both journals, throttled per citizen so a long raid does not flood them. */
    static void record(ActionContext context, String enemy, String act) {
        CombatState state = CombatState.of(context.citizen());
        long now = context.level().getGameTime();
        if (state.lastWarRecordTick != CombatState.NEVER && now - state.lastWarRecordTick < RECORD_INTERVAL_TICKS) return;
        state.lastWarRecordTick = now;
        announce(context, enemy, act);
    }

    /** Writes a war act (siege, occupation, capture) to both kingdoms' combat records and journals. */
    static void announce(ActionContext context, String enemy, String act) {
        long day = context.server().overworld().getGameTime() / 24000L;
        String text = context.kingId() + " citizen " + Engagement.shortId(context.citizen().uuid) + " " + act;
        context.kingdom().military().recordCombat(day, text);
        KingdomState victim = realm().kingdoms().get(enemy);
        if (victim != null) victim.military().recordCombat(day, text);
        realm().event(context.server(), context.kingId(), "war", text);
        if (victim != null) realm().event(context.server(), enemy, "war", text);
    }
}
