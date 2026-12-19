package com.swishhyy.artificialsovereignty.world.construction;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.behavior.Blueprint;
import com.swishhyy.artificialsovereignty.construction.ConstructionProject;
import com.swishhyy.artificialsovereignty.construction.ConstructionRecords;
import com.swishhyy.artificialsovereignty.construction.ProjectsField;
import com.swishhyy.artificialsovereignty.logistics.StorageField;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Applies "projects": validates every order against the kingdom's blueprints, storage and claim first. */
public final class ProjectsHandler implements DecisionHandler {
    @Override
    public Runnable prepare(DecisionContext context, JsonElement value) {
        KingdomState kingdom = context.kingdom();
        ProjectsField.Orders orders = ProjectsField.parse(value);
        Map<String, ConstructionProject> existing = kingdom.construction == null ? Map.of() : kingdom.construction.projects;
        Set<String> ids = new LinkedHashSet<>(existing.keySet());
        for (String id : orders.cancel())
            if (!ids.remove(id)) throw new IllegalArgumentException("projects.cancel: unknown project " + id + "; known: " + existing.keySet());
        List<ConstructionProject> created = new ArrayList<>();
        for (ProjectsField.Create order : orders.create()) {
            if (!ids.add(order.id())) throw new IllegalArgumentException("Project " + order.id() + " already exists; cancel it first");
            Blueprint blueprint = kingdom.blueprints.get(order.blueprint());
            if (blueprint == null)
                throw new IllegalArgumentException("Project " + order.id() + ": unknown blueprint " + order.blueprint() + "; known: "
                    + kingdom.blueprints.keySet() + ". A blueprint published in this decision can be used from the next one");
            if (order.storage() != null && StorageField.forgotten(context.field("storage")).contains(order.storage()))
                throw new IllegalArgumentException("Project " + order.id() + ": storage " + order.storage() + " is forgotten in this same decision");
            if (order.storage() != null && (kingdom.construction == null || !kingdom.construction.storage().sites.containsKey(order.storage())))
                throw new IllegalArgumentException("Project " + order.id() + ": storage " + order.storage()
                    + " is not registered; storage registered in this decision can be used from the next one");
            var project = new ConstructionProject(order.id(), new Blueprint(blueprint.id(), List.copyOf(blueprint.blocks())),
                order.x(), order.y(), order.z(), kingdom.kingDimension, order.orientation(), order.storage(), context.day());
            for (var target : project.targets()) {
                if (Sites.singleBlockItem(target.item()) == null)
                    throw new IllegalArgumentException("Project " + order.id() + ": " + target.item()
                        + " is not a single placeable block; projects cannot place it (doors and beds use place_block)");
                if (!Sites.inClaim(kingdom, context.config(), target.x(), target.z()))
                    throw new IllegalArgumentException("Project " + order.id() + " reaches " + target.x() + "," + target.z()
                        + ", outside your claim");
            }
            created.add(project);
        }
        if (ids.size() > ConstructionRecords.MAX_PROJECTS)
            throw new IllegalArgumentException("At most " + ConstructionRecords.MAX_PROJECTS + " projects; cancel some first");
        return () -> {
            var projects = kingdom.construction().projects;
            for (String id : orders.cancel()) {
                projects.remove(id);
                context.events().append(context.kingId(), "project", "Cancelled project " + id);
            }
            for (ConstructionProject project : created) {
                projects.put(project.id, project);
                context.events().append(context.kingId(), "project", "Ordered project " + project.summary());
            }
        };
    }
}
