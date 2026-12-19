package com.swishhyy.artificialsovereignty.farming;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.construction.JsonRead;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.Set;
import java.util.regex.Pattern;

/** The "fields" decision field: name, move or forget rectangular farm fields the kingdom surveys. */
public final class FieldsField implements DecisionField {
    public static final String NAME = "fields";
    private static final Set<String> KEYS = Set.of("x1", "z1", "x2", "z2", "y", "crop", "dimension");
    private static final Pattern CROP = Pattern.compile("[a-z0-9_:]{1,32}");
    private static final Pattern DIMENSION = Pattern.compile("[a-z0-9_.-]{1,32}:[a-z0-9_./-]{1,64}");

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String reference() {
        return "{\"east_wheat\":{\"x1\":0,\"z1\":0,\"x2\":8,\"z2\":8,\"y\":63,\"crop\":\"wheat\"},\"old\":\"\"} names fields\n"
            + "  (sides up to " + FarmField.MAX_SIDE + ", y = soil level, crop is your note) or forgets them with \"\". At most "
            + FarmingRecord.MAX_FIELDS + ". Loaded fields are surveyed (tilled, planted, mature, dry, not farmland) and lost\n"
            + "  tillage raises field_damaged. Citizens use field_cell field=<name> need=untilled|empty|mature|dry.";
    }

    @Override
    public void validate(JsonElement value) {
        JsonObject fields = JsonRead.object(value, NAME);
        if (fields.size() > FarmingRecord.MAX_FIELDS) throw new IllegalArgumentException("Too many fields in one decision");
        for (var entry : fields.entrySet()) {
            String name = entry.getKey();
            if (!JsonRead.NAME.matcher(name).matches()) throw new IllegalArgumentException("Invalid field name " + name + "; use " + JsonRead.NAME);
            if (isForget(entry.getValue())) continue;
            parse(name, entry.getValue(), "minecraft:overworld");
        }
    }

    public static boolean isForget(JsonElement field) {
        return JsonRead.isString(field) && field.getAsString().isEmpty();
    }

    /** A validated field; {@code defaultDimension} applies when the King names none. */
    public static FarmField parse(String name, JsonElement element, String defaultDimension) {
        String where = NAME + "." + name;
        JsonObject field = JsonRead.object(element, where);
        JsonRead.onlyKeys(field, KEYS, where);
        int x1 = JsonRead.integer(field.get("x1"), where + ".x1", -JsonRead.MAX_HORIZONTAL, JsonRead.MAX_HORIZONTAL);
        int z1 = JsonRead.integer(field.get("z1"), where + ".z1", -JsonRead.MAX_HORIZONTAL, JsonRead.MAX_HORIZONTAL);
        int x2 = JsonRead.integer(field.get("x2"), where + ".x2", -JsonRead.MAX_HORIZONTAL, JsonRead.MAX_HORIZONTAL);
        int z2 = JsonRead.integer(field.get("z2"), where + ".z2", -JsonRead.MAX_HORIZONTAL, JsonRead.MAX_HORIZONTAL);
        int y = JsonRead.integer(field.get("y"), where + ".y", -JsonRead.MAX_VERTICAL, JsonRead.MAX_VERTICAL);
        if (Math.abs(x2 - x1) >= FarmField.MAX_SIDE || Math.abs(z2 - z1) >= FarmField.MAX_SIDE)
            throw new IllegalArgumentException(where + " sides must be at most " + FarmField.MAX_SIDE + " blocks");
        String crop = field.has("crop") ? JsonRead.matching(field.get("crop"), where + ".crop", CROP) : "";
        String dimension = field.has("dimension") ? JsonRead.matching(field.get("dimension"), where + ".dimension", DIMENSION) : defaultDimension;
        return new FarmField(x1, z1, x2, z2, y, dimension, crop);
    }
}
