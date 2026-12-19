package com.swishhyy.artificialsovereignty.construction;

import java.util.Map;

/** Enforces the King's own settlement plan on project orders. Minecraft-free. */
public final class ZoneRules {
    private ZoneRules() {}

    /**
     * Rejects a project that touches a no_build zone, a non-path project that touches a road zone, and a
     * project that names a district or lot it does not fit inside.
     */
    public static void check(String project, Iterable<int[]> columns, Map<String, Zone> zones, String zoneName, boolean path) {
        Zone own = null;
        if (zoneName != null) {
            own = zones.get(zoneName);
            if (own == null) throw new IllegalArgumentException("Project " + project + ": unknown zone " + zoneName + "; known: " + zones.keySet());
            if (!own.kind().equals("district") && !own.kind().equals("lot"))
                throw new IllegalArgumentException("Project " + project + ": zone " + zoneName + " is a " + own.kind() + ", not a district or lot");
        }
        for (int[] column : columns) {
            int x = column[0], z = column[1];
            if (own != null && !own.contains(x, z))
                throw new IllegalArgumentException("Project " + project + " reaches " + x + "," + z + ", outside its zone " + zoneName);
            for (var entry : zones.entrySet()) {
                Zone zone = entry.getValue();
                if (!zone.contains(x, z)) continue;
                if (zone.kind().equals("no_build"))
                    throw new IllegalArgumentException("Project " + project + " reaches " + x + "," + z + " in no_build zone " + entry.getKey());
                if (zone.kind().equals("road") && !path)
                    throw new IllegalArgumentException("Project " + project + " reaches " + x + "," + z + " in road zone " + entry.getKey()
                        + "; only path projects may build there");
            }
        }
    }
}
