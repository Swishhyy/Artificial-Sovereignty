package com.swishhyy.artificialsovereignty.construction;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.behavior.Blueprint;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** The "projects" decision field: order, revise, extend, demolish or cancel blueprint builds at sites. */
public final class ProjectsField implements DecisionField {
    public static final String NAME = "projects";
    public static final int MAX_CREATES = 8;
    public static final Pattern OWNER = Pattern.compile("[a-zA-Z0-9_-]{1,64}");
    private static final Set<String> KEYS = Set.of("create", "cancel", "revise", "extend", "demolish");
    private static final Set<String> DESIGN_KEYS = Set.of("id", "blueprint", "params", "scale", "substitute");
    private static final Set<String> CREATE_KEYS = Set.of("id", "blueprint", "params", "scale", "substitute", "x", "y", "z",
        "rotation", "mirror", "storage", "purpose", "owner", "zone", "path");
    private static final Set<String> EXTEND_KEYS = Set.of("id", "blueprint", "params", "scale", "substitute", "x", "y", "z",
        "rotation", "mirror");

    /** Which blueprint and how to expand it. */
    public record Design(String blueprint, Map<String, String> params, int scale, Map<String, String> substitute) {
        public BlueprintExpansion.Options options() {
            return new BlueprintExpansion.Options(params, scale, substitute);
        }
    }

    /** A new project; {@code path} is null for a placed building, otherwise absolute [x,y,z] waypoints. */
    public record Create(String id, Design design, int x, int y, int z, Orientation orientation, String storage,
                         String purpose, String owner, String zone, List<int[]> path) {}

    public record Revise(String id, Design design) {}

    /** A wing added in the project's own frame (relative to its origin, before the project's rotation). */
    public record Extend(String id, Design design, int x, int y, int z, Orientation orientation) {}

    public record Orders(List<Create> create, List<String> cancel, List<Revise> revise, List<Extend> extend, List<String> demolish) {}

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"create\":[{\"id\":\"hall\",\"blueprint\":\"cottage\",\"x\":10,\"y\":64,\"z\":-20,\"rotation\":90,\"mirror\":\"x\","
            + "\"storage\":\"site_chest\",\"params\":{\"wall\":\"spruce_planks\"},\"scale\":1,\"substitute\":{\"cobblestone\":\"stone_bricks\"},"
            + "\"purpose\":\"town hall\",\"owner\":\"<citizen uuid or department>\",\"zone\":\"centre\"}],\n"
            + "  \"revise\":[{\"id\":\"hall\",\"blueprint\":\"cottage2\"}],\"extend\":[{\"id\":\"hall\",\"blueprint\":\"wing\",\"x\":6,\"y\":0,\"z\":0}],\n"
            + "  \"demolish\":[\"shed\"],\"cancel\":[\"old_hall\"]}\n"
            + "  Orders a blueprint built inside your claim or outposts (rotation 0/90/180/270 clockwise, mirror none/x/z). params fill the\n"
            + "  blueprint's params, scale 1-" + BlueprintExpansion.MAX_SCALE + " turns each block into a cube, substitute swaps items.\n"
            + "  A line project uses \"path\":[[x,y,z],...] (2-" + PathStamp.MAX_WAYPOINTS + " waypoints, no x/y/z) and stamps the blueprint as a\n"
            + "  cross-section along it (roads, walls, bridges; the design's -z points along travel). Expanded designs hold at most "
            + BlueprintExpansion.MAX_BLOCKS + "\n"
            + "  blocks. Projects may not overlap each other, storage or beds, must be structurally connected and respect zones.\n"
            + "  revise swaps the design keeping site and placed blocks; extend adds a blueprint in the project's own frame;\n"
            + "  demolish lets citizens take it down with demolish_project. Cancelling changes no blocks. At most "
            + ConstructionRecords.MAX_PROJECTS + " projects;\n  a blueprint published in this same decision can be used from the next decision.\n"
            + "  Blueprints may declare \"params\":{\"wall\":\"oak_planks\",\"bays\":\"3\"} (defaults; a block item \"$wall\" uses one) and\n"
            + "  \"parts\":[{\"blueprint\":\"bay\",\"x\":0,\"y\":0,\"z\":0,\"rotation\":90,\"mirror\":\"none\",\"repeat\":\"$bays\",\"dx\":4,\"dy\":0,\"dz\":0,\n"
            + "  \"params\":{\"wall\":\"$wall\"}}] to include other blueprints (up to " + Blueprint.MAX_PARTS + " parts, nested "
            + BlueprintExpansion.MAX_DEPTH + " deep; later blocks replace earlier ones).";
    }

    @Override public void validate(JsonElement value) {
        parse(value);
    }

    public static Orders parse(JsonElement value) {
        JsonObject orders = JsonRead.object(value, NAME);
        JsonRead.onlyKeys(orders, KEYS, NAME);
        List<String> cancels = ids(orders, "cancel");
        List<String> demolish = ids(orders, "demolish");
        List<Create> creates = new ArrayList<>();
        for (JsonObject create : entries(orders, "create", CREATE_KEYS)) {
            String id = id(create, "create");
            String field = NAME + "." + id;
            if (creates.stream().anyMatch(other -> other.id().equals(id))) throw new IllegalArgumentException(NAME + " creates " + id + " twice");
            List<int[]> path = create.has("path") ? path(create.get("path"), field + ".path") : null;
            int[] position;
            if (path == null) position = JsonRead.position(create, field);
            else if (create.has("x") || create.has("y") || create.has("z") || create.has("rotation") || create.has("mirror"))
                throw new IllegalArgumentException(field + ": a path project takes its position and direction from path; omit x/y/z/rotation/mirror");
            else position = path.getFirst();
            creates.add(new Create(id, design(create, field), position[0], position[1], position[2], orientation(create, field),
                optional(create, "storage", field, JsonRead.NAME), optional(create, "purpose", field, JsonRead.LABEL),
                optional(create, "owner", field, OWNER), optional(create, "zone", field, JsonRead.NAME), path));
        }
        List<Revise> revisions = new ArrayList<>();
        for (JsonObject revise : entries(orders, "revise", DESIGN_KEYS)) {
            String id = id(revise, "revise");
            revisions.add(new Revise(id, design(revise, NAME + ".revise." + id)));
        }
        List<Extend> extensions = new ArrayList<>();
        for (JsonObject extend : entries(orders, "extend", EXTEND_KEYS)) {
            String id = id(extend, "extend");
            String field = NAME + ".extend." + id;
            extensions.add(new Extend(id, design(extend, field),
                JsonRead.integer(extend.get("x"), field + ".x", -BlueprintExpansion.MAX_SPAN, BlueprintExpansion.MAX_SPAN),
                JsonRead.integer(extend.get("y"), field + ".y", BlueprintExpansion.MIN_Y, BlueprintExpansion.MAX_Y),
                JsonRead.integer(extend.get("z"), field + ".z", -BlueprintExpansion.MAX_SPAN, BlueprintExpansion.MAX_SPAN),
                orientation(extend, field)));
        }
        return new Orders(creates, cancels, revisions, extensions, demolish);
    }

    private static List<String> ids(JsonObject orders, String key) {
        List<String> ids = new ArrayList<>();
        if (orders.has(key))
            for (JsonElement id : JsonRead.array(orders.get(key), NAME + "." + key, ConstructionRecords.MAX_PROJECTS))
                ids.add(JsonRead.matching(id, NAME + "." + key, JsonRead.NAME));
        return ids;
    }

    private static List<JsonObject> entries(JsonObject orders, String key, Set<String> allowed) {
        List<JsonObject> entries = new ArrayList<>();
        if (!orders.has(key)) return entries;
        for (JsonElement entry : JsonRead.array(orders.get(key), NAME + "." + key, MAX_CREATES)) {
            JsonObject object = JsonRead.object(entry, NAME + "." + key);
            JsonRead.onlyKeys(object, allowed, NAME + "." + key);
            entries.add(object);
        }
        return entries;
    }

    private static String id(JsonObject entry, String key) {
        return JsonRead.matching(entry.get("id"), NAME + "." + key + ".id", JsonRead.NAME);
    }

    private static Design design(JsonObject entry, String field) {
        Design design = new Design(JsonRead.matching(entry.get("blueprint"), field + ".blueprint", JsonRead.BLUEPRINT),
            entry.has("params") ? JsonRead.strings(entry.get("params"), field + ".params", Blueprint.MAX_PARAMS) : Map.of(),
            entry.has("scale") ? JsonRead.integer(entry.get("scale"), field + ".scale", 1, BlueprintExpansion.MAX_SCALE) : 1,
            entry.has("substitute") ? JsonRead.strings(entry.get("substitute"), field + ".substitute", BlueprintExpansion.MAX_SUBSTITUTIONS) : Map.of());
        try {
            design.options();
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException(field + ": " + invalid.getMessage());
        }
        return design;
    }

    private static Orientation orientation(JsonObject entry, String field) {
        int rotation = entry.has("rotation") ? JsonRead.integer(entry.get("rotation"), field + ".rotation", 0, 270) : 0;
        String mirror = entry.has("mirror") ? JsonRead.matching(entry.get("mirror"), field + ".mirror", JsonRead.NAME) : "none";
        try {
            return new Orientation(rotation, mirror);
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException(field + ": " + invalid.getMessage());
        }
    }

    private static String optional(JsonObject entry, String key, String field, Pattern pattern) {
        return entry.has(key) ? JsonRead.matching(entry.get(key), field + "." + key, pattern) : null;
    }

    private static List<int[]> path(JsonElement element, String field) {
        List<int[]> waypoints = new ArrayList<>();
        for (JsonElement waypoint : JsonRead.array(element, field, PathStamp.MAX_WAYPOINTS)) {
            var coordinates = JsonRead.array(waypoint, field + " waypoint", 3);
            if (coordinates.size() != 3) throw new IllegalArgumentException(field + " waypoints are [x,y,z]");
            waypoints.add(new int[] {
                JsonRead.integer(coordinates.get(0), field + " x", -JsonRead.MAX_HORIZONTAL, JsonRead.MAX_HORIZONTAL),
                JsonRead.integer(coordinates.get(1), field + " y", -JsonRead.MAX_VERTICAL, JsonRead.MAX_VERTICAL),
                JsonRead.integer(coordinates.get(2), field + " z", -JsonRead.MAX_HORIZONTAL, JsonRead.MAX_HORIZONTAL)});
        }
        if (waypoints.size() < PathStamp.MIN_WAYPOINTS) throw new IllegalArgumentException(field + " needs at least " + PathStamp.MIN_WAYPOINTS + " waypoints");
        PathStamp.cells(waypoints);
        return waypoints;
    }
}
