package com.swishhyy.artificialsovereignty.world.admin;

import java.net.URI;
import java.net.URISyntaxException;

/** Display-safe text for the panel: single-line, bounded, and with secrets removed from endpoints. */
public final class AdminText {
    public static final String REDACTED = "[redacted]";
    private static final String ELLIPSIS = "...";

    private AdminText() {}

    /** "a: 1; b: 2", or "none": a map as people read it rather than as Java prints it. */
    public static String pairs(java.util.Map<?, ?> values) {
        if (values == null || values.isEmpty()) return "none";
        return values.entrySet().stream().map(e -> e.getKey() + ": " + e.getValue()).collect(java.util.stream.Collectors.joining("; "));
    }

    /** "x, y", or "none". */
    public static String list(java.util.Collection<?> values) {
        if (values == null || values.isEmpty()) return "none";
        return values.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(", "));
    }

    /** One enforced rule in words, e.g. "entry: warn (fine 2 bread, members exempt)". */
    public static String rule(com.swishhyy.artificialsovereignty.governance.Government.Enforcement rule) {
        java.util.List<String> notes = new java.util.ArrayList<>();
        if (rule.fineBread() > 0) notes.add("fine " + rule.fineBread() + " bread");
        if (rule.wantedDays() > 0) notes.add("wanted " + rule.wantedDays() + " days");
        if (rule.exileDays() > 0) notes.add("exile " + rule.exileDays() + " days");
        if (rule.detainDays() > 0) notes.add("detain " + rule.detainDays() + " days");
        if (rule.membersExempt()) notes.add("members exempt");
        return rule.event() + ": " + rule.response() + (notes.isEmpty() ? "" : " (" + String.join(", ", notes) + ")");
    }

    public static String rules(java.util.Map<String, com.swishhyy.artificialsovereignty.governance.Government.Enforcement> rules) {
        if (rules == null || rules.isEmpty()) return "none";
        return rules.values().stream().map(AdminText::rule).collect(java.util.stream.Collectors.joining("; "));
    }

    /** One line of at most {@code max} characters; control characters become spaces. */
    public static String clip(String value, int max) {
        if (value == null) return "";
        StringBuilder line = new StringBuilder(Math.min(value.length(), max));
        for (int i = 0; i < value.length() && line.length() <= max; i++) {
            char c = value.charAt(i);
            line.append(Character.isISOControl(c) ? ' ' : c);
        }
        if (line.length() <= max) return line.toString();
        return line.substring(0, Math.max(0, max - ELLIPSIS.length())) + ELLIPSIS;
    }

    /**
     * Endpoint without user info, query or fragment, which can carry credentials.
     * An endpoint that does not parse as a URI with a host is withheld entirely.
     */
    public static String redactEndpoint(String endpoint) {
        if (endpoint == null || endpoint.isBlank()) return "";
        try {
            URI uri = new URI(endpoint.strip());
            if (uri.getHost() == null) return REDACTED;
            String base = new URI(uri.getScheme(), null, uri.getHost(), uri.getPort(), uri.getPath(), null, null).toString();
            boolean hidden = uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null;
            return hidden ? base + " " + REDACTED : base;
        } catch (URISyntaxException malformed) {
            return REDACTED;
        }
    }
}
