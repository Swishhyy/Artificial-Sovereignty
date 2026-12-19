package com.swishhyy.artificialsovereignty.world.succession;

import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.management.Department;
import com.swishhyy.artificialsovereignty.memory.Chronicle;
import com.swishhyy.artificialsovereignty.military.Area;
import com.swishhyy.artificialsovereignty.military.Military;
import com.swishhyy.artificialsovereignty.military.Platoon;
import com.swishhyy.artificialsovereignty.military.Squad;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Minecraft-free moves of citizens between kingdoms: secession (a new kingdom crowned from a subset of
 * citizens), mergers (one kingdom folded into another, its King retired to citizen) and re-founding a
 * collapsed kingdom. Each move transfers the same CitizenState objects, so no entity is ever in two
 * kingdoms, and every crowning goes through {@link Succession#promote}.
 */
public final class Realignment {
    /** Fresh realms never inherit memory or government; templates their citizens run are copied along. */
    /** Template names are limited to this length by behavior validation. */
    private static final int MAX_TEMPLATE_NAME = 64;
    private static final SuccessionSettings FRESH = new SuccessionSettings(null, SuccessionSettings.MEMORY_RESET, false, true, 0);

    private Realignment() {}

    /**
     * Moves {@code ruler} and {@code followers} out of {@code parent} into a new kingdom and crowns the ruler.
     * The caller seats the result in a vacant King slot. Throws when the ruler is not a citizen of the parent.
     */
    public static KingdomState secede(KingdomState parent, String ruler, Collection<String> followers, String how) {
        if (parent.workers.stream().noneMatch(worker -> worker.uuid.equals(ruler)))
            throw new IllegalArgumentException(ruler + " is not a citizen of this kingdom");
        Set<String> leaving = new LinkedHashSet<>();
        leaving.add(ruler);
        leaving.addAll(followers);
        KingdomState child = new KingdomState();
        child.generation = 0;
        child.successionPending = true;
        child.kingDimension = parent.kingDimension;
        for (CitizenState citizen : remove(parent, leaving)) {
            if (citizen.template != null && parent.templates.containsKey(citizen.template))
                child.templates.put(citizen.template, parent.templates.get(citizen.template));
            child.workers.add(citizen);
        }
        crown(child, ruler, how);
        return child;
    }

    /**
     * Folds {@code absorbed} into {@code absorber}: citizens and templates move (a template whose name is
     * taken is renamed {@code <absorbedId>_<name>}), the absorbed King becomes an ordinary citizen, its claim
     * becomes annexed territory and the absorbed kingdom ends (collapsed, so its slot is never respawned).
     */
    public static void merge(KingdomState absorber, String absorberId, KingdomState absorbed, String absorbedId) {
        if (absorbed.collapsed || absorbed.successionPending || absorbed.kingUuid == null)
            throw new IllegalStateException(absorbedId + " has no reigning King to merge");
        Map<String, String> renamed = new LinkedHashMap<>();
        for (var entry : absorbed.templates.entrySet()) {
            String name = absorber.templates.containsKey(entry.getKey()) ? absorbedId + "_" + entry.getKey() : entry.getKey();
            if (absorber.templates.containsKey(name) || name.length() > MAX_TEMPLATE_NAME) continue;
            absorber.templates.put(name, rename(entry.getValue(), name));
            renamed.put(entry.getKey(), name);
        }
        CitizenState formerKing = absorbed.kingBehavior;
        formerKing.uuid = absorbed.kingUuid;
        formerKing.assign(null);
        formerKing.taskId = null;
        List<CitizenState> moving = new ArrayList<>(absorbed.workers);
        moving.add(formerKing);
        for (CitizenState citizen : moving) {
            citizen.captor = null;
            String template = citizen.template == null ? null : renamed.get(citizen.template);
            if (citizen.template != null && template == null) citizen.assign(null);
            else if (template != null && !template.equals(citizen.template)) citizen.assign(template, citizen.arguments);
            absorber.workers.add(citizen);
        }
        if (absorbed.claimEstablished) {
            Military military = absorber.military();
            military.annexed.add(new Area(absorbed.centerX, absorbed.centerZ, absorbed.government.radius, absorbed.kingDimension, absorbedId));
            if (absorbed.military != null) military.annexed.addAll(absorbed.military.annexed);
            while (military.annexed.size() > Military.MAX_AREAS) military.annexed.removeFirst();
        }
        absorber.military().wars.remove(absorbedId);
        absorber.government.relationships.remove("king:" + absorbedId);
        absorbed.workers.clear();
        absorbed.kingUuid = null;
        absorbed.kingBehavior = new CitizenState();
        absorbed.templates.clear();
        absorbed.military = null;
        absorbed.successionPending = false;
        absorbed.collapsed = true;
        absorbed.claimEstablished = false;
    }

    /**
     * Starts a new realm in a collapsed kingdom that still has citizens: a fresh government, memory and
     * identity with no templates or wars, then an ordinary interregnum crowns one of the citizens.
     * Returns false when there is nobody to re-found it.
     */
    public static boolean refound(KingdomState kingdom) {
        if (!kingdom.collapsed || kingdom.kingUuid != null || kingdom.workers.isEmpty()) return false;
        kingdom.government = new Government();
        kingdom.memory = "";
        kingdom.knowledgeNotes = "";
        kingdom.objective = "";
        kingdom.history = "";
        kingdom.chronicle = new Chronicle();
        kingdom.reports.clear();
        kingdom.offers.clear();
        kingdom.identity = null;
        kingdom.templates.clear();
        kingdom.military = null;
        kingdom.contracts = null;
        kingdom.management = null;
        kingdom.succession = null;
        for (CitizenState citizen : kingdom.workers) citizen.assign(null);
        kingdom.claimEstablished = false;
        kingdom.collapsed = false;
        kingdom.successionPending = true;
        kingdom.succession().origin = "re-founded by the citizens of a fallen realm";
        return true;
    }

    /** Removes citizens from every roster of {@code kingdom} and returns their states, in recruitment order. */
    static List<CitizenState> remove(KingdomState kingdom, Set<String> leaving) {
        List<CitizenState> removed = new ArrayList<>();
        for (CitizenState citizen : kingdom.workers) if (leaving.contains(citizen.uuid)) removed.add(citizen);
        kingdom.workers.removeAll(removed);
        for (CitizenState citizen : removed) citizen.captor = null;
        if (kingdom.management != null)
            for (Department department : kingdom.management.departments.values()) {
                department.members = department.members.stream().filter(uuid -> !leaving.contains(uuid)).toList();
                department.officers = department.officers.stream().filter(uuid -> !leaving.contains(uuid)).toList();
            }
        if (kingdom.military != null) {
            Map<String, Squad> squads = new LinkedHashMap<>();
            kingdom.military.squads.forEach((name, squad) -> {
                List<String> members = squad.members().stream().filter(uuid -> !leaving.contains(uuid)).toList();
                if (!members.isEmpty()) squads.put(name, new Squad(members, leaving.contains(squad.leader()) ? null : squad.leader(),
                    squad.rally(), squad.objective(), squad.formation()));
            });
            kingdom.military.squads = squads;
            Map<String, Platoon> platoons = new LinkedHashMap<>();
            kingdom.military.platoons.forEach((name, platoon) -> {
                List<String> remaining = platoon.squads().stream().filter(squads::containsKey).toList();
                if (!remaining.isEmpty() && !leaving.contains(platoon.officer())) platoons.put(name, new Platoon(remaining, platoon.officer()));
            });
            kingdom.military.platoons = platoons;
        }
        SuccessionRecord record = kingdom.succession;
        if (record != null) {
            if (leaving.contains(record.heir)) record.heir = null;
            record.family = record.family == null ? null : record.family.stream().filter(uuid -> !leaving.contains(uuid)).toList();
            record.claimants = record.claimants == null ? null : record.claimants.stream().filter(uuid -> !leaving.contains(uuid)).toList();
        }
        return removed;
    }

    private static void crown(KingdomState child, String ruler, String how) {
        child.succession().heir = ruler;
        Succession.promote(child, ruler, SuccessionMode.DESIGNATED_HEIR, FRESH, false);
        child.succession().lastMode = how;
    }

    private static BehaviorMachine rename(BehaviorMachine machine, String name) {
        return machine.id().equals(name) ? machine : new BehaviorMachine(name, machine.initialState(), machine.states(), machine.parameters(),
            machine.interrupts(), machine.interruptEveryTicks(), machine.parent());
    }
}
