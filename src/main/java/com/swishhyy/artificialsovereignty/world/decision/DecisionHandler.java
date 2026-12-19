package com.swishhyy.artificialsovereignty.world.decision;

import com.google.gson.JsonElement;

/**
 * Applies one extension decision field. {@code prepare} runs for every field before any field is
 * applied and may reject the whole decision by throwing IllegalArgumentException.
 */
@FunctionalInterface
public interface DecisionHandler {
    Runnable prepare(DecisionContext context, JsonElement value);
}
