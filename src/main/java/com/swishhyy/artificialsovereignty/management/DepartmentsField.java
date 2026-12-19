package com.swishhyy.artificialsovereignty.management;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.llm.DecisionField;

/** Optional departments the King may define to delegate staffing within a group. */
public final class DepartmentsField implements DecisionField {
    @Override public String name() { return "departments"; }

    @Override public String reference() {
        return "{\"name\":{\"members\":[\"UUID\"],\"officers\":[\"UUID\"],\"permissions\":[\"assign_idle\",\"report\"],\"workerQuota\":2,\"defaultTemplate\":\"template ID\",\n"
            + "  \"roles\":{\"foreman\":{\"permissions\":[\"assign_tasks\"],\"template\":\"foreman_v1\"}},\"roleOf\":{\"UUID\":\"foreman\"},\n"
            + "  \"shifts\":[{\"from\":0,\"to\":12000,\"template\":\"day_work\"}],\"budget\":{\"bread\":16},\"emergencyTemplate\":\"defend\"}}\n"
            + "  Optional. Replaces each named department; null dissolves it. A citizen belongs to at most one department;\n"
            + "  officers must be members and act only inside their department. Permissions " + Department.PERMISSIONS + " go to\n"
            + "  officers, or to members through their role; they only gate manage_department and never grant server power.\n"
            + "  shifts staff idle members by day ticks (0=sunrise). budget caps what members withdraw from registered storage per\n"
            + "  day (haul, transfer_items take). emergencyTemplate replaces members' work during an emergency.";
    }

    @Override public void validate(JsonElement value) {
        DepartmentOrder.parseAll(value);
    }
}
