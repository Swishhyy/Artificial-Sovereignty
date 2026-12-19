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

    /** An answer longer than the whole budget is clipped rather than deferred, provided this much room is left. */
    static final int MIN_CLIPPED_CHARACTERS = 400;
    static final String CLIPPED_MARK = " [cut for length]";

    private final StringBuilder text = new StringBuilder();
    private final List<String> unanswered = new ArrayList<>();

    public void add(String term, String answer) {
        String line = answer.strip() + '\n';
        int room = MAX_CHARACTERS - UNANSWERED_RESERVE - text.length();
        if (line.length() <= room) text.append(line);
        // Deferring an answer that can never fit would leave it unanswerable for good.
        else if (line.length() > MAX_CHARACTERS - UNANSWERED_RESERVE && room >= MIN_CLIPPED_CHARACTERS)
            text.append(line, 0, room - CLIPPED_MARK.length() - 1).append(CLIPPED_MARK).append('\n');
        else unanswered.add(term);
    }

    public String render() {
        if (unanswered.isEmpty()) return text.toString();
        return text + "Not answered for length (ask again next review): " + String.join(", ", unanswered);
    }
}
