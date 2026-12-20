package com.swishhyy.artificialsovereignty.world.construction;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.behavior.Blueprint;
import com.swishhyy.artificialsovereignty.construction.BlueprintExpansion;
import com.swishhyy.artificialsovereignty.construction.ConstructionProject;
import com.swishhyy.artificialsovereignty.construction.ConstructionRecords;
import com.swishhyy.artificialsovereignty.construction.Orientation;
import com.swishhyy.artificialsovereignty.construction.PathStamp;
import com.swishhyy.artificialsovereignty.construction.ProjectsField;
import com.swishhyy.artificialsovereignty.logistics.StorageField;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Applies "projects": expands and checks every order (blueprints, claim, zones, overlaps, support,
 * storage, owner) before anything changes, then creates, revises, extends, flags or cancels projects.
 */
public final class ProjectsHandler implements DecisionHandler {
    @Override
    public Runnable prepare(DecisionContext context, JsonElement value) {
        KingdomState kingdom = context.kingdom();
        ProjectsField.Orders orders = ProjectsField.parse(value);
        Map<String, ConstructionProject> existing = kingdom.construction == null ? Map.of() : kingdom.construction.projects;
        Set<String> ids = new LinkedHashSet<>(existing.keySet());
        for (String id : orders.cancel()) {
            if (!ids.remove(id)) throw new IllegalArgumentException("projects.cancel: unknown project " + id + "; known: " + existing.keySet());
            List<Long> scaffold = existing.get(id).temporary;
            if (scaffold != null && !scaffold.isEmpty())
                throw new IllegalArgumentException("projects.cancel: project " + id + " still has " + scaffold.size()
                    + " scaffold blocks standing; finish it with build_project or order it demolished, both remove them");
        }
        for (String id : orders.demolish())
            if (!ids.contains(id)) throw new IllegalArgumentException("projects.demolish: unknown or cancelled project " + id);
        SiteRules rules = new SiteRules(context, kingdom);
        for (String id : ids) rules.occupy(id, existing.get(id));

        Map<String, Blueprint> adopted = new HashMap<>();
        // The decision's own "blueprint" is published before projects take effect, so a project may already use it.
        Blueprint published = published(context.decision());
        if (published != null && !kingdom.blueprints.containsKey(published.id())) adopted.put(published.id(), published);
        List<ConstructionProject> created = new ArrayList<>();
        for (ProjectsField.Create order : orders.create()) {
            if (!ids.add(order.id())) throw new IllegalArgumentException("Project " + order.id() + " already exists; cancel it first");
            checkStorage(context, kingdom, order);
            checkOwner(kingdom, order);
            Blueprint section = expand(kingdom, order.id(), order.design(), adopted);
            Blueprint design = order.path() == null ? section : PathStamp.stamp(section, order.path());
            var project = new ConstructionProject(order.id(), design, order.x(), order.y(), order.z(), kingdom.kingDimension,
                order.path() == null ? order.orientation() : Orientation.NONE, order.storage(), context.day());
            project.purpose = order.purpose();
            project.owner = order.owner();
            project.zone = order.zone();
            project.path = order.path();
            rules.check(project);
            created.add(project);
        }
        Map<ConstructionProject, Blueprint> redesigns = new HashMap<>();
        for (ProjectsField.Revise order : orders.revise()) {
            ConstructionProject project = changeable(existing, ids, orders, order.id(), "revise");
            Blueprint section = expand(kingdom, order.id(), order.design(), adopted);
            redesigns.put(project, project.path == null ? section : PathStamp.stamp(section, project.path));
            rules.check(probe(project, redesigns.get(project)));
        }
        for (ProjectsField.Extend order : orders.extend()) {
            ConstructionProject project = changeable(existing, ids, orders, order.id(), "extend");
            Blueprint wing = expand(kingdom, order.id(), order.design(), adopted);
            Blueprint base = redesigns.getOrDefault(project, project.blueprint);
            redesigns.put(project, attach(order.id(), base, wing, order));
            rules.check(probe(project, redesigns.get(project)));
        }
        if (ids.size() > ConstructionRecords.MAX_PROJECTS)
            throw new IllegalArgumentException("At most " + ConstructionRecords.MAX_PROJECTS + " projects; cancel some first");
        if (published != null) adopted.remove(published.id());
        return () -> {
            adopted.forEach((id, blueprint) -> {
                kingdom.blueprints.put(id, blueprint);
                context.events().append(context.kingId(), "adopted", "Adopted library building " + id + " because a project named it; use adopt to change it.");
            });
            var projects = kingdom.construction().projects;
            for (String id : orders.cancel()) {
                projects.remove(id);
                context.events().append(context.kingId(), "project", "Cancelled project " + id);
            }
            for (ConstructionProject project : created) {
                projects.put(project.id, project);
                context.events().append(context.kingId(), "project", "Ordered project " + project.summary());
            }
            redesigns.forEach((project, design) -> {
                project.redesign(design);
                context.events().append(context.kingId(), "project", "Redesigned project " + project.id + " to " + design.blocks().size() + " blocks");
            });
            for (String id : orders.demolish()) {
                projects.get(id).demolishing = true;
                context.events().append(context.kingId(), "project", "Ordered project " + id + " demolished");
            }
        };
    }

    /**
     * The kingdom's blueprints, plus the library building named id when the kingdom keeps none of that name; that
     * building is recorded in adopted so it is copied in only when the decision applies.
     */
    public static Map<String, Blueprint> withLibrary(KingdomState kingdom, String id, Map<String, Blueprint> adopted) {
        if (kingdom.blueprints.containsKey(id)) return kingdom.blueprints;
        if (adopted.containsKey(id)) {
            Map<String, Blueprint> blueprints = new HashMap<>(kingdom.blueprints);
            blueprints.put(id, adopted.get(id));
            return blueprints;
        }
        var building = com.swishhyy.artificialsovereignty.library.StarterLibrary.active().buildings().get(id);
        if (building == null) return kingdom.blueprints;
        adopted.put(id, building.blueprint());
        Map<String, Blueprint> blueprints = new HashMap<>(kingdom.blueprints);
        blueprints.put(id, building.blueprint());
        return blueprints;
    }

    private static Blueprint published(com.google.gson.JsonObject decision) {
        if (decision == null || !decision.has("blueprint") || !decision.get("blueprint").isJsonObject()) return null;
        try {
            Blueprint blueprint = new com.google.gson.Gson().fromJson(decision.get("blueprint"), Blueprint.class);
            return blueprint == null || blueprint.id() == null ? null : blueprint;
        } catch (RuntimeException malformed) {
            return null; // the blueprint field reports its own errors
        }
    }

    private static Blueprint expand(KingdomState kingdom, String project, ProjectsField.Design design, Map<String, Blueprint> adopted) {
        try {
            return BlueprintExpansion.expand(withLibrary(kingdom, design.blueprint(), adopted), design.blueprint(), design.options());
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("Project " + project + ": " + invalid.getMessage()
                + ". Publish it under blueprint in this decision, or name a library building: " + com.swishhyy.artificialsovereignty.library.StarterLibrary.active().buildings().keySet());
        }
    }

    private static Blueprint attach(String project, Blueprint base, Blueprint wing, ProjectsField.Extend order) {
        try {
            return BlueprintExpansion.attach(base, wing, order.x(), order.y(), order.z(), order.orientation());
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("Project " + project + ": " + invalid.getMessage());
        }
    }

    /** An existing, uncancelled, non-demolishing project named by revise or extend. */
    private static ConstructionProject changeable(Map<String, ConstructionProject> existing, Set<String> ids,
                                                  ProjectsField.Orders orders, String id, String order) {
        ConstructionProject project = existing.get(id);
        if (project == null || !ids.contains(id))
            throw new IllegalArgumentException("projects." + order + ": unknown or cancelled project " + id + "; create it first");
        if (project.demolishing || orders.demolish().contains(id))
            throw new IllegalArgumentException("projects." + order + ": project " + id + " is being demolished");
        return project;
    }

    /** A detached copy of the project with another design, so the checks see its new positions. */
    private static ConstructionProject probe(ConstructionProject project, Blueprint design) {
        var probe = new ConstructionProject(project.id, design, project.x, project.y, project.z, project.dimension,
            project.orientation(), project.storage, project.createdDay);
        probe.zone = project.zone;
        probe.path = project.path;
        return probe;
    }

    private static void checkStorage(DecisionContext context, KingdomState kingdom, ProjectsField.Create order) {
        if (order.storage() == null) return;
        if (StorageField.forgotten(context.field("storage")).contains(order.storage()))
            throw new IllegalArgumentException("Project " + order.id() + ": storage " + order.storage() + " is forgotten in this same decision");
        if (kingdom.construction == null || !kingdom.construction.storage().sites.containsKey(order.storage()))
            throw new IllegalArgumentException("Project " + order.id() + ": storage " + order.storage()
                + " is not registered; storage registered in this decision can be used from the next one");
    }

    private static void checkOwner(KingdomState kingdom, ProjectsField.Create order) {
        if (order.owner() == null) return;
        boolean citizen = kingdom.workers.stream().anyMatch(worker -> order.owner().equals(worker.uuid)) || order.owner().equals(kingdom.kingUuid);
        boolean department = kingdom.management != null && kingdom.management.departments.containsKey(order.owner());
        if (!citizen && !department)
            throw new IllegalArgumentException("Project " + order.id() + ": owner " + order.owner() + " is neither one of your citizens' UUIDs nor a department");
    }
}
