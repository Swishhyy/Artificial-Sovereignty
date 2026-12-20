package com.swishhyy.artificialsovereignty.world.mining;

import com.swishhyy.artificialsovereignty.world.gathering.Cell;
import java.util.ArrayList;
import java.util.List;

/** Transient progress of one explore_cave action. Never saved. */
public final class CaveTrip {
    /** Spots reached, plus spots given up on, so neither is chosen again. */
    final List<Cell> visited = new ArrayList<>();
    int hopsLeft;
    int reached;
    int failedHops;
    int discoveries;
    Cell target;
    int hopAttempts;
    int expectedActionTicks = 1;
    String actionKey;

    CaveTrip(Cell start, int hops) {
        visited.add(start);
        hopsLeft = hops;
    }
}
