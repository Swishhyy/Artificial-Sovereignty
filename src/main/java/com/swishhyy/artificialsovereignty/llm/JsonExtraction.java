package com.swishhyy.artificialsovereignty.llm;

/** Finds the decision object in model output wrapped in markdown fences or surrounding prose. */
public final class JsonExtraction {
    public static final int MAX_RAW_CHARACTERS = 64_000;

    private JsonExtraction() {}

    /** Returns the first balanced top-level {...} object, honouring JSON string escapes. */
    public static String firstObject(String raw) {
        if (raw == null || raw.length() > MAX_RAW_CHARACTERS) throw new IllegalArgumentException("Invalid decision size");
        int start = raw.indexOf('{');
        if (start < 0) throw new IllegalArgumentException("Response contains no JSON object");
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = start; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (inString) {
                if (escaped) escaped = false;
                else if (c == '\\') escaped = true;
                else if (c == '"') inString = false;
            } else if (c == '"') inString = true;
            else if (c == '{') depth++;
            else if (c == '}' && --depth == 0) return raw.substring(start, i + 1);
        }
        throw new IllegalArgumentException("Response JSON object is not closed");
    }
}
