package com.swishhyy.artificialsovereignty.governance;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Per kingdom: completed retaliations per player for the current game day, and where the kingdom's people last saw
 * each player. Bounded; Minecraft-free.
 */
public final class RetaliationLog {
    public static final int MAX_SIGHTINGS = 64;
    /** How long a sighting is good enough to follow (ten minutes of game time). */
    public static final long SIGHTING_TICKS = 12_000;

    public static final class Sighting {
        public String name;
        public int x, y, z;
        public String dimension;
        public long tick;
    }

    public long day = -1;
    public Map<String, Integer> today = new LinkedHashMap<>();
    public Map<String, Sighting> sightings = new LinkedHashMap<>();

    /** Retaliations already carried out against the player today. */
    public int count(String playerUuid, long currentDay) {
        if (currentDay != day) return 0;
        return today.getOrDefault(playerUuid, 0);
    }

    public void record(String playerUuid, long currentDay) {
        if (currentDay != day) {
            day = currentDay;
            today.clear();
        }
        today.merge(playerUuid, 1, Integer::sum);
    }

    public void saw(String playerUuid, String name, int x, int y, int z, String dimension, long tick) {
        Sighting sighting = sightings.remove(playerUuid);
        if (sighting == null) sighting = new Sighting();
        sighting.name = name;
        sighting.x = x;
        sighting.y = y;
        sighting.z = z;
        sighting.dimension = dimension;
        sighting.tick = tick;
        sightings.put(playerUuid, sighting);
        while (sightings.size() > MAX_SIGHTINGS) sightings.remove(sightings.keySet().iterator().next());
    }

    /** The latest sighting still fresh at {@code now}, or null. */
    public Sighting fresh(String playerUuid, long now) {
        Sighting sighting = sightings.get(playerUuid);
        return sighting == null || now - sighting.tick > SIGHTING_TICKS ? null : sighting;
    }
}
