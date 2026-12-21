package com.swishhyy.artificialsovereignty.world.loading;

/** Where a body was last seen loaded: enough to bring its chunk back after a restart. Saved with the kingdom. */
public final class LastSeen {
    public String dimension;
    public int x;
    public int z;

    public LastSeen() {}

    public LastSeen(String dimension, int x, int z) {
        this.dimension = dimension;
        this.x = x;
        this.z = z;
    }

    /** True when block x,z lies more than {@code radius} chunks (in x or z) from this spot's chunk, or elsewhere. */
    public boolean farFrom(String otherDimension, int blockX, int blockZ, int radius) {
        if (!dimension.equals(otherDimension)) return true;
        return Math.max(Math.abs((x >> 4) - (blockX >> 4)), Math.abs((z >> 4) - (blockZ >> 4))) > radius;
    }
}
