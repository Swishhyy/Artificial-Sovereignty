package com.swishhyy.artificialsovereignty.world.governance;

import com.swishhyy.artificialsovereignty.management.Department;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;

/**
 * Minecraft-free state change of a successful leadership challenge: the challenger, a citizen, takes the
 * throne and the deposed King becomes an ordinary citizen. The swap is a single step on the server thread,
 * so there is never a moment with two Kings or none.
 */
public final class Usurpation {
    private Usurpation() {}

    /** Returns the deposed King's new citizen record. Throws IllegalStateException if the swap is not possible. */
    public static CitizenState crown(KingdomState kingdom, String challenger) {
        if (kingdom.kingUuid == null || kingdom.successionPending || kingdom.collapsed)
            throw new IllegalStateException("No reigning King to challenge");
        CitizenState usurper = kingdom.workers.stream().filter(worker -> challenger.equals(worker.uuid)).findFirst()
            .orElseThrow(() -> new IllegalStateException(challenger + " is not a citizen of this kingdom"));
        CitizenState deposed = kingdom.kingBehavior == null ? new CitizenState() : kingdom.kingBehavior;
        deposed.uuid = kingdom.kingUuid;
        deposed.title = "Citizen";
        deposed.assign(null);
        kingdom.workers.remove(usurper);
        kingdom.workers.add(deposed);
        leaveDepartments(kingdom, challenger);
        usurper.assign(null);
        kingdom.kingUuid = challenger;
        kingdom.kingBehavior = usurper;
        kingdom.generation++;
        kingdom.objective = "";
        kingdom.memory = "";
        kingdom.offers.clear();
        kingdom.contracts = null; // Contracts were the deposed sovereign's promises.
        if (challenger.equals(kingdom.succession().heir)) kingdom.succession().heir = null;
        kingdom.civic().appointments.removeHolder(challenger);
        kingdom.civic().politics.settleChallenge();
        kingdom.requestPending = false;
        return deposed;
    }

    /** The King is never a department member or officer. Department lists may be immutable, so they are replaced. */
    private static void leaveDepartments(KingdomState kingdom, String uuid) {
        if (kingdom.management == null) return;
        for (Department department : kingdom.management.departments.values()) {
            department.members = department.members.stream().filter(entry -> !entry.equals(uuid)).toList();
            department.officers = department.officers.stream().filter(entry -> !entry.equals(uuid)).toList();
        }
    }
}
