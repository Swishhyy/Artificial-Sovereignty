package com.swishhyy.artificialsovereignty.world.management;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter;
import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.management.Task;
import com.swishhyy.artificialsovereignty.world.TemplateLifecycle;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import java.util.Map;

/** claim_task: claim the best task this citizen may take; switch to the task's template when it names one. */
public final class ClaimTaskAction implements WorldAction {
    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        var kingdom = context.kingdom();
        Task task = kingdom.management().claim(context.actor().getUUID().toString(), kingdom.templates::containsKey);
        if (task == null) return Outcome.FAILURE;
        var citizen = context.citizen();
        citizen.taskId = task.id;
        if (task.template == null || task.template.equals(citizen.template)) return Outcome.SUCCESS;
        // A held task may have been re-specified with a template that does not exist yet.
        BehaviorMachine machine = kingdom.templates.get(task.template);
        if (machine == null) throw new IllegalArgumentException("Task template " + task.template + " does not exist");
        var taskArguments = task.args == null || task.args.isEmpty() ? null : task.args;
        if (taskArguments != null) TemplateLifecycle.validateArguments(machine, taskArguments);
        citizen.assign(task.template, taskArguments);
        // The caller is still inside the old interpreter's tick: install the new one and return RUNNING so the
        // old machine stops stepping and the new template starts on the next tick.
        citizen.interpreter = new BehaviorInterpreter(machine, null, citizen.blackboard(), citizen.arguments);
        return Outcome.RUNNING;
    }
}
