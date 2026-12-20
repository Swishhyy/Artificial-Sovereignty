package com.swishhyy.artificialsovereignty.farming;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** A kingdom's named fields, production and consumption history and last livestock sighting. Minecraft-free. */
public final class FarmingRecord {
    public static final int MAX_FIELDS = 16;
    static final int MAX_HERDS = 16;

    public Map<String, FarmField> fields = new LinkedHashMap<>();
    public ProductionLedger ledger = new ProductionLedger();
    /** Animals seen near the King and loaded citizens at the last census, by species. */
    public Map<String, Herd> herds = new TreeMap<>();
    public long herdDay = -1;

    /** Adults, young and leashed animals of one species. */
    public static final class Herd {
        public int adults, young, leashed;
    }

    public Map<String, FarmField> fields() {
        if (fields == null) fields = new LinkedHashMap<>();
        return fields;
    }

    public ProductionLedger ledger() {
        if (ledger == null) ledger = new ProductionLedger();
        return ledger;
    }

    /** Replaces the census with animals counted now; at most {@link #MAX_HERDS} species are kept. */
    public void census(long day, Map<String, Herd> counted) {
        herds = new TreeMap<>();
        counted.entrySet().stream().limit(MAX_HERDS).forEach(entry -> herds.put(entry.getKey(), entry.getValue()));
        herdDay = day;
    }

    public String renderFields(long today) {
        return fields().entrySet().stream().map(entry -> entry.getKey() + " " + entry.getValue().describe(today))
            .collect(Collectors.joining("; "));
    }

    public String renderHerds() {
        if (herdDay < 0) return null;
        if (herds == null || herds.isEmpty()) return "no animals seen near your King or loaded citizens on day " + herdDay;
        return "seen within 16 blocks of your King or loaded citizens on day " + herdDay + ": " + herds.entrySet().stream()
            .map(entry -> entry.getKey() + " " + entry.getValue().adults + " adult" + (entry.getValue().young > 0 ? ", " + entry.getValue().young + " young" : "")
                + (entry.getValue().leashed > 0 ? ", " + entry.getValue().leashed + " leashed" : ""))
            .collect(Collectors.joining("; "));
    }
}
