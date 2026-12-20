package com.swishhyy.artificialsovereignty.world.military;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.military.DefendField;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/** Applies the King's "defend" list after checking every type exists. */
public final class DefendHandler implements DecisionHandler {
    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        var types = DefendField.types(value);
        for (String type : types)
            if (!BuiltInRegistries.ENTITY_TYPE.containsKey(Identifier.withDefaultNamespace(type)))
                throw new IllegalArgumentException("defend: no mob type named " + type);
        return () -> context.kingdom().defendAgainst = new java.util.HashSet<>(types);
    }
}
