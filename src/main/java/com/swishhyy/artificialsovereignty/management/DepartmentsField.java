package com.swishhyy.artificialsovereignty.management;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.llm.DecisionField;

/** Optional departments the King may define to delegate staffing within a group. */
public final class DepartmentsField implements DecisionField {
    @Override public String name() { return "departments"; }

    @Override public String reference() {
        return "{\"name\":{\"members\":[\"UUID\"],\"officers\":[\"UUID\"],\"permissions\":[\"assign_idle\",\"release_missing\",\"report\"],\"workerQuota\":2,\"defaultTemplate\":\"template ID\"}}\n"
            + "  Optional. Replaces each named department; null dissolves it. A citizen belongs to at most one department;\n"
            + "  officers must be members and act only inside their department. Permissions only gate manage_department.";
    }

    @Override public void validate(JsonElement value) {
        DepartmentOrder.parseAll(value);
    }
}
