package com.swishhyy.artificialsovereignty.world.decision;

import com.swishhyy.artificialsovereignty.llm.DecisionFields;
import java.util.HashMap;
import java.util.Map;

/** World-side appliers for fields registered in {@link DecisionFields}. */
public final class DecisionHandlers {
    private static final Map<String, DecisionHandler> HANDLERS = new HashMap<>();

    static {
        register("tasks", new com.swishhyy.artificialsovereignty.world.management.TasksDecision());
        register("departments", new com.swishhyy.artificialsovereignty.world.management.DepartmentsDecision());
    }

    private DecisionHandlers() {}

    private static void register(String field, DecisionHandler handler) {
        if (DecisionFields.get(field) == null) throw new IllegalStateException("Decision field not registered: " + field);
        if (HANDLERS.put(field, handler) != null) throw new IllegalStateException("Duplicate handler " + field);
    }

    public static DecisionHandler get(String field) {
        return HANDLERS.get(field);
    }
}
