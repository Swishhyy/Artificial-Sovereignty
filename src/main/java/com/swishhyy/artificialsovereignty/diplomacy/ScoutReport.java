package com.swishhyy.artificialsovereignty.diplomacy;

/**
 * What one scout saw of a foreign kingdom from where it stood: counts of that kingdom's citizens
 * and armed citizens in line of sight, whether its King was among them, and containers and beds
 * nearby when the scout stood inside that kingdom's claim. Never more than the scout could see.
 */
public record ScoutReport(long day, int x, int z, String dimension, int citizens, int armed, Integer kingX, Integer kingZ,
                          int containers, int beds, int players) {
    public String summary(long today) {
        return citizens + " citizens (" + armed + " armed)" + (kingX == null ? "" : ", King at " + kingX + "," + kingZ)
            + (containers + beds == 0 ? "" : ", " + containers + " containers and " + beds + " beds nearby")
            + (players == 0 ? "" : ", " + players + " players") + " seen from " + x + "," + z
            + ("minecraft:overworld".equals(dimension) ? "" : " in " + dimension) + " " + (today - day) + "d ago";
    }
}
