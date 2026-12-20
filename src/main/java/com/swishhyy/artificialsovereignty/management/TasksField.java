package com.swishhyy.artificialsovereignty.management;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.llm.DecisionField;

/** Optional task board the King may use or ignore. */
public final class TasksField implements DecisionField {
    @Override public String name() { return "tasks"; }

    @Override public String reference() {
        return "[{\"id\":\"t1\",\"description\":\"text\",\"department\":\"name\",\"priority\":0-9,\"requires\":{\"item\":count},"
            + "\"dependsOn\":[\"t0\"],\"deadlineDay\":12,\"assignee\":\"citizen UUID\",\"template\":\"template ID\",\"args\":{\"key\":\"text\"},"
            + "\"slots\":1-" + TaskOrder.MAX_SLOTS + ",\"reserve\":\"storage name\"}]\n"
            + "  Optional task board. Same id replaces the task (a closed task reopens). {\"op\":\"cancel\",\"id\":\"t1\"} cancels;\n"
            + "  {\"op\":\"release\",\"id\":\"t1\"} unclaims. At most " + TaskOrder.MAX_ORDERS + " orders per decision and "
            + Management.MAX_ACTIVE_TASKS + " open tasks; no dependency cycles.\n"
            + "  A task is claimable once every dependency is done; failed or cancelled dependencies block it.\n"
            + "  slots>1 lets that many citizens hold the task together; it is done when the last finishes. reserve holds the\n"
            + "  requires items in that registered storage for the claimant (shortfalls show as unmet). Templates read args as\n"
            + "  ${task.<key>}; requires are otherwise planning notes, nothing consumes them automatically.";
    }

    @Override public void validate(JsonElement value) {
        TaskOrder.parseAll(value);
    }
}
