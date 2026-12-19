package com.swishhyy.artificialsovereignty.behavior;

import java.util.HashSet;
import java.util.List;

/** Reusable relative building design. Blocks are placed one at a time, using a citizen's inventory. */
public record Blueprint(String id, List<Placement> blocks) {
    public record Placement(int x, int y, int z, String item) {}

    public static void validate(Blueprint blueprint) {
        if (blueprint == null || blueprint.id == null || !blueprint.id.matches("[a-zA-Z0-9_-]{1,64}")
                || blueprint.blocks == null || blueprint.blocks.isEmpty() || blueprint.blocks.size() > 256)
            throw new IllegalArgumentException("Invalid blueprint");
        var positions = new HashSet<String>();
        for (Placement p : blueprint.blocks) {
            if (p == null || p.x < -16 || p.x > 16 || p.y < -8 || p.y > 16 || p.z < -16 || p.z > 16
                    || p.item == null || !p.item.matches("([a-z0-9_.-]+:)?[a-z0-9_./-]+")
                    || !positions.add(p.x + "," + p.y + "," + p.z))
                throw new IllegalArgumentException("Invalid or duplicate blueprint placement");
        }
    }
}
