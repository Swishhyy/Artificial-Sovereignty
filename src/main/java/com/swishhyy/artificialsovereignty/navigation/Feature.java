package com.swishhyy.artificialsovereignty.navigation;

/** Something a kingdom's entity actually saw, at the representative position of its latest sighting. */
public final class Feature {
    public FeatureKind kind;
    public String detail;
    public int x, y, z;
    public String dimension;
    public long firstSeenDay;
    public long lastSeenDay;
    public int sightings;
    /** King whose envoy reported this feature; null (and absent in older saves) for the kingdom's own sightings. */
    public String source;

    Feature() {}

    Feature(FeatureKind kind, String detail, int x, int y, int z, String dimension, long day) {
        this.kind = kind;
        this.detail = detail;
        this.dimension = dimension;
        this.firstSeenDay = day;
        see(x, y, z, day);
    }

    /** A copy received from another kingdom, keeping the reporter's age of the sighting. */
    static Feature reported(Feature original, String reporter) {
        Feature copy = new Feature(original.kind, original.detail, original.x, original.y, original.z, original.dimension, original.lastSeenDay);
        copy.firstSeenDay = original.firstSeenDay;
        copy.source = reporter;
        return copy;
    }

    void see(int x, int y, int z, long day) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.lastSeenDay = Math.max(lastSeenDay, day);
        sightings++;
    }

    boolean sameAs(FeatureKind kind, String detail, int x, int z, String dimension) {
        return this.kind == kind && this.detail.equals(detail) && this.dimension.equals(dimension)
            && Math.hypot(this.x - x, this.z - z) <= kind.mergeRadius;
    }
}
