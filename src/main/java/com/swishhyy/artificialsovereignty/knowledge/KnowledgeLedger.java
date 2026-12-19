package com.swishhyy.artificialsovereignty.knowledge;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The kingdom's bounded store of facts it has looked up: the most recently confirmed answers survive,
 * the least recently used are evicted. Persisted with the kingdom and rendered as "known facts".
 */
public final class KnowledgeLedger {
    public static final int MAX_FACTS = 32;
    public static final int MAX_FACT = 240;

    public record Fact(String term, String answer, long day) {}

    private List<Fact> facts = new ArrayList<>();

    /** Records or refreshes a fact; a repeated term moves to the most recent position. */
    public void remember(String term, String answer, long day) {
        if (term == null || term.isBlank() || answer == null || answer.isBlank()) return;
        facts().removeIf(fact -> fact.term().equals(term));
        facts().add(new Fact(term, answer.length() > MAX_FACT ? answer.substring(0, MAX_FACT) : answer, day));
        while (facts().size() > MAX_FACTS) facts().removeFirst();
    }

    public boolean knows(String term) {
        return facts().stream().anyMatch(fact -> fact.term().equals(term));
    }

    public List<Fact> facts() {
        if (facts == null) facts = new ArrayList<>();
        return facts;
    }

    /** Newest first, one per line, within {@code budget} characters, leaving out facts {@code shown} elsewhere. */
    public String render(int budget, Predicate<Fact> shown) {
        StringBuilder text = new StringBuilder();
        for (int index = facts().size() - 1; index >= 0; index--) {
            Fact fact = facts().get(index);
            if (shown.test(fact)) continue;
            String line = "(day " + fact.day() + ") " + fact.answer();
            if (text.length() + line.length() + 1 > budget) break;
            text.append(line).append('\n');
        }
        return text.toString().strip();
    }
}
