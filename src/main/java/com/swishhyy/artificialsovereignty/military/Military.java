package com.swishhyy.artificialsovereignty.military;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A kingdom's persistent military organisation: squads, formal war declarations and recent combat. */
public final class Military {
    public static final int MAX_COMBAT_RECORDS = 12;
    private static final int MAX_RECORD_CHARACTERS = 160;

    public Map<String, Squad> squads = new LinkedHashMap<>();
    /** King id this kingdom formally declared war on, to the day of declaration. */
    public Map<String, Long> wars = new LinkedHashMap<>();
    /** Newest last; bounded. */
    public List<String> combat = new ArrayList<>();

    /** Name of the squad listing this citizen, or null. */
    public String squadOf(String uuid) {
        for (var entry : squads.entrySet())
            if (entry.getValue().members().contains(uuid)) return entry.getKey();
        return null;
    }

    public void recordCombat(long day, String outcome) {
        String text = "day " + day + ": " + outcome;
        combat.add(text.length() > MAX_RECORD_CHARACTERS ? text.substring(0, MAX_RECORD_CHARACTERS) : text);
        while (combat.size() > MAX_COMBAT_RECORDS) combat.removeFirst();
    }
}
