package com.swishhyy.artificialsovereignty.world.succession;

import com.swishhyy.artificialsovereignty.management.Department;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The ranked line of succession for one mode, and the choice it yields given which citizens are loaded.
 * Minecraft-free. Workers are kept in recruitment order, which is what "longest serving" means here.
 */
public record SuccessionLine(List<String> order, boolean waitForFirst) {
    /** Default title of a citizen the King never titled. */
    static final String DEFAULT_TITLE = "Citizen";
    private static final long SEED_MULTIPLIER = 1_000_003L;

    /** WAIT: the preferred successor is unloaded but others are loaded, so the fallback clock runs. HOLD: nobody is loaded. */
    public enum Outcome { PROMOTE, WAIT, HOLD, COLLAPSE }

    /** {@code fallback} is true when the preferred successor was skipped because it stayed unloaded. */
    public record Choice(Outcome outcome, String heir, boolean fallback) {
        static final Choice WAIT = new Choice(Outcome.WAIT, null, false);
        static final Choice HOLD = new Choice(Outcome.HOLD, null, false);
        static final Choice COLLAPSE = new Choice(Outcome.COLLAPSE, null, false);
    }

    public static SuccessionLine of(SuccessionMode mode, String kingId, KingdomState kingdom) {
        List<String> workers = kingdom.workers.stream().map(worker -> worker.uuid).toList();
        return switch (mode) {
            case FIRST_AVAILABLE -> new SuccessionLine(workers, false);
            case LONGEST_SERVING -> new SuccessionLine(workers, true);
            case DESIGNATED_HEIR -> {
                String heir = kingdom.succession == null ? null : kingdom.succession.heir;
                yield heir != null && workers.contains(heir)
                    ? new SuccessionLine(first(List.of(heir), workers), true) : new SuccessionLine(workers, false);
            }
            case OFFICER -> {
                List<String> officers = officers(kingdom);
                yield new SuccessionLine(first(officers, workers), !officers.isEmpty());
            }
            case RANDOM -> {
                List<String> shuffled = new ArrayList<>(workers);
                Collections.sort(shuffled);
                Collections.shuffle(shuffled, new Random(kingId.hashCode() * SEED_MULTIPLIER + kingdom.generation));
                yield new SuccessionLine(shuffled, true);
            }
        };
    }

    /**
     * Never promotes an unloaded citizen. A preferred successor is awaited for up to {@code maxPendingTicks};
     * after that the first loaded citizen in line is chosen. When every citizen is unloaded the kingdom holds,
     * and the caller should not count that time toward the wait, so a reload does not skip the preferred heir.
     */
    public Choice choose(Predicate<String> loaded, long waitedTicks, long maxPendingTicks) {
        if (order.isEmpty()) return Choice.COLLAPSE;
        String preferred = order.getFirst();
        String firstLoaded = order.stream().filter(loaded).findFirst().orElse(null);
        if (firstLoaded == null) return Choice.HOLD;
        if (waitForFirst && waitedTicks < maxPendingTicks && !firstLoaded.equals(preferred)) return Choice.WAIT;
        return new Choice(Outcome.PROMOTE, firstLoaded, waitForFirst && !firstLoaded.equals(preferred));
    }

    /** Department officers, then citizens the King gave a title, in recruitment order. */
    private static List<String> officers(KingdomState kingdom) {
        Set<String> departmentOfficers = new HashSet<>();
        if (kingdom.management != null)
            for (Department department : kingdom.management.departments.values()) departmentOfficers.addAll(department.officers);
        List<String> ranked = new ArrayList<>();
        for (CitizenState worker : kingdom.workers) if (departmentOfficers.contains(worker.uuid)) ranked.add(worker.uuid);
        for (CitizenState worker : kingdom.workers)
            if (worker.title != null && !worker.title.isBlank() && !DEFAULT_TITLE.equals(worker.title.strip()) && !ranked.contains(worker.uuid)) ranked.add(worker.uuid);
        return ranked;
    }

    private static List<String> first(List<String> preferred, List<String> everyone) {
        Set<String> order = new LinkedHashSet<>(preferred);
        order.addAll(everyone);
        return List.copyOf(order);
    }
}
