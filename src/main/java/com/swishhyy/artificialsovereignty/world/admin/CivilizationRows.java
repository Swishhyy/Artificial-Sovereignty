package com.swishhyy.artificialsovereignty.world.admin;

import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.network.AdminView.Row;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Civilization page for one King: government and laws, population, the King's own memory, the
 * sections its observation shows (food, storage, construction, tasks, military, treaties, housing and
 * so on), and its remembered history. Long text is split into consecutive fields.
 */
final class CivilizationRows {
    static final int MAX_SECTION_CHARS = 1500;
    static final int MAX_MEMORY_CHARS = 1200;
    static final int HISTORY_DIGEST_CHARS = 1500;
    static final int CHRONICLE_CHARS = 900;

    private CivilizationRows() {}

    static List<Row> rows(String kingId, KingdomState kingdom, AdminWorld world) {
        List<Row> rows = new ArrayList<>();
        rows.add(AdminSnapshotBuilder.row("government", "Government", government(kingdom.government, kingdom), Map.of()));
        rows.add(AdminSnapshotBuilder.row("population", "Population", population(kingdom), Map.of()));
        rows.add(AdminSnapshotBuilder.row("king", "King's memory", memory(kingdom), Map.of()));
        for (var section : world.civilization(kingId).entrySet()) {
            var fields = new LinkedHashMap<String, String>();
            AdminSnapshotBuilder.chunked(fields, "text", section.getValue(), MAX_SECTION_CHARS);
            if (!fields.isEmpty()) rows.add(AdminSnapshotBuilder.row(section.getKey(), section.getKey(), fields, Map.of()));
        }
        var history = new LinkedHashMap<String, String>();
        AdminSnapshotBuilder.chunked(history, "remembered", kingdom.eventMemory().digest(HISTORY_DIGEST_CHARS), HISTORY_DIGEST_CHARS);
        AdminSnapshotBuilder.chunked(history, "recent days", kingdom.chronicle.recent(CHRONICLE_CHARS), CHRONICLE_CHARS);
        rows.add(AdminSnapshotBuilder.row("history", "History", history, Map.of()));
        return rows;
    }

    private static Map<String, String> government(Government government, KingdomState kingdom) {
        var fields = new LinkedHashMap<String, String>();
        fields.put("name", government.name.isEmpty() ? "unnamed" : government.name);
        if (kingdom.identity != null) AdminSnapshotBuilder.chunked(fields, "identity", kingdom.identity.summary(), MAX_SECTION_CHARS);
        AdminSnapshotBuilder.chunked(fields, "constitution", government.constitution, MAX_MEMORY_CHARS);
        AdminSnapshotBuilder.chunked(fields, "laws", AdminText.pairs(government.laws), MAX_SECTION_CHARS);
        if (!government.enforcement.isEmpty()) AdminSnapshotBuilder.chunked(fields, "enforcement", AdminText.rules(government.enforcement), MAX_SECTION_CHARS);
        if (!government.offices.isEmpty()) fields.put("offices", AdminText.pairs(government.offices));
        AdminSnapshotBuilder.chunked(fields, "relationships", AdminText.pairs(government.relationships), MAX_SECTION_CHARS);
        fields.put("claim", kingdom.claimEstablished
            ? "radius " + government.radius + " at " + kingdom.centerX + "," + kingdom.centerZ + " " + kingdom.kingDimension : "not established");
        fields.put("daily voluntary tax", government.taxBread + " bread");
        return fields;
    }

    private static Map<String, String> population(KingdomState kingdom) {
        var fields = new LinkedHashMap<String, String>();
        fields.put("generation", Integer.toString(kingdom.generation));
        if (kingdom.kingUuid != null) fields.put("king", com.swishhyy.artificialsovereignty.world.identity.KingNames.of(kingdom));
        fields.put("citizens", Integer.toString(kingdom.workers.size()));
        fields.put("player members", Integer.toString(kingdom.members.size()));
        var management = kingdom.management();
        fields.put("departments", management.departments.isEmpty() ? "none" : String.join(" ", management.departments.keySet()));
        long officers = management.departments.values().stream().mapToLong(d -> d.officers.size()).sum();
        fields.put("officers", Long.toString(officers));
        return fields;
    }

    private static Map<String, String> memory(KingdomState kingdom) {
        var fields = new LinkedHashMap<String, String>();
        fields.put("objective", kingdom.objective.isEmpty() ? "none" : kingdom.objective);
        AdminSnapshotBuilder.chunked(fields, "memory", kingdom.memory, MAX_MEMORY_CHARS);
        AdminSnapshotBuilder.chunked(fields, "recall note", kingdom.eventMemory().recallNote(), MAX_MEMORY_CHARS);
        if (!kingdom.inbox.isEmpty()) fields.put("unread messages", Integer.toString(kingdom.inbox.size()));
        return fields;
    }
}
