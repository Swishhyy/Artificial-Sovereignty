package com.swishhyy.artificialsovereignty.world.action;

import com.swishhyy.artificialsovereignty.behavior.PrimitiveCatalog;
import java.util.HashMap;
import java.util.Map;

/**
 * Implementations of primitives added after the original core set. Each entry must also be listed
 * in {@link PrimitiveCatalog} so that validation and the King's reference include it.
 */
public final class ActionRegistry {
    private static final Map<String, WorldAction> ACTIONS = new HashMap<>();

    static {
        register("claim_task", new com.swishhyy.artificialsovereignty.world.management.ClaimTaskAction());
        register("finish_task", new com.swishhyy.artificialsovereignty.world.management.FinishTaskAction());
        register("manage_department", new com.swishhyy.artificialsovereignty.world.management.ManageDepartmentAction());
    }

    private ActionRegistry() {}

    private static void register(String name, WorldAction action) {
        if (!PrimitiveCatalog.contains(name)) throw new IllegalStateException("Primitive not in catalog: " + name);
        if (ACTIONS.put(name, action) != null) throw new IllegalStateException("Duplicate action " + name);
    }

    public static WorldAction get(String name) {
        return ACTIONS.get(name);
    }
}
