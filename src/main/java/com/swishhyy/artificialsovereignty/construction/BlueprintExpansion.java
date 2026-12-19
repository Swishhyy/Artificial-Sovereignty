package com.swishhyy.artificialsovereignty.construction;

import com.swishhyy.artificialsovereignty.behavior.Blueprint;
import com.swishhyy.artificialsovereignty.behavior.Blueprint.Placement;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * Flattens a blueprint into plain placements: fills parameters, includes parts (recursively, turned
 * and repeated), scales every block into a cube and substitutes materials. Later placements replace
 * earlier ones at the same position, so a part can cut a doorway into a wall. Minecraft-free.
 */
public final class BlueprintExpansion {
    public static final int MAX_DEPTH = 3;
    public static final int MAX_BLOCKS = 1024;
    public static final int MAX_SCALE = 3;
    public static final int MAX_SPAN = 64;
    public static final int MIN_Y = -16;
    public static final int MAX_Y = 48;
    public static final int MAX_SUBSTITUTIONS = 8;
    /** Placements visited, including ones later replaced; bounds repeated parts that overlap themselves. */
    static final int MAX_WORK = 16_384;

    /** How to expand: parameter values, cube scale 1-3 and item substitutions (keys and values are item IDs). */
    public record Options(Map<String, String> params, int scale, Map<String, String> substitute) {
        public static final Options DEFAULT = new Options(Map.of(), 1, Map.of());

        public Options {
            params = params == null ? Map.of() : Map.copyOf(params);
            substitute = substitute == null ? Map.of() : Map.copyOf(substitute);
            if (scale < 1 || scale > MAX_SCALE) throw new IllegalArgumentException("scale must be 1-" + MAX_SCALE);
            if (substitute.size() > MAX_SUBSTITUTIONS) throw new IllegalArgumentException("substitute allows at most " + MAX_SUBSTITUTIONS + " items");
            for (var swap : substitute.entrySet())
                if (!Blueprint.ITEM.matcher(swap.getKey()).matches() || !Blueprint.ITEM.matcher(swap.getValue()).matches()
                    || Blueprint.isNumber(swap.getValue()))
                    throw new IllegalArgumentException("substitute maps item IDs to item IDs, e.g. oak_planks:spruce_planks");
        }

        /**
         * Options from primitive args: scale=1-3, params="name=value,name=value" and
         * substitute="item=item,item=item". Missing args mean defaults.
         */
        public static Options fromArgs(Map<String, String> args) {
            String scale = args.get("scale");
            if (scale != null && !Blueprint.isNumber(scale)) throw new IllegalArgumentException("scale must be 1-" + MAX_SCALE);
            return new Options(pairs(args.get("params"), "params", Blueprint.MAX_PARAMS), scale == null ? 1 : Integer.parseInt(scale),
                pairs(args.get("substitute"), "substitute", MAX_SUBSTITUTIONS));
        }

        private static Map<String, String> pairs(String text, String arg, int max) {
            Map<String, String> pairs = new LinkedHashMap<>();
            if (text == null || text.isBlank()) return pairs;
            for (String pair : text.split(",")) {
                String[] parts = pair.split("=");
                if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank())
                    throw new IllegalArgumentException(arg + " must look like name=value,name=value, got " + pair);
                pairs.put(parts[0].trim(), parts[1].trim());
                if (pairs.size() > max) throw new IllegalArgumentException(arg + " allows at most " + max + " entries");
            }
            return pairs;
        }
    }

    private final Map<String, Blueprint> library;
    private final Map<String, Placement> placed = new LinkedHashMap<>();
    private int work;

    private BlueprintExpansion(Map<String, Blueprint> library) {
        this.library = library;
    }

    /** The named blueprint flattened with the options; throws IllegalArgumentException naming the problem. */
    public static Blueprint expand(Map<String, Blueprint> library, String id, Options options) {
        Blueprint root = library.get(id);
        if (root == null) throw new IllegalArgumentException("unknown blueprint " + id + "; known: " + library.keySet());
        return expand(library, root, options);
    }

    public static Blueprint expand(Map<String, Blueprint> library, Blueprint root, Options options) {
        var expansion = new BlueprintExpansion(library);
        expansion.flatten(root, values(root, options.params(), Map.of()), p -> p, f -> f, 0);
        List<Placement> blocks = expansion.placed.values().stream()
            .map(block -> substitute(block, options.substitute())).toList();
        return new Blueprint(root.id(), scale(blocks, options.scale()));
    }

    /**
     * A design with an expanded wing added at x,y,z, turned by the orientation, in the base design's own
     * frame; wing blocks replace base blocks at the same position. Used to extend projects.
     */
    public static Blueprint attach(Blueprint base, Blueprint wing, int x, int y, int z, Orientation turn) {
        Map<String, Placement> blocks = new LinkedHashMap<>();
        for (Placement block : base.blocksOrEmpty()) blocks.put(block.x() + "," + block.y() + "," + block.z(), block);
        for (Placement block : wing.blocksOrEmpty()) {
            int[] offset = turn.offset(block.x(), block.z());
            int bx = offset[0] + x, by = block.y() + y, bz = offset[1] + z;
            String facing = block.facing() == null && turn.equals(Orientation.NONE) ? null : turn.facing(block.facing() == null ? "north" : block.facing());
            blocks.put(bx + "," + by + "," + bz, new Placement(bx, by, bz, block.item(), facing));
            if (blocks.size() > MAX_BLOCKS) throw new IllegalArgumentException("the extended design would exceed " + MAX_BLOCKS + " blocks");
        }
        return new Blueprint(base.id(), List.copyOf(blocks.values()));
    }

    private void flatten(Blueprint blueprint, Map<String, String> values, UnaryOperator<int[]> place,
                         UnaryOperator<String> face, int depth) {
        if (depth > MAX_DEPTH) throw new IllegalArgumentException("blueprint " + blueprint.id() + " nests parts deeper than " + MAX_DEPTH);
        for (Placement block : blueprint.blocksOrEmpty()) {
            if (++work > MAX_WORK) throw new IllegalArgumentException("blueprint " + blueprint.id() + " expands to too much work; reduce repeats");
            String item = resolve(block.item(), values, blueprint.id());
            if (Blueprint.isNumber(item)) throw new IllegalArgumentException("blueprint " + blueprint.id() + " uses number " + item + " as an item");
            int[] at = place.apply(new int[] {block.x(), block.y(), block.z()});
            if (Math.abs(at[0]) > MAX_SPAN || Math.abs(at[2]) > MAX_SPAN || at[1] < MIN_Y || at[1] > MAX_Y)
                throw new IllegalArgumentException("blueprint " + blueprint.id() + " reaches " + at[0] + "," + at[1] + "," + at[2]
                    + "; expanded designs must stay within x/z +-" + MAX_SPAN + " and y " + MIN_Y + ".." + MAX_Y);
            placed.put(at[0] + "," + at[1] + "," + at[2], new Placement(at[0], at[1], at[2], item, face.apply(block.facing())));
            if (placed.size() > MAX_BLOCKS)
                throw new IllegalArgumentException("blueprint " + blueprint.id() + " expands to more than " + MAX_BLOCKS + " blocks");
        }
        for (Blueprint.Part part : blueprint.partsOrEmpty()) {
            Blueprint child = library.get(part.blueprint());
            if (child == null) throw new IllegalArgumentException("blueprint " + blueprint.id() + " includes unknown blueprint " + part.blueprint());
            Map<String, String> childValues = values(child, part.params() == null ? Map.of() : part.params(), values);
            Orientation turn = new Orientation(part.rotation(), part.mirror() == null ? "none" : part.mirror());
            int repeat = part.repeat() == null ? 1 : number(resolve(part.repeat(), values, blueprint.id()), blueprint.id());
            for (int copy = 0; copy < repeat; copy++) {
                int ox = part.x() + copy * part.dx(), oy = part.y() + copy * part.dy(), oz = part.z() + copy * part.dz();
                UnaryOperator<int[]> childPlace = p -> {
                    int[] turned = turn.offset(p[0], p[2]);
                    return place.apply(new int[] {turned[0] + ox, p[1] + oy, turned[1] + oz});
                };
                UnaryOperator<String> childFace = f -> f == null && turn.equals(Orientation.NONE) ? face.apply(null)
                    : face.apply(turn.facing(f == null ? "north" : f));
                flatten(child, childValues, childPlace, childFace, depth + 1);
            }
        }
    }

    /** The blueprint's defaults overridden by given values; "$name" given values read the parent's values. */
    static Map<String, String> values(Blueprint blueprint, Map<String, String> given, Map<String, String> parent) {
        Map<String, String> values = new HashMap<>(blueprint.paramsOrEmpty());
        for (var entry : given.entrySet()) {
            if (!values.containsKey(entry.getKey()))
                throw new IllegalArgumentException("blueprint " + blueprint.id() + " has no param " + entry.getKey()
                    + "; declared: " + blueprint.paramsOrEmpty().keySet());
            String value = Blueprint.isReference(entry.getValue()) ? parent.get(entry.getValue().substring(1)) : entry.getValue();
            if (value == null || !(Blueprint.isNumber(value) || Blueprint.ITEM.matcher(value).matches()))
                throw new IllegalArgumentException("param " + entry.getKey() + " of " + blueprint.id() + " must be an item id or whole number");
            if (Blueprint.isNumber(values.get(entry.getKey())) != Blueprint.isNumber(value))
                throw new IllegalArgumentException("param " + entry.getKey() + " of " + blueprint.id() + " must be "
                    + (Blueprint.isNumber(values.get(entry.getKey())) ? "a whole number" : "an item id") + " like its default");
            values.put(entry.getKey(), value);
        }
        return values;
    }

    private static String resolve(String value, Map<String, String> values, String blueprint) {
        if (!Blueprint.isReference(value)) return value;
        String resolved = values.get(value.substring(1));
        if (resolved == null) throw new IllegalArgumentException("blueprint " + blueprint + " has no param " + value.substring(1));
        return resolved;
    }

    private static int number(String value, String blueprint) {
        int count = Blueprint.isNumber(value) ? Integer.parseInt(value) : 0;
        if (count < 1 || count > Blueprint.MAX_REPEAT)
            throw new IllegalArgumentException("blueprint " + blueprint + " repeat must be 1-" + Blueprint.MAX_REPEAT + ", got " + value);
        return count;
    }

    private static Placement substitute(Placement block, Map<String, String> substitute) {
        for (var entry : substitute.entrySet())
            if (Materials.key(entry.getKey()).equals(Materials.key(block.item())))
                return new Placement(block.x(), block.y(), block.z(), entry.getValue(), block.facing());
        return block;
    }

    /** Each block becomes a scale-sized cube; the origin block's cube grows towards +x, +y and +z. */
    static List<Placement> scale(List<Placement> blocks, int scale) {
        if (scale == 1) return blocks;
        if ((long) blocks.size() * scale * scale * scale > MAX_BLOCKS)
            throw new IllegalArgumentException("scale " + scale + " makes " + blocks.size() * scale * scale * scale
                + " blocks; at most " + MAX_BLOCKS);
        List<Placement> scaled = new java.util.ArrayList<>();
        for (Placement block : blocks)
            for (int dx = 0; dx < scale; dx++)
                for (int dy = 0; dy < scale; dy++)
                    for (int dz = 0; dz < scale; dz++)
                        scaled.add(new Placement(block.x() * scale + dx, block.y() * scale + dy, block.z() * scale + dz,
                            block.item(), block.facing()));
        return scaled;
    }
}
