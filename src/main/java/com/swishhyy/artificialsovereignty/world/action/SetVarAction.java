package com.swishhyy.artificialsovereignty.world.action;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import java.util.Map;

/** set_var: writes the worker's own bounded variables; never touches the world. */
public final class SetVarAction implements WorldAction {
    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        context.citizen().blackboard().apply(arguments);
        return Outcome.SUCCESS;
    }
}
