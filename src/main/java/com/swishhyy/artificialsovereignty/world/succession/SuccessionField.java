package com.swishhyy.artificialsovereignty.world.succession;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.regex.Pattern;

/** "succession": designate or clear the King's heir. Minecraft-free structural validation. */
public final class SuccessionField implements DecisionField {
    public static final String NAME = "succession";
    private static final Pattern UUID = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"heir\":\"citizen UUID\"} designates one of your citizens as heir; {\"heir\":null} clears it."
            + " Whether an heir is honoured depends on the server's succession mode; your observation shows the current heir.";
    }

    @Override public void validate(JsonElement value) {
        heir(value);
    }

    /** The designated UUID, or null to clear. */
    public static String heir(JsonElement value) {
        if (!value.isJsonObject() || value.getAsJsonObject().size() != 1 || !value.getAsJsonObject().has("heir"))
            throw new IllegalArgumentException("succession must be {\"heir\":\"citizen UUID\"} or {\"heir\":null}");
        JsonElement heir = value.getAsJsonObject().get("heir");
        if (heir.isJsonNull()) return null;
        if (!heir.isJsonPrimitive() || !heir.getAsJsonPrimitive().isString() || !UUID.matcher(heir.getAsString()).matches())
            throw new IllegalArgumentException("succession heir must be a lowercase citizen UUID or null");
        return heir.getAsString();
    }
}
