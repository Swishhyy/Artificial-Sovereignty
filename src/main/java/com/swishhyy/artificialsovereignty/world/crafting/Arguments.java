package com.swishhyy.artificialsovereignty.world.crafting;

import java.util.Map;

/** Bounded parsing of King-authored primitive arguments; malformed values are argument errors. */
final class Arguments {
    private Arguments() {}

    static int integer(Map<String, String> arguments, String key, int fallback, int min, int max) {
        String raw = arguments.get(key);
        if (raw == null) return fallback;
        String range = key + " must be an integer " + min + "-" + max;
        int value;
        try {
            value = Integer.parseInt(raw.trim());
        } catch (NumberFormatException malformed) {
            throw new IllegalArgumentException(range, malformed);
        }
        if (value < min || value > max) throw new IllegalArgumentException(range);
        return value;
    }

    static String required(Map<String, String> arguments, String key, String hint) {
        String value = arguments.get(key);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing " + key + ": " + hint);
        return value.trim();
    }

    /** Untrusted display text: control and formatting characters are dropped and the length is capped. */
    static String text(String raw, int maxLength) {
        StringBuilder clean = new StringBuilder();
        raw.codePoints().filter(c -> !Character.isISOControl(c) && c != '\u00a7').limit(maxLength).forEach(clean::appendCodePoint);
        return clean.toString().trim();
    }
}
