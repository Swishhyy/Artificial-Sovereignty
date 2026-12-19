package com.swishhyy.artificialsovereignty.world.mining;

import com.swishhyy.artificialsovereignty.world.gathering.Cell;
import net.minecraft.world.item.Item;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Transient progress of one tunnel, staircase or branch-mine action. Never saved. */
public final class MiningPlan {
    final Deque<ShaftPlanner.Dig> remaining;
    /** Cells added on the way (exposed ores); they are skipped rather than aborting when unsafe or out of reach. */
    final Set<Cell> extras = new HashSet<>();
    final boolean light;
    final int lightSpacing;
    final boolean ores;
    final Item seal;
    final String site;
    int attempts;
    /** True once the current cell was broken; finding it solid again means something fell into it. */
    boolean brokeCurrent;
    int refills;
    int seals;
    int slicesSinceTorch;
    int slicesSinceScan;
    int mined;
    /** actionTicks the next step of this same action will see; any other value means the plan is stale. */
    int expectedActionTicks = 1;
    /** The state entry (CitizenState.currentAction) that created this plan; another entry must plan afresh. */
    String actionKey;

    MiningPlan(List<ShaftPlanner.Dig> digs, boolean light, int lightSpacing, boolean ores, Item seal, String site) {
        this.remaining = new ArrayDeque<>(digs);
        this.light = light;
        this.lightSpacing = lightSpacing;
        this.ores = ores;
        this.seal = seal;
        this.site = site;
    }

    boolean planned(Cell cell) {
        if (extras.contains(cell)) return true;
        for (ShaftPlanner.Dig dig : remaining) if (dig.cell().equals(cell)) return true;
        return false;
    }
}
