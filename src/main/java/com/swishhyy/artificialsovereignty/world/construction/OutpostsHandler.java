package com.swishhyy.artificialsovereignty.world.construction;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.construction.ConstructionProject;
import com.swishhyy.artificialsovereignty.construction.ConstructionSettings;
import com.swishhyy.artificialsovereignty.construction.Outpost;
import com.swishhyy.artificialsovereignty.construction.OutpostsField;
import com.swishhyy.artificialsovereignty.construction.ProjectsField;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Applies "outposts": a new outpost needs a living, loaded citizen (or the King) standing inside it,
 * must respect the server's count, radius and distance caps and may not overlap another kingdom's
 * claim or outpost or a protected area. An outpost with projects inside cannot be abandoned.
 */
public final class OutpostsHandler implements DecisionHandler {
    @Override
    public Runnable prepare(DecisionContext context, JsonElement value) {
        KingdomState kingdom = context.kingdom();
        OutpostsField.Orders orders = OutpostsField.parse(value);
        ConstructionSettings limits = ConstructionSettings.active();
        Map<String, Outpost> existing = kingdom.construction == null || kingdom.construction.outposts == null
            ? Map.of() : kingdom.construction.outposts;
        List<String> cancelled = context.field(ProjectsField.NAME) == null ? List.of()
            : ProjectsField.parse(context.field(ProjectsField.NAME)).cancel();
        Map<String, Outpost> after = new LinkedHashMap<>(existing);
        for (String name : orders.abandon()) {
            Outpost outpost = after.remove(name);
            if (outpost == null) throw new IllegalArgumentException("outposts.abandon: unknown outpost " + name + "; known: " + existing.keySet());
            requireNoProjects(kingdom, name, outpost, cancelled);
        }
        if (!orders.establish().isEmpty() && !kingdom.claimEstablished)
            throw new IllegalArgumentException("outposts: your main claim is not established yet");
        List<Map.Entry<String, Outpost>> founded = new ArrayList<>();
        for (var entry : orders.establish().entrySet()) {
            String name = entry.getKey();
            OutpostsField.Establish order = entry.getValue();
            if (after.containsKey(name)) throw new IllegalArgumentException("Outpost " + name + " already exists; abandon it first");
            if (order.radius() > limits.maxOutpostRadius())
                throw new IllegalArgumentException("Outpost " + name + ": radius " + order.radius() + " exceeds the server limit " + limits.maxOutpostRadius());
            if (!Government.contains(kingdom.centerX, kingdom.centerZ, order.x(), order.z(), limits.maxOutpostDistance()))
                throw new IllegalArgumentException("Outpost " + name + " is more than " + limits.maxOutpostDistance() + " blocks from your centre");
            requireFreeLand(context, name, order);
            requireCitizenInside(context, kingdom, name, order);
            Outpost outpost = new Outpost(order.x(), order.z(), order.radius(), order.purpose(), context.day());
            after.put(name, outpost);
            founded.add(Map.entry(name, outpost));
        }
        if (after.size() > limits.maxOutposts())
            throw new IllegalArgumentException("At most " + limits.maxOutposts() + " outposts are allowed on this server; abandon some first");
        return () -> {
            var outposts = kingdom.construction().outposts();
            for (String name : orders.abandon()) {
                outposts.remove(name);
                context.events().append(context.kingId(), "outpost", "Abandoned outpost " + name);
            }
            for (var entry : founded) {
                outposts.put(entry.getKey(), entry.getValue());
                context.events().append(context.kingId(), "outpost", "Founded outpost " + entry.getValue().summary(entry.getKey()));
            }
        };
    }

    private static void requireNoProjects(KingdomState kingdom, String name, Outpost outpost, List<String> cancelled) {
        if (kingdom.construction == null) return;
        for (ConstructionProject project : kingdom.construction.projects.values()) {
            if (cancelled.contains(project.id)) continue;
            for (var target : project.targets())
                if (Government.contains(outpost.x(), outpost.z(), target.x(), target.z(), outpost.radius()))
                    throw new IllegalArgumentException("outposts.abandon: project " + project.id + " lies in outpost " + name
                        + "; cancel or demolish it first");
        }
    }

    /** Not overlapping another active kingdom's claim or outposts, or a protected area in this dimension. */
    private static void requireFreeLand(DecisionContext context, String name, OutpostsField.Establish order) {
        KingdomState kingdom = context.kingdom();
        int maxClaim = context.config().world().maxClaimRadius();
        for (var other : context.kingdoms().entrySet()) {
            KingdomState state = other.getValue();
            if (state == kingdom || state.collapsed || !state.claimEstablished || !state.kingDimension.equals(kingdom.kingDimension)) continue;
            if (Outpost.overlaps(order.x(), order.z(), order.radius(), state.centerX, state.centerZ, Math.min(state.government.radius, maxClaim)))
                throw new IllegalArgumentException("Outpost " + name + " overlaps the claim of " + other.getKey());
            if (state.construction != null && state.construction.outposts != null)
                for (Outpost theirs : state.construction.outposts.values())
                    if (Outpost.overlaps(order.x(), order.z(), order.radius(), theirs.x(), theirs.z(), theirs.radius()))
                        throw new IllegalArgumentException("Outpost " + name + " overlaps an outpost of " + other.getKey());
        }
        for (var area : context.config().world().protectedAreas())
            if (area.dimension().equals(kingdom.kingDimension) && Outpost.overlaps(order.x(), order.z(), order.radius(), area.x(), area.z(), area.radius()))
                throw new IllegalArgumentException("Outpost " + name + " overlaps a protected area");
    }

    /** Someone of the kingdom must physically stand there: claims follow presence, not maps. */
    private static void requireCitizenInside(DecisionContext context, KingdomState kingdom, String name, OutpostsField.Establish order) {
        ServerLevel level = Sites.level(context.server(), kingdom.kingDimension);
        if (level != null) {
            List<String> members = new ArrayList<>();
            if (kingdom.kingUuid != null) members.add(kingdom.kingUuid);
            for (CitizenState worker : kingdom.workers) members.add(worker.uuid);
            for (String member : members) {
                Entity entity = entity(level, member);
                if (entity != null && entity.isAlive()
                    && Government.contains(order.x(), order.z(), entity.blockPosition().getX(), entity.blockPosition().getZ(), order.radius()))
                    return;
            }
        }
        throw new IllegalArgumentException("Outpost " + name + ": none of your citizens is standing (loaded) inside it; send one there first");
    }

    private static Entity entity(ServerLevel level, String uuid) {
        try {
            return uuid == null ? null : level.getEntity(UUID.fromString(uuid));
        } catch (IllegalArgumentException malformed) {
            return null;
        }
    }
}
