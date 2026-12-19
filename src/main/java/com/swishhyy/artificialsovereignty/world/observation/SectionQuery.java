package com.swishhyy.artificialsovereignty.world.observation;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Answers a "section:LABEL" knowledge query with that observation section in full, so a section
 * the observation budget left out stays reachable. Server thread, read-only.
 */
public final class SectionQuery {
    private SectionQuery() {}

    /** Empty when the term is not a section query; otherwise the section or why it is unknown. */
    public static Optional<String> answer(String term, Supplier<ObservationContext> context) {
        if (term == null || !term.strip().toLowerCase(java.util.Locale.ROOT).startsWith(ObservationBudget.SECTION_QUERY)) return Optional.empty();
        String label = term.strip().substring(ObservationBudget.SECTION_QUERY.length()).strip();
        return Optional.of(ObservationSections.section(context.get(), label)
            .map(text -> ObservationBudget.SECTION_QUERY + label + ": " + text)
            .orElse(ObservationBudget.SECTION_QUERY + label + ": unknown section; labels: " + String.join(", ", ObservationSections.labels())));
    }
}
