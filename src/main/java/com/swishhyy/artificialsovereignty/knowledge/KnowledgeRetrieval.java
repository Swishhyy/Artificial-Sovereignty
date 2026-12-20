package com.swishhyy.artificialsovereignty.knowledge;

import com.swishhyy.artificialsovereignty.memory.MemoryEvent;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Picks the knowledge queries most relevant to what the kingdom is doing right now, so facts arrive
 * without the King asking: recent failed actions and shortages first, then materials its projects
 * and tasks still lack, then resources it has just discovered. Minecraft-free; the world layer
 * answers the chosen terms.
 */
public final class KnowledgeRetrieval {
    public static final int MAX_TERMS = 4;
    /** Discoveries this many days old or newer count as new. */
    public static final long NEW_DISCOVERY_DAYS = 1;
    /** Failure summaries are written as "uuid failed action {key=value, ...}". */
    private static final Pattern FAILURE = Pattern.compile("failed ([a-z_]+) \\{(.*)}");
    private static final Pattern ARGUMENT = Pattern.compile("([a-z_]+)=([^,}]+)");
    /** Failed-action argument names that name a registry object, and the query that explains it. */
    private static final Map<String, String> ARGUMENT_QUERIES = Map.of(
        "item", "recipe", "output", "recipe", "base", "recipe", "addition", "recipe",
        "block", "tool", "species", "animal");
    /** The brew primitive names its ingredient, bottle or fuel as item=. */
    private static final String BREW_ACTION = "brew";
    /** Upkeep shortages are always bread in this mod. */
    private static final String UPKEEP_TERM = "recipe:bread";

    /** A resource sighting: {@code ore} sightings ask how to harvest it, anything else what it is. */
    public record Discovery(String block, boolean ore, long firstSeenDay) {}

    private KnowledgeRetrieval() {}

    /**
     * @param events newest last, as kept by kingdom memory
     * @param missing items still needed by projects and open tasks beyond known stock
     * @param known terms whose answers the King already holds
     */
    public static List<String> terms(List<MemoryEvent> events, Map<String, Integer> missing, List<Discovery> discoveries,
                                     long today, Predicate<String> known) {
        Set<String> terms = new LinkedHashSet<>();
        for (int index = events.size() - 1; index >= 0; index--) {
            MemoryEvent event = events.get(index);
            if ("shortage".equals(event.category())) terms.add(UPKEEP_TERM);
            if ("action_failure".equals(event.category())) failureTerms(event.summary(), terms);
        }
        missing.forEach((item, count) -> { if (count > 0) terms.add("recipe:" + KnowledgeQuery.shortId(item)); });
        for (Discovery discovery : discoveries)
            if (today - discovery.firstSeenDay() <= NEW_DISCOVERY_DAYS)
                terms.add((discovery.ore() ? "tool:" : "block:") + discovery.block());
        return terms.stream().map(KnowledgeRetrieval::canonical).filter(Objects::nonNull).distinct()
            .filter(known.negate()).limit(MAX_TERMS).toList();
    }

    private static void failureTerms(String summary, Set<String> terms) {
        Matcher failure = FAILURE.matcher(summary);
        if (!failure.find()) return;
        Matcher argument = ARGUMENT.matcher(failure.group(2));
        while (argument.find()) {
            String key = argument.group(1);
            String query = BREW_ACTION.equals(failure.group(1)) && "item".equals(key) ? "brewing" : ARGUMENT_QUERIES.get(key);
            if (query != null) terms.add(query + ":" + argument.group(2).trim());
        }
    }

    /** The canonical query, or null for variables, positions and malformed values. */
    private static String canonical(String term) {
        try {
            return KnowledgeQuery.parse(term).map(KnowledgeQuery::term).orElse(null);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }
}
