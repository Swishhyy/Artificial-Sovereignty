package com.swishhyy.artificialsovereignty.world.succession;

import com.swishhyy.artificialsovereignty.management.Department;
import com.swishhyy.artificialsovereignty.military.Squad;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Rival claims after a coronation (succession.json instability): officers and titled citizens other than the
 * new King may claim the crown, and the citizens they command follow them. Minecraft-free.
 */
public final class Claimants {
    public static final int MAX_CLAIMANTS = 3;

    private Claimants() {}

    /** Officers first, then titled citizens, in recruitment order; at most {@link #MAX_CLAIMANTS}. */
    public static List<String> of(KingdomState kingdom) {
        return SuccessionLine.officers(kingdom).stream().filter(uuid -> !uuid.equals(kingdom.kingUuid)).limit(MAX_CLAIMANTS).toList();
    }

    /** Citizens a claimant commands: members of departments it is an officer of and of the squad it leads. */
    public static Set<String> followers(KingdomState kingdom, String claimant) {
        Set<String> citizens = new LinkedHashSet<>();
        for (CitizenState worker : kingdom.workers) citizens.add(worker.uuid);
        Set<String> followers = new LinkedHashSet<>();
        if (kingdom.management != null)
            for (Department department : kingdom.management.departments.values())
                if (department.officers.contains(claimant)) {
                    followers.addAll(department.members);
                    followers.addAll(department.officers);
                }
        if (kingdom.military != null)
            for (Squad squad : kingdom.military.squads.values())
                if (claimant.equals(squad.leader())) followers.addAll(squad.members());
        followers.remove(claimant);
        followers.retainAll(citizens);
        return followers;
    }
}
