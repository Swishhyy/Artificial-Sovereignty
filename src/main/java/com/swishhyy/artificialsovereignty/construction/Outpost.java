package com.swishhyy.artificialsovereignty.construction;

/**
 * A secondary claim (outpost, camp, second settlement) in the King's dimension: a square of the given
 * radius around x,z, tested like the main claim.
 */
public record Outpost(int x, int z, int radius, String purpose, long foundedDay) {
    /** Whether two claim squares share at least one column. */
    public static boolean overlaps(int x1, int z1, int radius1, int x2, int z2, int radius2) {
        long reach = (long) radius1 + radius2;
        return Math.abs((long) x1 - x2) <= reach && Math.abs((long) z1 - z2) <= reach;
    }

    public String summary(String name) {
        return name + " at " + x + "," + z + " radius " + radius + (purpose == null ? "" : " (" + purpose + ")") + " since day " + foundedDay;
    }
}
