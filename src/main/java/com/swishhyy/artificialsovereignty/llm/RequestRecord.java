package com.swishhyy.artificialsovereignty.llm;

/**
 * Diagnostics of one strategic exchange, kept in a short per-King ring. Holds no prompt, response,
 * endpoint or credential: only sizes, timing and credential-free error labels.
 *
 * @param outcome "accepted", "rejected" or "failed"
 * @param detail the rejection reason or error class, or empty
 * @param inputTokens negative when the provider did not report usage
 */
public record RequestRecord(long epochMillis, String route, String provider, String model, long latencyMillis,
                            long inputTokens, long outputTokens, double cost, String outcome, String detail,
                            boolean correction, int omittedCharacters) {
    static final int MAX_DETAIL_CHARACTERS = 160;

    public RequestRecord {
        detail = detail == null ? "" : detail.length() > MAX_DETAIL_CHARACTERS ? detail.substring(0, MAX_DETAIL_CHARACTERS) : detail;
    }

    public String describe() {
        return java.time.Instant.ofEpochMilli(epochMillis) + " " + route + " " + provider + "/" + model + " " + latencyMillis + "ms"
            + (inputTokens < 0 ? " tokens=unreported" : " tokens=" + inputTokens + "/" + outputTokens)
            + (cost > 0 ? String.format(java.util.Locale.ROOT, " cost=%.4f", cost) : "")
            + " " + outcome + (detail.isEmpty() ? "" : " (" + detail + ")")
            + (correction ? " correction" : "") + (omittedCharacters > 0 ? " trimmed=" + omittedCharacters + "chars" : "");
    }
}
