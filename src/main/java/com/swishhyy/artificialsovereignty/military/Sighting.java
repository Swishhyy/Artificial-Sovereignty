package com.swishhyy.artificialsovereignty.military;

/** What one scout saw at one place: counts only, as a person standing there could tell. */
public record Sighting(long day, String by, int x, int z, String dimension, String summary) {
    public String describe() {
        return "day " + day + " " + by.substring(0, Math.min(8, by.length())) + " at " + x + "," + z + ": " + summary;
    }
}
