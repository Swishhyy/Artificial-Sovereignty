package com.swishhyy.artificialsovereignty.military;

import java.util.List;

/** A King-defined group of citizens with an optional leader and rally point. */
public record Squad(List<String> members, String leader, Rally rally) {
    /** Rally point in the dimension the kingdom's King occupied when it was set. */
    public record Rally(int x, int y, int z, String dimension) {}

    public Squad {
        members = members == null ? List.of() : List.copyOf(members);
    }
}
