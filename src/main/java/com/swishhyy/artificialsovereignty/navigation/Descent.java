package com.swishhyy.artificialsovereignty.navigation;

/** Fall safety along a line of standing heights, using vanilla's three-block safe fall. */
public final class Descent {
    /** Vanilla deals no fall damage for falls of up to this many blocks. */
    public static final int SAFE_DROP = 3;

    private Descent() {}

    /** Index of the first height more than {@code maxDrop} below the one before it, or -1 if every step is safe. */
    public static int firstUnsafeStep(int[] heights, int maxDrop) {
        for (int i = 1; i < heights.length; i++)
            if (heights[i - 1] - heights[i] > maxDrop) return i;
        return -1;
    }

    /** Half-hearts of damage a fall of {@code drop} blocks deals without armor or effects. */
    public static int fallDamage(int drop) {
        return Math.max(0, drop - SAFE_DROP);
    }
}
