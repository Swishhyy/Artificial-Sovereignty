package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.world.CitizenState;
import net.minecraft.core.BlockPos;

/** Transient per-citizen combat bookkeeping in game ticks; a restart simply starts fresh. */
public final class CombatState {
    static final long NEVER = -1;

    long lastStrikeTick = NEVER;
    /** Game tick the current bow draw or crossbow charge began, or NEVER when not aiming. */
    long aimStartedTick = NEVER;
    BlockPos guardPost;
    /** Game tick of this citizen's last journaled war act (raze, plunder), or NEVER. */
    long lastWarRecordTick = NEVER;
    /** Center of the current hold_formation or besiege watch. */
    BlockPos heldPoint;
    int patrolLeg;

    static CombatState of(CitizenState citizen) {
        if (citizen.combat == null) citizen.combat = new CombatState();
        return citizen.combat;
    }
}
