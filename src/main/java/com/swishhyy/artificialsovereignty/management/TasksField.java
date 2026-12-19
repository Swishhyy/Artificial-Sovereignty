package com.swishhyy.artificialsovereignty.management;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.llm.DecisionField;

/** Optional task board the King may use or ignore. */
public final class TasksField implements DecisionField {
    @Override public String name() { return "tasks"; }

    @Override public String reference() {
        return "[{\"id\":\"t1\",\"description\":\"text\",\"department\":\"name\",\"priority\":0-9,\"requires\":{\"item\":count},"
            + "\"dependsOn\":[\"t0\"],\"deadlineDay\":12,\"assignee\":\"citizen UUID\",\"template\":\"template ID\",\"args\":{\"key\":\"text\"}}]\n"
            + "  Optional task board. Same id replaces the task (a closed task reopens). {\"op\":\"cancel\",\"id\":\"t1\"} cancels;\n"
            + "  {\"op\":\"release\",\"id\":\"t1\"} unclaims. At most " + TaskOrder.MAX_ORDERS + " orders per decision and "
            + Management.MAX_ACTIVE_TASKS + " open tasks; no dependency cycles.\n"
            + "  A task is claimable once every dependency is done; failed or cancelled dependencies block it.\n"
            + "  requires and args are notes for your planning and officer reports; they are not consumed or passed to templates.";
    }

    @Override public void validate(JsonElement value) {
        TaskOrder.parseAll(value);
    }
}
