package com.swishhyy.artificialsovereignty.world.dimensions;

/** A portal the kingdom lit, found or walked through. Destination stays null until someone has traversed it. */
public final class KnownPortal {
    public String dimension;
    public int x, y, z;
    public String destination;
    public long firstSeenDay;
    public long lastSeenDay;
    public int uses;
    /** Portal block id, e.g. minecraft:end_portal; null in saves from before other portal kinds were recorded (nether). */
    public String kind;

    KnownPortal() {}

    KnownPortal(String dimension, int x, int y, int z, long day) {
        this.dimension = dimension;
        this.firstSeenDay = day;
        see(x, y, z, day);
    }

    void see(int x, int y, int z, long day) {
        this.x = x;
        this.y = y;
        this.z = z;
        lastSeenDay = Math.max(lastSeenDay, day);
    }

    boolean near(String dimension, int x, int y, int z, int distance) {
        return this.dimension.equals(dimension) && Math.abs(this.x - x) <= distance
            && Math.abs(this.y - y) <= distance && Math.abs(this.z - z) <= distance;
    }
}
