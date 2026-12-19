package com.swishhyy.artificialsovereignty.world.gathering;

/** Durability arithmetic for tools, reported to the King and used by tool selection. Minecraft-free. */
public final class ToolWear {
    /** A tool with this many uses left or fewer is treated as about to break. */
    public static final int NEARLY_BROKEN_USES = 5;

    private ToolWear() {}

    public static int percentLeft(int damage, int maxDamage) {
        if (maxDamage <= 0) return 100;
        return Math.max(0, (maxDamage - damage) * 100 / maxDamage);
    }

    public static boolean nearlyBroken(int usesLeft, boolean damageable) {
        return damageable && usesLeft <= NEARLY_BROKEN_USES;
    }

    /** Text such as "iron_pickaxe 40% (100/250)" for a damageable item; null for anything else. */
    public static String describe(String itemPath, int damage, int maxDamage) {
        if (maxDamage <= 0) return null;
        return itemPath + " " + percentLeft(damage, maxDamage) + "% (" + (maxDamage - damage) + "/" + maxDamage + ")";
    }
}
