package com.swishhyy.artificialsovereignty.navigation;

/** A horizontal block column. */
public record Point(int x, int z) {
    public double distanceTo(Point other) {
        return Math.hypot(other.x - x, other.z - z);
    }
}
