package com.swishhyy.artificialsovereignty.knowledge;

import java.util.ArrayList;
import java.util.List;

/**
 * The answers to one decision's knowledge queries, kept within the King's note budget. An answer
 * that no longer fits is not cut mid-way: its query is named so the King can ask again next review.
 * Minecraft-free.
 */
public final class KnowledgeNotes {
    public static final int MAX_CHARACTERS = 5000;
    /** Room kept for the closing list of unanswered queries (eight queries of up to 80 characters). */
    static final int UNANSWERED_RESERVE = 800;

    private final StringBuilder text = new StringBuilder();
    private final List<String> unanswered = new ArrayList<>();

    public void add(String term, String answer) {
        String line = answer.strip() + '\n';
        if (text.length() + line.length() > MAX_CHARACTERS - UNANSWERED_RESERVE) unanswered.add(term);
        else text.append(line);
    }

    public String render() {
        if (unanswered.isEmpty()) return text.toString();
        return text + "Not answered for length (ask again next review): " + String.join(", ", unanswered);
    }
}
