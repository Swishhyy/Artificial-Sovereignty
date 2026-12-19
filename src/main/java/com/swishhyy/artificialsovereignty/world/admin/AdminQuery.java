package com.swishhyy.artificialsovereignty.world.admin;

import com.swishhyy.artificialsovereignty.network.AdminPage;
import java.util.regex.Pattern;

/** A validated panel page request. Every request from a client is parsed through {@link #of}. */
public record AdminQuery(AdminPage page, String king, int offset, String text, String category) {
    /** Deepest row a client may page to; larger lists are not browsable from the panel. */
    public static final int MAX_OFFSET = 10_000;
    public static final int MAX_TEXT_CHARS = 64;
    public static final AdminQuery OPENING = new AdminQuery(AdminPage.DASHBOARD, "", 0, "", "");
    private static final Pattern IDENTIFIER = Pattern.compile("[a-zA-Z0-9_-]{0,40}");

    /** @throws IllegalArgumentException when any field is out of bounds */
    public static AdminQuery of(String page, String king, int offset, String text, String category) {
        AdminPage parsed = AdminPage.parse(page);
        if (king == null || !IDENTIFIER.matcher(king).matches()) throw new IllegalArgumentException("Invalid King ID");
        if (offset < 0 || offset > MAX_OFFSET) throw new IllegalArgumentException("Offset out of range");
        if (text == null || text.length() > MAX_TEXT_CHARS || text.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Invalid filter text");
        if (category == null || !IDENTIFIER.matcher(category).matches()) throw new IllegalArgumentException("Invalid category");
        return new AdminQuery(parsed, king, offset, text.strip(), category);
    }
}
