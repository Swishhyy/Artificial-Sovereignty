package com.swishhyy.artificialsovereignty.behavior;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Reusable relative building design. Blocks are placed one at a time, using a citizen's inventory.
 * Optional {@code params} are named material slots or whole numbers with defaults: a placement item
 * "$name" uses a material parameter, and a part's {@code repeat} may be "$name". Optional {@code parts}
 * include other blueprints at an offset and orientation, optionally repeated along a step.
 */
public record Blueprint(String id, List<Placement> blocks, Map<String, String> params, List<Part> parts) {
    /** Horizontal facings a placement may request; null means the block's default (north for facing blocks). */
    public static final Set<String> FACINGS = Set.of("north", "south", "east", "west");
    public static final int MAX_BLOCKS = 256;
    public static final int MAX_PARTS = 16;
    public static final int MAX_PARAMS = 8;
    public static final int MAX_REPEAT = 64;
    public static final int MAX_PART_OFFSET = 32;
    public static final Pattern ID = Pattern.compile("[a-zA-Z0-9_-]{1,64}");
    public static final Pattern PARAM_NAME = Pattern.compile("[a-z][a-z0-9_]{0,15}");
    public static final Pattern ITEM = Pattern.compile("([a-z0-9_.-]+:)?[a-z0-9_./-]+");
    public static final Pattern NUMBER = Pattern.compile("[0-9]{1,3}");
    private static final List<Integer> ROTATIONS = List.of(0, 90, 180, 270);
    private static final Set<String> MIRRORS = Set.of("none", "x", "z");

    public Blueprint(String id, List<Placement> blocks) {
        this(id, blocks, null, null);
    }

    /** One block of the design; {@code facing} is optional and applies to blocks with a horizontal facing. */
    public record Placement(int x, int y, int z, String item, String facing) {
        public Placement(int x, int y, int z, String item) {
            this(x, y, z, item, null);
        }
    }

    /**
     * Another blueprint included at x,y,z, turned by rotation/mirror (mirror first, as for projects),
     * placed {@code repeat} times (default 1) each shifted by dx,dy,dz; {@code params} fill the included
     * blueprint's parameters and may be "$name" of this blueprint's parameters.
     */
    public record Part(String blueprint, int x, int y, int z, int rotation, String mirror, String repeat,
                       int dx, int dy, int dz, Map<String, String> params) {}

    public List<Placement> blocksOrEmpty() {
        return blocks == null ? List.of() : blocks;
    }

    public Map<String, String> paramsOrEmpty() {
        return params == null ? Map.of() : params;
    }

    public List<Part> partsOrEmpty() {
        return parts == null ? List.of() : parts;
    }

    public static boolean isReference(String value) {
        return value != null && value.startsWith("$");
    }

    /** Whether a parameter value is a whole number (repeat counts) rather than a material. */
    public static boolean isNumber(String value) {
        return value != null && NUMBER.matcher(value).matches();
    }

    public static void validate(Blueprint blueprint) {
        if (blueprint == null || blueprint.id == null || !ID.matcher(blueprint.id).matches())
            throw new IllegalArgumentException("Blueprint needs an id matching [a-zA-Z0-9_-]{1,64}");
        int blockCount = blueprint.blocksOrEmpty().size();
        int partCount = blueprint.partsOrEmpty().size();
        if (blockCount + partCount == 0 || blockCount > MAX_BLOCKS || partCount > MAX_PARTS)
            throw new IllegalArgumentException("Blueprint '" + blueprint.id + "' needs 1-" + MAX_BLOCKS + " blocks and/or 1-"
                + MAX_PARTS + " parts");
        validateParams(blueprint);
        if (blueprint == null || blueprint.id == null || !blueprint.id.matches("[a-zA-Z0-9_-]{1,64}")
                || blueprint.blocks == null || blueprint.blocks.isEmpty() || blueprint.blocks.size() > 256)
            throw new IllegalArgumentException("blueprint needs an id of 1-64 letters, digits, '_' or '-' and 1-256 blocks; e.g. {\"id\":\"wall\",\"blocks\":[{\"x\":0,\"y\":0,\"z\":0,\"item\":\"oak_planks\"}]}");
        var positions = new HashSet<String>();
        for (int index = 0; index < blockCount; index++) {
            Placement p = blueprint.blocks.get(index);
            String where = "Blueprint '" + blueprint.id + "' block " + index;
            if (p == null) throw new IllegalArgumentException(where + " is empty; each block is {\"x\":0,\"y\":0,\"z\":0,\"item\":\"oak_planks\"}");
            if (p.x < -16 || p.x > 16 || p.y < -8 || p.y > 16 || p.z < -16 || p.z > 16)
                throw new IllegalArgumentException(where + " at " + p.x + "," + p.y + "," + p.z
                    + " is outside the allowed offsets x and z -16..16, y -8..16 relative to the build origin");
            if (isReference(p.item)) {
                String name = p.item.substring(1);
                if (!blueprint.paramsOrEmpty().containsKey(name) || isNumber(blueprint.params.get(name)))
                    throw new IllegalArgumentException(where + " uses " + p.item + " but the blueprint declares no material parameter "
                        + name + " in params");
            } else if (p.item == null || !ITEM.matcher(p.item).matches())
                throw new IllegalArgumentException(where + " needs an item id such as \"oak_planks\" or \"$param\", got " + p.item);
            if (!positions.add(p.x + "," + p.y + "," + p.z))
                throw new IllegalArgumentException(where + " repeats position " + p.x + "," + p.y + "," + p.z + "; each position may hold one block");
            if (p.facing != null && !FACINGS.contains(p.facing))
                throw new IllegalArgumentException(where + " facing must be one of " + FACINGS + ", got " + p.facing);
        }
        for (int index = 0; index < partCount; index++) validatePart(blueprint, blueprint.parts.get(index), index);
    }

    private static void validateParams(Blueprint blueprint) {
        if (blueprint.paramsOrEmpty().size() > MAX_PARAMS)
            throw new IllegalArgumentException("Blueprint '" + blueprint.id + "' allows at most " + MAX_PARAMS + " params");
        for (var param : blueprint.paramsOrEmpty().entrySet()) {
            if (!PARAM_NAME.matcher(param.getKey()).matches())
                throw new IllegalArgumentException("Blueprint '" + blueprint.id + "' param name " + param.getKey() + " must match " + PARAM_NAME);
            requireValue(param.getValue(), "Blueprint '" + blueprint.id + "' param " + param.getKey());
        }
    }

    private static void validatePart(Blueprint blueprint, Part part, int index) {
        String where = "Blueprint '" + blueprint.id + "' part " + index;
        if (part == null || part.blueprint == null || !ID.matcher(part.blueprint).matches())
            throw new IllegalArgumentException(where + " needs a blueprint id, e.g. {\"blueprint\":\"wall\",\"x\":0,\"y\":0,\"z\":0}");
        if (part.blueprint.equals(blueprint.id)) throw new IllegalArgumentException(where + " cannot include its own blueprint");
        for (int value : new int[] {part.x, part.y, part.z, part.dx, part.dy, part.dz})
            if (Math.abs(value) > MAX_PART_OFFSET)
                throw new IllegalArgumentException(where + " offsets x,y,z,dx,dy,dz must be within -" + MAX_PART_OFFSET + ".." + MAX_PART_OFFSET);
        if (!ROTATIONS.contains(part.rotation)) throw new IllegalArgumentException(where + " rotation must be one of " + ROTATIONS);
        if (part.mirror != null && !MIRRORS.contains(part.mirror)) throw new IllegalArgumentException(where + " mirror must be one of " + MIRRORS);
        if (part.repeat != null) {
            boolean numeric = isNumber(part.repeat) && Integer.parseInt(part.repeat) >= 1 && Integer.parseInt(part.repeat) <= MAX_REPEAT;
            boolean parameter = isReference(part.repeat) && isNumber(blueprint.paramsOrEmpty().get(part.repeat.substring(1)));
            if (!numeric && !parameter)
                throw new IllegalArgumentException(where + " repeat must be 1-" + MAX_REPEAT + " or \"$name\" of a whole-number param");
        }
        if (part.params != null) {
            if (part.params.size() > MAX_PARAMS) throw new IllegalArgumentException(where + " allows at most " + MAX_PARAMS + " params");
            for (var param : part.params.entrySet()) {
                String value = param.getValue();
                if (isReference(value) && blueprint.paramsOrEmpty().containsKey(value.substring(1))) continue;
                requireValue(value, where + " param " + param.getKey());
            }
        }
    }

    private static void requireValue(String value, String where) {
        if (value == null || !(isNumber(value) || ITEM.matcher(value).matches()))
            throw new IllegalArgumentException(where + " must be an item id or a whole number, got " + value);
    }
}
