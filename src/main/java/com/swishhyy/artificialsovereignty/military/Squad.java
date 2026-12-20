package com.swishhyy.artificialsovereignty.military;

import java.util.List;

/**
 * A King-defined group of citizens with an optional leader, rally point, objective and formation.
 * Objective and formation are null in saves made before they existed.
 */
public record Squad(List<String> members, String leader, Rally rally, Objective objective, Formation formation) {
    /** Rally point in the dimension the kingdom's King occupied when it was set. */
    public record Rally(int x, int y, int z, String dimension) {}

    /** The King's standing orders for the squad: free text plus an optional named place and King. */
    public record Objective(String text, String place, String king) {}

    public Squad {
        members = members == null ? List.of() : List.copyOf(members);
    }

    public Squad(List<String> members, String leader, Rally rally) {
        this(members, leader, rally, null, null);
    }
}
