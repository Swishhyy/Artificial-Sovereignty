package com.swishhyy.artificialsovereignty.performance;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Spreads citizen updates across ticks under a per-tick budget. Citizens past their due tick run
 * most-overdue first, so a citizen deferred by the budget runs on the next tick instead of
 * waiting another interval. Runtime-only: not persisted.
 */
public final class CitizenScheduler {
    private record Slot(long dueTick, SimulationTier tier) {}

    private final Map<String, Slot> slots = new HashMap<>();

    /**
     * Citizens to update now, at most {@code budget}. Unknown citizens get a stable first due tick
     * within {@code spreadTicks} so they do not all fire together; citizens no longer present are forgotten.
     */
    public List<String> due(Set<String> citizens, long now, int budget, int spreadTicks) {
        slots.keySet().retainAll(citizens);
        List<Map.Entry<String, Slot>> ready = new ArrayList<>();
        for (String id : citizens) {
            Slot slot = slots.computeIfAbsent(id, key -> new Slot(now + Math.floorMod(key.hashCode(), spreadTicks), null));
            if (slot.dueTick() <= now) ready.add(Map.entry(id, slot));
        }
        ready.sort(Comparator.comparingLong((Map.Entry<String, Slot> entry) -> entry.getValue().dueTick())
            .thenComparing(Map.Entry::getKey));
        return ready.stream().limit(budget).map(Map.Entry::getKey).toList();
    }

    public void ran(String id, long now, int interval, SimulationTier tier) {
        slots.put(id, new Slot(now + interval, tier));
    }

    /** Citizens by their tier at their last update; citizens not yet updated are omitted. */
    public Map<SimulationTier, Integer> tierCounts() {
        Map<SimulationTier, Integer> counts = new EnumMap<>(SimulationTier.class);
        for (SimulationTier tier : SimulationTier.values()) counts.put(tier, 0);
        for (Slot slot : slots.values()) if (slot.tier() != null) counts.merge(slot.tier(), 1, Integer::sum);
        return counts;
    }

    public int tracked() { return slots.size(); }

    public void clear() { slots.clear(); }
}
