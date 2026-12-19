package com.swishhyy.artificialsovereignty.world.management;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import java.util.Map;

/** finish_task: close the task this citizen holds as done or failed, with an optional short note. */
public final class FinishTaskAction implements WorldAction {
    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        String outcome = arguments.get("outcome");
        if (!"done".equals(outcome) && !"failed".equals(outcome)) throw new IllegalArgumentException("outcome must be done or failed");
        context.kingdom().management().finish(context.actor().getUUID().toString(), "done".equals(outcome),
            arguments.get("note"), Roster.day(context.server()));
        context.citizen().taskId = null;
        return Outcome.SUCCESS;
    }
}
