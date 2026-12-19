package com.swishhyy.artificialsovereignty.llm;

import com.google.gson.JsonElement;

/**
 * An optional top-level field of a King decision added beyond the original schema.
 * Validation here is structural and Minecraft-free; the world-side handler applies it.
 */
public interface DecisionField {
    String name();

    /** One or more lines shown to the King describing the field's JSON shape and meaning. */
    String reference();

    /** Throw IllegalArgumentException with a reason the King can act on. */
    void validate(JsonElement value);
}
