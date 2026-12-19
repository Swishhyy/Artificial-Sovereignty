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

/** Applies "storage": every new name must point at a real container in a loaded chunk of the claim. */
public final class StorageHandler implements DecisionHandler {
    @Override
    public Runnable prepare(DecisionContext context, JsonElement value) {
        KingdomState kingdom = context.kingdom();
        Map<String, StorageField.Site> orders = StorageField.parse(value);
        Set<String> names = new HashSet<>(kingdom.construction == null ? Set.of() : kingdom.construction.storage().sites.keySet());
        for (var entry : orders.entrySet()) {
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
            if (!Sites.inClaim(kingdom, context.config(), site.x(), site.z()))
                throw new IllegalArgumentException("Storage " + name + " at " + pos.toShortString() + " is outside your claim");
            if (level == null || !GatheringSupport.loaded(level, pos))
                throw new IllegalArgumentException("Storage " + name + " at " + pos.toShortString()
                    + " is in an unloaded area; register it while you or a citizen is nearby");
            if (!(level.getBlockEntity(pos) instanceof Container))
                throw new IllegalArgumentException("No container at " + pos.toShortString() + " for storage " + name);
            names.add(name);
        }
        if (names.size() > StorageRegistry.MAX_SITES)
            throw new IllegalArgumentException("At most " + StorageRegistry.MAX_SITES + " storages; forget some first");
        return () -> {
            StorageRegistry registry = kingdom.construction().storage();
            orders.forEach((name, site) -> {
                if (site == null) registry.forget(name);
                else registry.register(name, site.x(), site.y(), site.z(), kingdom.kingDimension, site.category());
            });
        };
    }
}
