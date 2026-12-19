package com.swishhyy.artificialsovereignty.military;

import java.util.List;

/** Several squads under one officer; squad leaders following "officer" take position behind that officer. */
public record Platoon(List<String> squads, String officer) {
    public Platoon {
        squads = squads == null ? List.of() : List.copyOf(squads);
    }
}
