package com.swishhyy.artificialsovereignty.world.mining;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** The "sites" decision field: designate, re-status or forget extraction sites. Minecraft-free. */
public final class SitesField implements DecisionField {
    public static final String NAME = "sites";
    private static final String NAME_PATTERN = "[a-z0-9_-]{1,32}";
    private static final String KIND_PATTERN = "[a-z_]{1,16}";
    private static final String ID_PATTERN = "([a-z0-9_.-]{1,32}:)?[a-z0-9_./-]{1,64}";
    private static final Set<String> KEYS = Set.of("kind", "x", "y", "z", "dimension", "resource", "note");
    private static final int MAX_HORIZONTAL = 30_000_000;
    private static final int MAX_VERTICAL = 2_048;
    public static final int MAX_NOTE = 80;

    /** One change: a new definition, a status change, or (both null) forgetting the site. */
    public record Order(String name, ExtractionSites.Site site, ExtractionSites.Status status) {
        public boolean forget() {
            return site == null && status == null;
        }
    }

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"north_mine\":{\"kind\":\"mine\",\"x\":10,\"y\":12,\"z\":-40,\"resource\":\"iron_ore\",\"note\":\"branch mine\"},"
            + "\"old_pit\":\"abandoned\",\"gone\":\"\"}\n"
            + "  defines a site (kind is your own label; resource is a block ID, omitted = any ore; dimension defaults to yours),\n"
            + "  sets status active/depleted/abandoned, or \"\" forgets it. At most " + ExtractionSites.MAX_SITES + " sites.\n"
            + "  mine_tunnel/mine_staircase/branch_mine with site=<name> record yields there and refuse sites not active;\n"
            + "  survey_site marks a site depleted when no exposed resource is visible.";
    }

    @Override public void validate(JsonElement value) {
        parse(value, "minecraft:overworld", 0);
    }

    public static List<Order> parse(JsonElement value, String defaultDimension, long day) {
        if (!value.isJsonObject()) throw new IllegalArgumentException("sites must be an object of name to site, status or \"\"");
        JsonObject sites = value.getAsJsonObject();
        if (sites.size() > ExtractionSites.MAX_SITES) throw new IllegalArgumentException("Too many sites in one decision");
        List<Order> orders = new ArrayList<>();
        for (var entry : sites.entrySet()) {
            String name = entry.getKey();
            if (!name.matches(NAME_PATTERN)) throw new IllegalArgumentException("Invalid site name " + name + "; use " + NAME_PATTERN);
            JsonElement body = entry.getValue();
            if (isString(body)) {
                String text = body.getAsString();
                orders.add(new Order(name, null, text.isEmpty() ? null : ExtractionSites.Status.parse(text)));
                continue;
            }
            if (!body.isJsonObject()) throw new IllegalArgumentException("Site " + name + " must be {kind,x,y,z}, a status or \"\"");
            orders.add(new Order(name, site(name, body.getAsJsonObject(), defaultDimension, day), null));
        }
        return orders;
    }

    private static ExtractionSites.Site site(String name, JsonObject fields, String defaultDimension, long day) {
        for (String key : fields.keySet())
            if (!KEYS.contains(key)) throw new IllegalArgumentException("Unknown key " + key + " in site " + name);
        ExtractionSites.Site site = new ExtractionSites.Site();
        site.kind = text(fields, "kind", KIND_PATTERN, name);
        if (site.kind == null) throw new IllegalArgumentException("Site " + name + " needs a kind label matching " + KIND_PATTERN);
        site.x = coordinate(fields, "x", MAX_HORIZONTAL, name);
        site.y = coordinate(fields, "y", MAX_VERTICAL, name);
        site.z = coordinate(fields, "z", MAX_HORIZONTAL, name);
        String dimension = text(fields, "dimension", "[a-z0-9_.-]{1,32}:[a-z0-9_./-]{1,64}", name);
        site.dimension = dimension == null ? defaultDimension : dimension;
        String resource = text(fields, "resource", ID_PATTERN, name);
        site.resource = resource == null ? null : resource.contains(":") ? resource : "minecraft:" + resource;
        if (fields.has("note")) {
            if (!isString(fields.get("note")) || fields.get("note").getAsString().length() > MAX_NOTE)
                throw new IllegalArgumentException("Note of site " + name + " must be text up to " + MAX_NOTE + " characters");
            site.note = fields.get("note").getAsString();
        }
        site.createdDay = day;
        return site;
    }

    private static String text(JsonObject fields, String key, String pattern, String name) {
        if (!fields.has(key)) return null;
        JsonElement value = fields.get(key);
        if (!isString(value) || !value.getAsString().matches(pattern))
            throw new IllegalArgumentException("Invalid " + key + " in site " + name);
        return value.getAsString();
    }

    private static boolean isString(JsonElement element) {
        return element.isJsonPrimitive() && element.getAsJsonPrimitive().isString();
    }

    private static int coordinate(JsonObject fields, String key, int limit, String name) {
        JsonElement value = fields.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()
            || value.getAsDouble() != Math.rint(value.getAsDouble()) || Math.abs(value.getAsDouble()) > limit)
            throw new IllegalArgumentException("Site " + name + " needs integer " + key + " within ±" + limit);
        return value.getAsInt();
    }
}
