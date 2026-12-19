package com.swishhyy.artificialsovereignty.network;

import java.util.List;

/** A deliberately redacted wire model, independent of server configuration. */
public record AdminView(List<KingRow> kings, String status, String limits) {
    public record KingRow(String id, boolean enabled, String provider, String model,
                          String endpoint, String deathPolicy, String summary) {}
}
