package com.swishhyy.artificialsovereignty.world.behavior;

import com.swishhyy.artificialsovereignty.management.Department;
import com.swishhyy.artificialsovereignty.management.Management;
import com.swishhyy.artificialsovereignty.management.Task;
import com.swishhyy.artificialsovereignty.world.KingdomState;

/** Values behind ${dept.name}, ${kingdom.name} and ${task.name} (task.id, task.description or one of the held task's args). */
public final class SharedScopes {
    private SharedScopes() {}

    public static String read(KingdomState kingdom, String citizen, String scope, String name) {
        Management board = kingdom.management;
        if (board == null) return null;
        return switch (scope) {
            case "dept" -> {
                String department = board.departmentOf(citizen);
                Department shared = department == null ? null : board.departments.get(department);
                yield shared == null || shared.variables == null ? null : shared.variables.get(name);
            }
            case "kingdom" -> board.variables == null ? null : board.variables.get(name);
            case "task" -> {
                Task task = board.heldBy(citizen);
                if (task == null) yield null;
                yield switch (name) {
                    case "id" -> task.id;
                    case "description" -> task.description;
                    default -> task.args == null ? null : task.args.get(name);
                };
            }
            default -> null;
        };
    }
}
