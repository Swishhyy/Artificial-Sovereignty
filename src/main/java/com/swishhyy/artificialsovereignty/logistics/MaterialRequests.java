package com.swishhyy.artificialsovereignty.logistics;

import com.swishhyy.artificialsovereignty.construction.Materials;
import com.swishhyy.artificialsovereignty.economy.MaterialRequest;
import java.util.Comparator;
import java.util.Map;
import java.util.TreeMap;

/** Ordering and shortage arithmetic over a kingdom's material requests; Minecraft-free. */
public final class MaterialRequests {
    private MaterialRequests() {}

    /** The open request to work next: highest priority, then oldest, then by id; null when none is open. */
    public static String next(Map<String, MaterialRequest> requests) {
        return requests.entrySet().stream().filter(entry -> entry.getValue().remaining() > 0)
            .min(Comparator.<Map.Entry<String, MaterialRequest>>comparingInt(entry -> -entry.getValue().priority)
                .thenComparingLong(entry -> entry.getValue().createdDay).thenComparing(Map.Entry::getKey))
            .map(Map.Entry::getKey).orElse(null);
    }

    /** Remaining amounts of open requests by short item key. */
    public static Map<String, Integer> outstanding(Map<String, MaterialRequest> requests) {
        Map<String, Integer> needs = new TreeMap<>();
        requests.values().forEach(request -> {
            if (request.remaining() > 0) needs.merge(Materials.key(request.item), request.remaining(), Integer::sum);
        });
        return needs;
    }

    /** Per item, how much more is needed than the indexed storages hold (positive values only). */
    public static Map<String, Integer> shortages(Map<String, Integer> needs, Map<String, Integer> indexed) {
        Map<String, Integer> shortages = new TreeMap<>();
        needs.forEach((item, need) -> {
            int missing = need - indexed.getOrDefault(item, 0);
            if (missing > 0) shortages.put(item, missing);
        });
        return shortages;
    }

    /** Indexed items no project or request needs, largest first, at most {@code limit}. */
    public static Map<String, Integer> surplus(Map<String, Integer> needs, Map<String, Integer> indexed, int limit) {
        Map<String, Integer> surplus = new java.util.LinkedHashMap<>();
        indexed.entrySet().stream().filter(entry -> !needs.containsKey(entry.getKey()) && entry.getValue() > 0)
            .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
            .limit(limit).forEach(entry -> surplus.put(entry.getKey(), entry.getValue()));
        return surplus;
    }
}
