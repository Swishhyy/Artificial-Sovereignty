package com.swishhyy.artificialsovereignty.chat;

/** Text rules for short chat lines: one line, bounded length, a stable color per King. */
public final class ChatText {
    /** Longest chat body; the full text stays in the panel journal and the hover tooltip. */
    public static final int MAX_CHAT_CHARS = 120;
    static final String ELLIPSIS = "...";
    /**
     * Readable chat colors (RGB) for King names. Red, orange and gray are left out because they mark
     * errors, warnings and routine events.
     */
    private static final int[] KING_COLORS = {0x55FF55, 0x5555FF, 0xFF55FF, 0x00AAAA, 0x00AA00, 0xAA00AA, 0x55AAFF, 0xAAFF55};

    private ChatText() {}

    /** Collapses whitespace and line breaks, then cuts to {@code maxChars} with an ellipsis. */
    public static String compact(String text, int maxChars) {
        if (maxChars <= ELLIPSIS.length()) throw new IllegalArgumentException("maxChars must exceed the ellipsis");
        String single = singleLine(text);
        return single.length() <= maxChars ? single : single.substring(0, maxChars - ELLIPSIS.length()).stripTrailing() + ELLIPSIS;
    }

    /** Whether {@link #compact} would cut this text. */
    public static boolean isCut(String text, int maxChars) {
        return singleLine(text).length() > maxChars;
    }

    private static String singleLine(String text) {
        return text == null ? "" : text.strip().replaceAll("\\s+", " ");
    }

    /** The same RGB color for a King ID every time, so players learn which King is speaking. */
    public static int kingColor(String kingId) {
        return KING_COLORS[Math.floorMod(kingId == null ? 0 : kingId.hashCode(), KING_COLORS.length)];
    }
}
