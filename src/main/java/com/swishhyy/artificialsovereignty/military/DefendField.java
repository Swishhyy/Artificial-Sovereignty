package com.swishhyy.artificialsovereignty.military;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.construction.JsonRead;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Pattern;

/** "defend": mob types every member attacks on sight near them, replacing the list; [] clears it. Minecraft-free. */
public final class DefendField implements DecisionField {
    public static final String NAME = "defend";
    public static final int MAX_TYPES = 16;
    private static final Pattern TYPE = Pattern.compile("(minecraft:)?[a-z0-9_]{1,40}");

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "[\"wolf\"]: extra mob types to attack on sight ([] clears). Every hostile mob (zombie, skeleton, spider, creeper...) attacks your people and is fought on sight already; creepers explode, so wall them out.";
    }

    @Override public void validate(JsonElement value) {
        types(value);
    }

    /** The listed types without the minecraft: prefix. */
    public static Set<String> types(JsonElement value) {
        if (!value.isJsonArray() || value.getAsJsonArray().size() > MAX_TYPES)
            throw new IllegalArgumentException("defend must be a list of up to " + MAX_TYPES + " mob types, e.g. [\"zombie\"]");
        Set<String> types = new LinkedHashSet<>();
        for (JsonElement entry : value.getAsJsonArray()) {
            if (!JsonRead.isString(entry) || !TYPE.matcher(entry.getAsString()).matches())
                throw new IllegalArgumentException("defend entries are mob type IDs such as zombie or minecraft:spider");
            String type = entry.getAsString().replace("minecraft:", "");
            if (type.equals("player")) throw new IllegalArgumentException("defend cannot list players; set a relationship instead");
            types.add(type);
        }
        return types;
    }
}
