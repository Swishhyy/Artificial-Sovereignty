package com.swishhyy.artificialsovereignty.military;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A kingdom's persistent military organisation: squads and platoons, formal war declarations and aims,
 * field reports from its own citizens (alerts, intel, sieges), prisoners, accords it proposed and
 * territory moved by accords. Collections added after the first release start empty in older saves.
 */
public final class Military {
    public static final int MAX_COMBAT_RECORDS = 12;
    public static final int MAX_ALERTS = 6;
    public static final int MAX_INTEL = 8;
    public static final int MAX_PRISONERS = 16;
    public static final int MAX_ACCORDS = 8;
    public static final int MAX_AREAS = 8;
    private static final int MAX_RECORD_CHARACTERS = 160;

    public Map<String, Squad> squads = new LinkedHashMap<>();
    /** King id this kingdom formally declared war on, to the day of declaration. */
    public Map<String, Long> wars = new LinkedHashMap<>();
    /** Newest last; bounded. */
    public List<String> combat = new ArrayList<>();
    public Map<String, Platoon> platoons = new LinkedHashMap<>();
    /** King id to the stated aim of our war on that King; shown to both sides. */
    public Map<String, String> warAims = new LinkedHashMap<>();
    public List<Alert> alerts = new ArrayList<>();
    public List<Sighting> intel = new ArrayList<>();
    /** Target King id to our siege of its claim. */
    public Map<String, Siege> sieges = new LinkedHashMap<>();
    /** Prisoner UUID to its record. */
    public Map<String, Prisoner> prisoners = new LinkedHashMap<>();
    /** Accords this kingdom proposed, by accord id. */
    public Map<String, Accord> accords = new LinkedHashMap<>();
    public List<Area> annexed = new ArrayList<>();
    public List<Area> ceded = new ArrayList<>();

    /** Name of the squad listing this citizen, or null. */
    public String squadOf(String uuid) {
        for (var entry : squads.entrySet())
            if (entry.getValue().members().contains(uuid)) return entry.getKey();
        return null;
    }

    /** Name of the platoon containing this squad, or null. */
    public String platoonOf(String squad) {
        for (var entry : platoons.entrySet())
            if (entry.getValue().squads().contains(squad)) return entry.getKey();
        return null;
    }

    public void recordCombat(long day, String outcome) {
        String text = "day " + day + ": " + outcome;
        combat.add(text.length() > MAX_RECORD_CHARACTERS ? text.substring(0, MAX_RECORD_CHARACTERS) : text);
        while (combat.size() > MAX_COMBAT_RECORDS) combat.removeFirst();
    }

    /** Adds an alert, replacing the same citizen's older one and dropping expired ones. */
    public void raise(Alert alert) {
        alerts.removeIf(old -> old.by().equals(alert.by()) || !old.live(alert.tick()));
        alerts.add(alert);
        while (alerts.size() > MAX_ALERTS) alerts.removeFirst();
    }

    /** Newest live alert, or null when none. */
    public Alert latestAlert(long now) {
        for (int i = alerts.size() - 1; i >= 0; i--) if (alerts.get(i).live(now)) return alerts.get(i);
        return null;
    }

    public void report(Sighting sighting) {
        intel.add(sighting);
        while (intel.size() > MAX_INTEL) intel.removeFirst();
    }

    /** Drops the oldest closed accords so at most {@link #MAX_ACCORDS} are kept. */
    public void keep(Accord accord) {
        accords.put(accord.id, accord);
        var closed = accords.values().stream().filter(old -> old.status != Accord.Status.PROPOSED).map(old -> old.id).toList();
        for (int i = 0; accords.size() > MAX_ACCORDS && i < closed.size(); i++) accords.remove(closed.get(i));
    }
}
