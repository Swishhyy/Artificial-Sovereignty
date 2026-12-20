package com.swishhyy.artificialsovereignty.world.admin;

import com.swishhyy.artificialsovereignty.network.AdminPage;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A validated panel page request. Every request from a client is parsed through {@link #of}.
 *
 * @param subject    row the page narrows to: a template ID on Templates, a citizen UUID on Journal; empty for none
 * @param importance journal importance filter: empty, {@code important} (notable or critical), or one level
 * @param fromDay    first game day shown by the journal, or {@link #NO_DAY}
 * @param toDay      last game day shown by the journal, or {@link #NO_DAY}
 */
public record AdminQuery(AdminPage page, String king, int offset, String text, String category,
                         String subject, String importance, int fromDay, int toDay) {
    /** Deepest row a client may page to; larger lists are not browsable from the panel. */
    public static final int MAX_OFFSET = 10_000;
    public static final int MAX_TEXT_CHARS = 64;
    public static final int NO_DAY = -1;
    public static final int MAX_DAY = 100_000_000;
    public static final Set<String> IMPORTANCE = Set.of("", "important", "routine", "notable", "critical");
    public static final AdminQuery OPENING = new AdminQuery(AdminPage.DASHBOARD, "", 0, "", "", "", "", NO_DAY, NO_DAY);
    private static final Pattern IDENTIFIER = Pattern.compile("[a-zA-Z0-9_-]{0,40}");
    private static final Pattern SUBJECT = Pattern.compile("[a-zA-Z0-9_-]{0,64}");

    /** @throws IllegalArgumentException when any field is out of bounds */
    public static AdminQuery of(String page, String king, int offset, String text, String category,
                                String subject, String importance, int fromDay, int toDay) {
        AdminPage parsed = AdminPage.parse(page);
        if (king == null || !IDENTIFIER.matcher(king).matches()) throw new IllegalArgumentException("Invalid King ID");
        if (offset < 0 || offset > MAX_OFFSET) throw new IllegalArgumentException("Offset out of range");
        if (text == null || text.length() > MAX_TEXT_CHARS || text.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Invalid filter text");
        if (category == null || !IDENTIFIER.matcher(category).matches()) throw new IllegalArgumentException("Invalid category");
        if (subject == null || !SUBJECT.matcher(subject).matches()) throw new IllegalArgumentException("Invalid subject");
        if (importance == null || !IMPORTANCE.contains(importance))
            throw new IllegalArgumentException("Importance must be one of " + IMPORTANCE.stream().sorted().toList());
        if (!day(fromDay) || !day(toDay) || (fromDay != NO_DAY && toDay != NO_DAY && fromDay > toDay))
            throw new IllegalArgumentException("Day range must be 0-" + MAX_DAY + " with from <= to");
        return new AdminQuery(parsed, king, offset, text.strip(), category, subject, importance, fromDay, toDay);
    }

    private static boolean day(int day) {
        return day == NO_DAY || (day >= 0 && day <= MAX_DAY);
    }
}
