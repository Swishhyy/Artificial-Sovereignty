package com.swishhyy.artificialsovereignty.construction;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** The "projects" decision field: order a blueprint built at a site, or cancel an order. */
public final class ProjectsField implements DecisionField {
    public static final String NAME = "projects";
    public static final int MAX_CREATES = 8;
    private static final Set<String> KEYS = Set.of("create", "cancel");
    private static final Set<String> CREATE_KEYS = Set.of("id", "blueprint", "x", "y", "z", "rotation", "mirror", "storage");

    public record Create(String id, String blueprint, int x, int y, int z, Orientation orientation, String storage) {}

    public record Orders(List<Create> create, List<String> cancel) {}

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"create\":[{\"id\":\"hall\",\"blueprint\":\"cottage\",\"x\":10,\"y\":64,\"z\":-20,\"rotation\":90,\"mirror\":\"x\","
            + "\"storage\":\"site_chest\"}],\"cancel\":[\"old_hall\"]}\n"
            + "  Orders an existing blueprint built inside your claim (rotation 0/90/180/270 clockwise, mirror none/x/z,\n"
            + "  optional storage = registered storage builders fetch from). Citizens build with build_project and repair\n"
            + "  with repair_project. Cancelling stops the order and changes no blocks. At most " + ConstructionRecords.MAX_PROJECTS
            + " projects; a blueprint\n  published in this same decision can be used from the next decision.";
    }

    @Override public void validate(JsonElement value) {
        parse(value);
    }

    public static Orders parse(JsonElement value) {
        JsonObject orders = JsonRead.object(value, NAME);
        JsonRead.onlyKeys(orders, KEYS, NAME);
        List<Create> creates = new ArrayList<>();
        List<String> cancels = new ArrayList<>();
        if (orders.has("cancel"))
            for (JsonElement id : JsonRead.array(orders.get("cancel"), NAME + ".cancel", ConstructionRecords.MAX_PROJECTS))
                cancels.add(JsonRead.matching(id, NAME + ".cancel", JsonRead.NAME));
        if (orders.has("create"))
            for (JsonElement entry : JsonRead.array(orders.get("create"), NAME + ".create", MAX_CREATES)) {
                JsonObject create = JsonRead.object(entry, NAME + ".create");
                JsonRead.onlyKeys(create, CREATE_KEYS, NAME + ".create");
                String id = JsonRead.matching(create.get("id"), NAME + ".create.id", JsonRead.NAME);
                String field = NAME + "." + id;
                if (creates.stream().anyMatch(other -> other.id().equals(id)))
                    throw new IllegalArgumentException(NAME + " creates " + id + " twice");
                int[] position = JsonRead.position(create, field);
                int rotation = create.has("rotation") ? JsonRead.integer(create.get("rotation"), field + ".rotation", 0, 270) : 0;
                String mirror = create.has("mirror") ? JsonRead.matching(create.get("mirror"), field + ".mirror", JsonRead.NAME) : "none";
                Orientation orientation;
                try {
                    orientation = new Orientation(rotation, mirror);
                } catch (IllegalArgumentException invalid) {
                    throw new IllegalArgumentException(field + ": " + invalid.getMessage());
                }
                String storage = create.has("storage") ? JsonRead.matching(create.get("storage"), field + ".storage", JsonRead.NAME) : null;
                creates.add(new Create(id, JsonRead.matching(create.get("blueprint"), field + ".blueprint", JsonRead.BLUEPRINT),
                    position[0], position[1], position[2], orientation, storage));
            }
        return new Orders(creates, cancels);
    }
}
