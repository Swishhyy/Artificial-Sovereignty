package com.swishhyy.artificialsovereignty.world.admin;

import java.net.URI;
import java.net.URISyntaxException;

/** Display-safe text for the panel: single-line, bounded, and with secrets removed from endpoints. */
public final class AdminText {
    public static final String REDACTED = "[redacted]";
    private static final String ELLIPSIS = "...";

    private AdminText() {}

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
