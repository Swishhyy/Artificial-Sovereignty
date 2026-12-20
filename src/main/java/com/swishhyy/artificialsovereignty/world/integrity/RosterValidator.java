package com.swishhyy.artificialsovereignty.world.integrity;

import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Load-time check that every saved entity reference names at most one role in one kingdom.
 * Worker entries that can never resolve to an entity (malformed UUIDs), repeat entries, entries for a
 * King, and entries already listed by another kingdom are removed; removing an entry never touches the
 * villager itself. Kingdoms are visited in ID order, so which kingdom keeps a shared citizen is stable.
 * A malformed or shared King UUID is only reported: clearing it would spawn a fresh King with new supplies.
 */
public final class RosterValidator {
    private RosterValidator() {}

    /** One repair or unresolved problem, for the kingdom's event journal and the admin diagnostics. */
    public record Finding(String kingdomId, String category, String summary) {}

    public static List<Finding> validate(Map<String, KingdomState> kingdoms) {
        List<Finding> findings = new ArrayList<>();
        Map<String, String> kings = new HashMap<>();
        Map<String, KingdomState> ordered = new TreeMap<>(kingdoms);
        for (var entry : ordered.entrySet()) {
            String king = entry.getValue().kingUuid;
            if (king == null) continue;
            if (!wellFormed(king)) {
                findings.add(new Finding(entry.getKey(), "roster_unresolved", "King UUID " + king
                    + " is malformed; the King cannot be found until an administrator repairs the save."));
                continue;
            }
            String other = kings.putIfAbsent(king, entry.getKey());
            if (other != null) findings.add(new Finding(entry.getKey(), "roster_unresolved", "King " + king
                + " is also the King of " + other + "; the entity is controlled by " + other + " only."));
        }
        Map<String, String> owners = new HashMap<>();
        for (var entry : ordered.entrySet()) {
            String id = entry.getKey();
            for (Iterator<CitizenState> workers = entry.getValue().workers.iterator(); workers.hasNext(); ) {
                CitizenState worker = workers.next();
                String reason = reject(worker, id, kings, owners);
                if (reason == null) continue;
                workers.remove();
                findings.add(new Finding(id, "roster_repaired", "Removed citizen entry " + (worker == null ? "null" : worker.uuid) + ": " + reason));
            }
        }
        return findings;
    }

    /** Why the worker entry must go, or null after recording it as this kingdom's citizen. */
    private static String reject(CitizenState worker, String id, Map<String, String> kings, Map<String, String> owners) {
        if (worker == null || !wellFormed(worker.uuid)) return "malformed UUID";
        String king = kings.get(worker.uuid);
        if (king != null) return "it is the King of " + king;
        String owner = owners.putIfAbsent(worker.uuid, id);
        if (owner == null) return null;
        return owner.equals(id) ? "listed twice" : "already a citizen of " + owner;
    }

    public static boolean wellFormed(String uuid) {
        if (uuid == null) return false;
        try {
            // fromString accepts short groups such as "1-1-1-1-1"; only the canonical form round-trips.
            return UUID.fromString(uuid).toString().equals(uuid.toLowerCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException malformed) {
            return false;
        }
    }
}
