package com.swishhyy.artificialsovereignty.world.action;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.management.Department;
import com.swishhyy.artificialsovereignty.management.Management;
import java.util.Map;

/**
 * set_var: writes bounded variables; never touches the world. scope=self (default) is the worker's own,
 * department is shared by its department's members, kingdom by every actor of the kingdom.
 */
public final class SetVarAction implements WorldAction {
    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        String scope = arguments.getOrDefault("scope", "self");
        switch (scope) {
            case "self" -> context.citizen().blackboard().apply(arguments);
            case "department" -> {
                Management board = context.kingdom().management();
                String name = board.departmentOf(context.actor().getUUID().toString());
                if (name == null)
                    throw new IllegalArgumentException("set_var scope=department: this citizen is in no department; use scope=kingdom or self");
                board.departments.get(name).variables().apply(arguments, Department.MAX_SHARED_VARIABLES);
            }
            case "kingdom" -> context.kingdom().management().variables().apply(arguments, Management.MAX_KINGDOM_VARIABLES);
            default -> throw new IllegalArgumentException("set_var scope must be self, department or kingdom, got '" + scope
                + "'; e.g. {\"name\":\"site\",\"value\":\"north\",\"scope\":\"kingdom\"}");
        }
        return Outcome.SUCCESS;
    }
}
