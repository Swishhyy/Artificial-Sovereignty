package com.swishhyy.artificialsovereignty.construction;

import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.logistics.StorageRegistry;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A kingdom's construction projects, registered storage and settlement plan (zones and outposts);
 * null in saves made before they existed, and zones/outposts are null in saves made before those.
 */
public final class ConstructionRecords {
    public static final int MAX_PROJECTS = 16;
    public static final int MAX_ZONES = 32;

    public Map<String, ConstructionProject> projects = new LinkedHashMap<>();
    public StorageRegistry storage = new StorageRegistry();
    public Map<String, Zone> zones;
    public Map<String, Outpost> outposts;

    public StorageRegistry storage() {
        if (storage == null) storage = new StorageRegistry();
        return storage;
    }

    public Map<String, Zone> zones() {
        if (zones == null) zones = new LinkedHashMap<>();
        return zones;
    }

    public Map<String, Outpost> outposts() {
        if (outposts == null) outposts = new LinkedHashMap<>();
        return outposts;
    }

    /** Whether a column lies in one of these outposts, with radii capped by the current server limit. */
    public static boolean inOutpost(ConstructionRecords records, int x, int z) {
        if (records == null || records.outposts == null) return false;
        int cap = ConstructionSettings.active().maxOutpostRadius();
        for (Outpost outpost : records.outposts.values())
            if (Government.contains(outpost.x(), outpost.z(), x, z, Math.min(outpost.radius(), cap))) return true;
        return false;
    }

    public String summary() {
        StringBuilder text = new StringBuilder();
        for (ConstructionProject project : projects.values()) {
            if (!text.isEmpty()) text.append("; ");
            text.append(project.summary());
        }
        return text.toString();
    }

    /** Outposts and zones for the King's settlement section. */
    public String settlementSummary() {
        StringBuilder text = new StringBuilder();
        if (outposts != null && !outposts.isEmpty()) {
            text.append("outposts: ");
            outposts.forEach((name, outpost) -> text.append(outpost.summary(name)).append("; "));
        }
        if (zones != null && !zones.isEmpty()) {
            text.append("zones: ");
            zones.forEach((name, zone) -> text.append(zone.summary(name)).append("; "));
        }
        return text.toString();
    }
}
