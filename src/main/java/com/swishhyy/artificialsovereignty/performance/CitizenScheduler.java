package com.swishhyy.artificialsovereignty.performance;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Spreads citizen updates across ticks under a per-tick budget. Citizens past their due tick run
 * most-overdue first, so a citizen deferred by the budget runs on the next tick instead of
 * waiting another interval. Idle citizens sleep longer but wake as soon as they have work.
 * Runtime-only: not persisted.
 */
public final class CitizenScheduler {
    private record Slot(long dueTick, SimulationTier tier, boolean idle) {}

    private final Map<String, Slot> slots = new HashMap<>();

    public List<String> due(Set<String> citizens, long now, int budget, int spreadTicks) {
        return due(citizens, now, budget, spreadTicks, citizen -> false);
    }

    /**
     * Citizens to update now, at most {@code budget}. Unknown citizens get a stable first due tick
     * within {@code spreadTicks} so they do not all fire together; citizens no longer present are forgotten.
     * A citizen put to sleep while idle is due at once when {@code idle} no longer holds for it.
     */
    public List<String> due(Set<String> citizens, long now, int budget, int spreadTicks, Predicate<String> idle) {
        slots.keySet().retainAll(citizens);
        List<Map.Entry<String, Slot>> ready = new ArrayList<>();
        for (String id : citizens) {
            Slot slot = slots.computeIfAbsent(id, key -> new Slot(now + Math.floorMod(key.hashCode(), spreadTicks), null, false));
            if (slot.idle() && !idle.test(id)) {
                slot = new Slot(now, slot.tier(), false);
                slots.put(id, slot);
            }
            if (slot.dueTick() <= now) ready.add(Map.entry(id, slot));
        }
        ready.sort(Comparator.comparingLong((Map.Entry<String, Slot> entry) -> entry.getValue().dueTick())
            .thenComparing(Map.Entry::getKey));
        return ready.stream().limit(budget).map(Map.Entry::getKey).toList();
    }

    public void ran(String id, long now, int interval, SimulationTier tier) {
        ran(id, now, interval, tier, false);
    }

    public void ran(String id, long now, int interval, SimulationTier tier, boolean idle) {
        slots.put(id, new Slot(now + interval, tier, idle));
    }

    /** Citizens by their tier at their last update; citizens not yet updated are omitted. */
    public Map<SimulationTier, Integer> tierCounts() {
        Map<SimulationTier, Integer> counts = new EnumMap<>(SimulationTier.class);
        for (SimulationTier tier : SimulationTier.values()) counts.put(tier, 0);
        for (Slot slot : slots.values()) if (slot.tier() != null) counts.merge(slot.tier(), 1, Integer::sum);
        return counts;
    }

    public int sleeping() {
        return (int) slots.values().stream().filter(Slot::idle).count();
    }

    public int tracked() { return slots.size(); }

    public void clear() { slots.clear(); }
}
