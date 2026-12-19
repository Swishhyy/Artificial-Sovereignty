package com.swishhyy.artificialsovereignty.construction;

/**
 * Keeps ways out open while building: a creature next to a new block, or a bed, must keep at least
 * one horizontal neighbour two blocks tall that a body fits through. Minecraft-free.
 */
public final class ExitRules {
    private static final int[][] HORIZONTAL = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private ExitRules() {}

    public interface Space {
        /** Nothing solid to collide with at this cell. */
        boolean open(int x, int y, int z);
    }

    /** The space as it would be once a solid block fills (bx, by, bz). */
    public static Space filled(Space space, int bx, int by, int bz) {
        return (x, y, z) -> !(x == bx && y == by && z == bz) && space.open(x, y, z);
    }

    /** A body standing with feet at (x, y, z) can still step out sideways. */
    public static boolean hasExit(Space space, int x, int y, int z) {
        for (int[] step : HORIZONTAL)
            if (space.open(x + step[0], y, z + step[1]) && space.open(x + step[0], y + 1, z + step[1])) return true;
        return false;
    }
}
