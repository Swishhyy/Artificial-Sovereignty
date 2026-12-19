package com.swishhyy.artificialsovereignty.network;

import java.util.List;
import java.util.Map;

/** Redacted configuration and diagnostics. No secret values or CLI executable arguments. */
public record AdminView(List<KingRow> kings, String status, Map<String, Map<String, String>> settings) {
    public record KingRow(String id, boolean enabled, Map<String, String> fields, String summary) {}
}
