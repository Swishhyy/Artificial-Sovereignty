package com.swishhyy.artificialsovereignty.behavior;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Reusable relative building design. Blocks are placed one at a time, using a citizen's inventory. */
public record Blueprint(String id, List<Placement> blocks) {
    /** Horizontal facings a placement may request; null means the block's default (north for facing blocks). */
    public static final Set<String> FACINGS = Set.of("north", "south", "east", "west");

    /** One block of the design; {@code facing} is optional and applies to blocks with a horizontal facing. */
    public record Placement(int x, int y, int z, String item, String facing) {
        public Placement(int x, int y, int z, String item) {
            this(x, y, z, item, null);
        }
    }

    public static void validate(Blueprint blueprint) {
        if (blueprint == null || blueprint.id == null || !blueprint.id.matches("[a-zA-Z0-9_-]{1,64}")
                || blueprint.blocks == null || blueprint.blocks.isEmpty() || blueprint.blocks.size() > 256)
            throw new IllegalArgumentException("blueprint needs an id of 1-64 letters, digits, '_' or '-' and 1-256 blocks; e.g. {\"id\":\"wall\",\"blocks\":[{\"x\":0,\"y\":0,\"z\":0,\"item\":\"oak_planks\"}]}");
        var positions = new HashSet<String>();
        for (int index = 0; index < blueprint.blocks.size(); index++) {
            Placement p = blueprint.blocks.get(index);
            String where = "Blueprint '" + blueprint.id + "' block " + index;
            if (p == null) throw new IllegalArgumentException(where + " is empty; each block is {\"x\":0,\"y\":0,\"z\":0,\"item\":\"oak_planks\"}");
            if (p.x < -16 || p.x > 16 || p.y < -8 || p.y > 16 || p.z < -16 || p.z > 16)
                throw new IllegalArgumentException(where + " at " + p.x + "," + p.y + "," + p.z
                    + " is outside the allowed offsets x and z -16..16, y -8..16 relative to the build origin");
            if (p.item == null || !p.item.matches("([a-z0-9_.-]+:)?[a-z0-9_./-]+"))
                throw new IllegalArgumentException(where + " needs an item id such as \"oak_planks\", got " + p.item);
            if (!positions.add(p.x + "," + p.y + "," + p.z))
                throw new IllegalArgumentException(where + " repeats position " + p.x + "," + p.y + "," + p.z + "; each position may hold one block");
            if (p.facing != null && !FACINGS.contains(p.facing))
                throw new IllegalArgumentException(where + " facing must be one of " + FACINGS + ", got " + p.facing);
        }
    }
}
