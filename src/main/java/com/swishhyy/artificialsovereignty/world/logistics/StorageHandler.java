package com.swishhyy.artificialsovereignty.world.logistics;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.logistics.StorageField;
import com.swishhyy.artificialsovereignty.logistics.StorageRegistry;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.construction.Sites;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Applies "storage": every new name must point at a real container in a loaded chunk of the claim. A new name that
 * does not is left out with a note, so one wrong coordinate does not throw away the rest of the decision.
 */
public final class StorageHandler implements DecisionHandler {
    @Override
    public Runnable prepare(DecisionContext context, JsonElement value) {
        KingdomState kingdom = context.kingdom();
        Map<String, StorageField.Site> orders = new java.util.LinkedHashMap<>(StorageField.parse(value));
        java.util.List<String> skipped = new java.util.ArrayList<>();
        Set<String> names = new HashSet<>(kingdom.construction == null ? Set.of() : kingdom.construction.storage().sites.keySet());
        for (var entry : java.util.List.copyOf(orders.entrySet())) {
            String name = entry.getKey();
            StorageField.Site site = entry.getValue();
            if (site == null) {
                if (!names.remove(name)) throw new IllegalArgumentException("Cannot forget unknown storage " + name);
                var cancelled = context.field("projects") == null ? java.util.List.<String>of()
                    : com.swishhyy.artificialsovereignty.construction.ProjectsField.parse(context.field("projects")).cancel();
                if (kingdom.construction != null) for (var project : kingdom.construction.projects.values())
                    if (name.equals(project.storage) && !cancelled.contains(project.id))
                        throw new IllegalArgumentException("Cannot forget storage " + name + ": project " + project.id
                            + " uses it; cancel that project in the same decision or keep the storage");
                continue;
            }
            BlockPos pos = new BlockPos(site.x(), site.y(), site.z());
            ServerLevel level = Sites.level(context.server(), kingdom.kingDimension);
            String problem = !Sites.inClaim(kingdom, context.config(), site.x(), site.z()) ? "is outside your claim"
                : level == null || !GatheringSupport.loaded(level, pos) ? "is in an unloaded area; register it while you or a citizen is nearby"
                : !(level.getBlockEntity(pos) instanceof Container) ? "has no chest or barrel; place one there first, then register it"
                : null;
            if (problem != null) {
                orders.remove(name);
                skipped.add("Storage " + name + " was not registered: " + pos.toShortString() + " " + problem + ".");
                continue;
            }
            names.add(name);
        }
        if (names.size() > StorageRegistry.MAX_SITES)
            throw new IllegalArgumentException("At most " + StorageRegistry.MAX_SITES + " storages; forget some first");
        return () -> {
            for (String note : skipped) context.events().append(context.kingId(), "decision_note", note);
            StorageRegistry registry = kingdom.construction().storage();
            orders.forEach((name, site) -> {
                if (site == null) registry.forget(name);
                else registry.register(name, site.x(), site.y(), site.z(), kingdom.kingDimension, site.category());
            });
        };
    }
}
