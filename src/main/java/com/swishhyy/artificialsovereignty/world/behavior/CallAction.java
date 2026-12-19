package com.swishhyy.artificialsovereignty.world.behavior;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter;
import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.TemplateLifecycle;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * call: runs another template as a subroutine until it reaches STOP, then continues here with SUCCESS when
 * it ended through a success and FAILURE otherwise. Other arguments fill the callee's declared parameters.
 */
public final class CallAction implements WorldAction {
    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        CitizenState citizen = context.citizen();
        String state = citizen.interpreter.currentState();
        Boolean result = CallStack.takeResult(citizen, state);
        if (result != null) return result ? Outcome.SUCCESS : Outcome.FAILURE;
        String id = arguments.get("template");
        BehaviorMachine callee = id == null ? null : context.kingdom().templates.get(id);
        if (callee == null)
            throw new IllegalArgumentException("call: template '" + id + "' does not exist; known: " + context.kingdom().templates.keySet());
        Map<String, String> calleeArguments = new LinkedHashMap<>(arguments);
        calleeArguments.remove("template");
        TemplateLifecycle.validateArguments(callee, calleeArguments);
        CallStack.enter(citizen, state, callee, calleeArguments);
        // Still inside the caller's tick: install the callee now and return RUNNING so the caller stops stepping.
        citizen.interpreter = new BehaviorInterpreter(callee, null, citizen.blackboard(), citizen.arguments);
        return Outcome.RUNNING;
    }
}
