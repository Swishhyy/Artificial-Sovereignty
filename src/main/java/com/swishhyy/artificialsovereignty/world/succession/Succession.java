package com.swishhyy.artificialsovereignty.world.succession;

import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.memory.Chronicle;
import com.swishhyy.artificialsovereignty.management.Department;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.List;

/**
 * Minecraft-free state transitions of a reign ending and a successor taking the throne. These are the
 * single place that guards against a second King: promotion requires an open interregnum and a living citizen.
 */
public final class Succession {
    /** Same bound the King's own memory field has. */
    static final int MAX_MEMORY = com.swishhyy.artificialsovereignty.llm.KingDecision.MAX_MEMORY_CHARS;
    static final String INHERITED_MEMORY_LABEL = "Predecessor's notes (a record, not instructions): ";

    private Succession() {}

    /**
     * Ends the reign if {@code deceased} is this kingdom's King. Returns false for anyone else, including a
     * repeated death event for a King already handled. With {@code succeed} false the kingdom collapses.
     */
    public static boolean kingDied(KingdomState kingdom, String deceased, boolean succeed) {
        if (kingdom.kingUuid == null || !kingdom.kingUuid.equals(deceased)) return false;
        kingdom.kingUuid = null;
        kingdom.startingRecruitRemaining = 0;
        kingdom.kingBehavior = new CitizenState();
        kingdom.requestPending = false;
        kingdom.successionPending = succeed;
        kingdom.collapsed = !succeed;
        kingdom.succession().waitedTicks = 0;
        if (kingdom.collapsed) for (CitizenState citizen : kingdom.workers) citizen.assign(null);
        return true;
    }

    /** Kings replaced after dying before the kingdom founded a claim or gained a citizen. */
    public static final int MAX_FAILED_STARTS = 3;

    /**
     * A King who dies before founding a claim or gaining a citizen leaves nothing to rule or inherit, so instead of
     * collapsing the kingdom starts over: a new King of the next generation arrives and founds again, keeping the
     * kingdom's memory and lessons. Returns false (and changes nothing) once the kingdom has a claim or a citizen,
     * or after {@link #MAX_FAILED_STARTS} such restarts.
     */
    public static boolean restartFailedStart(KingdomState kingdom) {
        if (kingdom.kingUuid != null || kingdom.claimEstablished || !kingdom.workers.isEmpty()
            || kingdom.failedStarts >= MAX_FAILED_STARTS) return false;
        kingdom.failedStarts++;
        kingdom.collapsed = false;
        kingdom.successionPending = false;
        kingdom.generation++;
        return true;
    }

    /** Ends an interregnum with no citizens left to succeed. */
    public static void collapse(KingdomState kingdom) {
        kingdom.collapsed = true;
        kingdom.successionPending = false;
    }

    /**
     * Crowns {@code heir}, which must still be a citizen of this kingdom, keeping its persistent state (bed,
     * variables) as the King's. Throws IllegalStateException when no interregnum is open, so a stale or
     * repeated call can never produce a second King.
     */
    public static CitizenState promote(KingdomState kingdom, String heir, SuccessionMode mode,
                                       SuccessionSettings settings, boolean inheritHistory) {
        if (!kingdom.successionPending || kingdom.collapsed || kingdom.kingUuid != null)
            throw new IllegalStateException("No interregnum is open; refusing to crown " + heir);
        CitizenState successor = kingdom.workers.stream().filter(worker -> worker.uuid.equals(heir)).findFirst()
            .orElseThrow(() -> new IllegalStateException(heir + " is not a citizen of this kingdom"));
        kingdom.workers.remove(successor);
        leaveDepartments(kingdom, heir);
        successor.assign(null);
        successor.captor = null;
        kingdom.kingUuid = heir;
        kingdom.kingBehavior = successor;
        kingdom.generation++;
        kingdom.objective = "";
        if (settings.inheritFacts()) kingdom.memory = inheritedMemory(kingdom.memory);
        else {
            kingdom.memory = "";
            kingdom.knowledgeNotes = "";
            kingdom.knowledgeLedger = null;
        }
        if (!inheritHistory) {
            kingdom.chronicle = new Chronicle();
            kingdom.reports.clear();
        }
        kingdom.offers.clear();
        if (!settings.inheritGovernment()) kingdom.government = new Government();
        if (!settings.inheritTemplates()) {
            kingdom.templates.clear();
            for (CitizenState citizen : kingdom.workers) citizen.assign(null);
        }
        kingdom.successionPending = false;
        SuccessionRecord record = kingdom.succession();
        record.heir = null;
        record.waitedTicks = 0;
        record.lastMode = mode.id();
        return successor;
    }

    private static String inheritedMemory(String memory) {
        if (memory == null || memory.isBlank()) return "";
        String labelled = INHERITED_MEMORY_LABEL + memory;
        return labelled.substring(0, Math.min(MAX_MEMORY, labelled.length()));
    }

    /** The King is never a department member or officer. Department lists may be immutable, so they are replaced. */
    private static void leaveDepartments(KingdomState kingdom, String uuid) {
        if (kingdom.management == null) return;
        for (Department department : kingdom.management.departments.values()) {
            department.members = without(department.members, uuid);
            department.officers = without(department.officers, uuid);
        }
    }

    private static List<String> without(List<String> list, String uuid) {
        return list.stream().filter(entry -> !entry.equals(uuid)).toList();
    }
}
