package com.swishhyy.artificialsovereignty.world.construction;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.construction.ConstructionProject;
import com.swishhyy.artificialsovereignty.construction.ConstructionRecords;
import com.swishhyy.artificialsovereignty.construction.ProjectsField;
import com.swishhyy.artificialsovereignty.construction.Zone;
import com.swishhyy.artificialsovereignty.construction.ZonesField;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Applies "zones", the King's settlement plan. A zone that a project names cannot be removed or
 * turned into a road or no_build zone. Zones lie inside the claim or an outpost; project orders in
 * the same decision are checked against the zones as they were before it.
 */
public final class ZonesHandler implements DecisionHandler {
    @Override
    public Runnable prepare(DecisionContext context, JsonElement value) {
        KingdomState kingdom = context.kingdom();
        ZonesField.Orders orders = ZonesField.parse(value);
        Map<String, Zone> existing = kingdom.construction == null || kingdom.construction.zones == null ? Map.of() : kingdom.construction.zones;
        Map<String, Zone> after = new LinkedHashMap<>(existing);
        for (String name : orders.remove()) {
            if (after.remove(name) == null) throw new IllegalArgumentException("zones.remove: unknown zone " + name + "; known: " + existing.keySet());
            requireUnused(context, kingdom, name, "removed");
        }
        for (var entry : orders.set().entrySet()) {
            Zone zone = entry.getValue();
            if (!Sites.inClaim(kingdom, context.config(), zone.minX(), zone.minZ()) || !Sites.inClaim(kingdom, context.config(), zone.maxX(), zone.maxZ()))
                throw new IllegalArgumentException("Zone " + entry.getKey() + ": both corners must lie inside your claim or an outpost");
            if (!zone.kind().equals("district") && !zone.kind().equals("lot")) requireUnused(context, kingdom, entry.getKey(), "made a " + zone.kind());
            after.put(entry.getKey(), zone);
        }
        if (after.size() > ConstructionRecords.MAX_ZONES)
            throw new IllegalArgumentException("At most " + ConstructionRecords.MAX_ZONES + " zones; remove some first");
        return () -> {
            var zones = kingdom.construction().zones();
            for (String name : orders.remove()) zones.remove(name);
            zones.putAll(orders.set());
            context.events().append(context.kingId(), "zones", "Settlement plan now has " + zones.size() + " zones"
                + (orders.set().isEmpty() ? "" : "; set " + orders.set().keySet())
                + (orders.remove().isEmpty() ? "" : "; removed " + orders.remove()));
        };
    }

    /** No existing project, nor one created in this same decision, names the zone. */
    private static void requireUnused(DecisionContext context, KingdomState kingdom, String zone, String change) {
        if (kingdom.construction != null)
            for (ConstructionProject project : kingdom.construction.projects.values())
                if (zone.equals(project.zone))
                    throw new IllegalArgumentException("Zone " + zone + " cannot be " + change + ": project " + project.id + " is built in it");
        if (context.field(ProjectsField.NAME) != null)
            for (ProjectsField.Create create : ProjectsField.parse(context.field(ProjectsField.NAME)).create())
                if (zone.equals(create.zone()))
                    throw new IllegalArgumentException("Zone " + zone + " cannot be " + change + ": project " + create.id() + " is ordered in it");
    }
}
