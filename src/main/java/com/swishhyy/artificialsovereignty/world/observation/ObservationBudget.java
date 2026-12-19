package com.swishhyy.artificialsovereignty.world.observation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Fits the rendered observation sections into a total character budget. Lowest-priority sections go
 * first (later-registered before earlier at equal priority); a section that only needs shortening
 * is trimmed instead of dropped. The result names every section left out or trimmed and tells the
 * King how to read one in full. Minecraft-free.
 */
public final class ObservationBudget {
    /** Knowledge query prefix that returns one observation section in full. */
    public static final String SECTION_QUERY = "section:";
    /** A section would be cut shorter than this, it is dropped instead of trimmed. */
    static final int MIN_TRIMMED_CHARACTERS = 200;
    static final String TRIMMED_MARK = " [trimmed]";

    /** Most important first; sections without a listed priority are NORMAL. */
    public enum Priority { ESSENTIAL, HIGH, NORMAL, LOW }

    public record Rendered(String label, String text, Priority priority) {}

    private ObservationBudget() {}

    /** "; label: text" pairs in registration order, followed by a note on what was left out. */
    public static String fit(List<Rendered> sections, int budget) {
        String[] texts = sections.stream().map(Rendered::text).toArray(String[]::new);
        List<String> dropped = new ArrayList<>();
        List<String> trimmed = new ArrayList<>();
        List<Integer> order = IntStream.range(0, sections.size()).boxed()
            .sorted(Comparator.comparing((Integer index) -> sections.get(index).priority()).reversed()
                .thenComparing(Comparator.<Integer>reverseOrder()))
            .toList();
        for (int index : order) {
            if (length(sections, texts, dropped, trimmed) <= budget) break;
            String label = sections.get(index).label();
            trimmed.add(label);
            int over = length(sections, texts, dropped, trimmed) - budget;
            int keep = texts[index].length() - over - TRIMMED_MARK.length();
            if (keep >= MIN_TRIMMED_CHARACTERS) {
                texts[index] = texts[index].substring(0, keep) + TRIMMED_MARK;
            } else {
                trimmed.remove(trimmed.size() - 1);
                dropped.add(label);
                texts[index] = null;
            }
        }
        return body(sections, texts) + note(dropped, trimmed);
    }

    private static int length(List<Rendered> sections, String[] texts, List<String> dropped, List<String> trimmed) {
        return body(sections, texts).length() + note(dropped, trimmed).length();
    }

    private static String body(List<Rendered> sections, String[] texts) {
        StringBuilder text = new StringBuilder();
        for (int index = 0; index < texts.length; index++)
            if (texts[index] != null) text.append("; ").append(sections.get(index).label()).append(": ").append(texts[index]);
        return text.toString();
    }

    private static String note(List<String> dropped, List<String> trimmed) {
        if (dropped.isEmpty() && trimmed.isEmpty()) return "";
        StringBuilder text = new StringBuilder("; observation budget: ");
        if (!dropped.isEmpty()) text.append("left out ").append(String.join(", ", dropped));
        if (!trimmed.isEmpty()) text.append(dropped.isEmpty() ? "" : "; ").append("trimmed ").append(String.join(", ", trimmed));
        return text.append(". Read one in full with knowledge \"").append(SECTION_QUERY).append("LABEL\"").toString();
    }
}
