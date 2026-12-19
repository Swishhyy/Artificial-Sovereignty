package com.swishhyy.artificialsovereignty.military;

/**
 * A piece of territory moved between kingdoms by an accord, secession or merger: like a claim, a square of
 * half-width {@code radius} around x,z. {@code other} is the other party.
 */
public record Area(int x, int z, int radius, String dimension, String other) {
    public boolean contains(String dimension, int x, int z) {
        return this.dimension.equals(dimension) && Math.abs((long) x - this.x) <= radius && Math.abs((long) z - this.z) <= radius;
    }
}
