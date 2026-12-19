package com.swishhyy.artificialsovereignty.world.crafting;

/**
 * Vanilla player experience arithmetic for a citizen's stored experience points. Citizens are not
 * players, so the mod keeps a bounded per-citizen point total that only real experience orbs fill and
 * only the enchanting table and anvil spend. Minecraft-free so it stays unit-testable.
 */
public final class ExperienceLevels {
    /** Stored experience stops at this level; orbs beyond it are left in the world. */
    public static final int MAX_LEVEL = 40;

    private ExperienceLevels() {}

    /** Points needed to go from {@code level} to the next level (vanilla Player#getXpNeededForNextLevel). */
    public static int pointsToNext(int level) {
        if (level >= 30) return 112 + (level - 30) * 9;
        if (level >= 15) return 37 + (level - 15) * 5;
        return 7 + level * 2;
    }

    /** Total points that reach exactly {@code level}. */
    public static int totalFor(int level) {
        int total = 0;
        for (int step = 0; step < level; step++) total += pointsToNext(step);
        return total;
    }

    public static int maxPoints() {
        return totalFor(MAX_LEVEL);
    }

    public static int levelOf(int points) {
        int level = 0;
        while (points >= pointsToNext(level)) {
            points -= pointsToNext(level);
            level++;
        }
        return level;
    }

    /** Points after spending whole levels; progress toward the next level is kept where it still fits. */
    public static int spendLevels(int points, int levels) {
        int level = levelOf(points);
        if (levels < 0 || levels > level) throw new IllegalArgumentException("cannot spend " + levels + " of " + level + " levels");
        int progress = points - totalFor(level);
        int target = level - levels;
        return totalFor(target) + Math.min(progress, pointsToNext(target) - 1);
    }

    /** How many of {@code offered} points fit under the cap. */
    public static int accepted(int points, int offered) {
        return Math.max(0, Math.min(offered, maxPoints() - points));
    }
}
