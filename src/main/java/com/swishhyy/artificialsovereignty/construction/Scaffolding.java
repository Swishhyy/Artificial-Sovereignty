package com.swishhyy.artificialsovereignty.construction;

import java.util.ArrayList;
import java.util.List;

/**
 * Temporary scaffolding for positions a builder cannot reach from the ground: a one-wide ramp of
 * full blocks climbing away from the target, one block higher per step, so vanilla pathfinding can
 * walk up it. Each ramp block is recorded on the project and mined again when the project is done,
 * and a project may hold at most a configured number of them. Minecraft-free planning.
 */
public final class Scaffolding {
    /** A builder standing with feet at y reaches blocks up to y + STAND_REACH. */
    public static final int STAND_REACH = 2;
    private static final int[][] DIRECTIONS = {{0, 1}, {0, -1}, {1, 0}, {-1, 0}};

    private Scaffolding() {}

    public interface Cells {
        /** Air or replaceable, editable, and not a position of the project's design. */
        boolean free(int x, int y, int z);

        /** Already holds a scaffold block this project recorded. */
        boolean scaffold(int x, int y, int z);

        /** Feet height of the highest standable cell at or below fromY in the column, or Integer.MIN_VALUE. */
        int standY(int x, int z, int fromY);
    }

    /** Ramp blocks bottom-up that let a builder reach the target, or an empty list when no ramp of at most maxBlocks fits. */
    public static List<int[]> ramp(int tx, int ty, int tz, Cells cells, int maxBlocks) {
        for (int[] direction : DIRECTIONS)
            for (int steps = 1; steps <= maxBlocks; steps++) {
                int startX = tx + direction[0] * (steps + 1), startZ = tz + direction[1] * (steps + 1);
                int ground = cells.standY(startX, startZ, ty);
                if (ground == Integer.MIN_VALUE || ty - STAND_REACH - ground != steps) continue;
                List<int[]> ramp = fits(tx, tz, direction, steps, ground, cells);
                if (!ramp.isEmpty()) return ramp;
            }
        return List.of();
    }

    private static List<int[]> fits(int tx, int tz, int[] direction, int steps, int ground, Cells cells) {
        int startX = tx + direction[0] * (steps + 1), startZ = tz + direction[1] * (steps + 1);
        // The builder jumps from the ground onto the first block, so it needs head room above its start.
        if (!cells.free(startX, ground + 1, startZ) || !cells.free(startX, ground + 2, startZ)) return List.of();
        List<int[]> ramp = new ArrayList<>();
        for (int k = 1; k <= steps; k++) {
            int x = tx + direction[0] * (steps - k + 1), z = tz + direction[1] * (steps - k + 1), y = ground + k - 1;
            boolean blockCell = cells.free(x, y, z) || cells.scaffold(x, y, z);
            if (!blockCell || !cells.free(x, y + 1, z) || !cells.free(x, y + 2, z) || !cells.free(x, y + 3, z)) return List.of();
            ramp.add(new int[] {x, y, z});
        }
        return ramp;
    }
}
