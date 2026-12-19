package com.swishhyy.artificialsovereignty.world.behavior;

import com.swishhyy.artificialsovereignty.management.Department;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.construction.Sites;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import java.util.Map;

/**
 * Daily per-department limits on withdrawals from registered storage by haul, and by transfer_items
 * direction=take at a registered storage's position. Only items actually gained count against the budget.
 */
final class DepartmentBudget {
    private DepartmentBudget() {}

    /** The full item ID this step may withdraw under a budget, or null when no budget applies; throws when exhausted. */
    static String check(KingdomState kingdom, CitizenState citizen, String holder, Villager actor, String action, Map<String, String> arguments, long day) {
        if (kingdom.management == null || !withdraws(kingdom, citizen, actor, action, arguments)) return null;
        Department department = department(kingdom, holder);
        String item = arguments.get("item");
        if (department == null || department.budget == null || item == null) return null;
        String id = item.contains(":") ? item : "minecraft:" + item;
        if (!department.budget.containsKey(id)) return null;
        int wanted = count(arguments.get("count"));
        int allowance = department.allowance(id, day);
        if (allowance < wanted)
            throw new IllegalArgumentException(action + ": department budget allows " + allowance + " more " + id + " today (limit "
                + department.budget.get(id) + " per day); ask the King or an officer, or take fewer");
        return id;
    }

    static void record(KingdomState kingdom, String holder, String item, int gained, long day) {
        Department department = department(kingdom, holder);
        if (department != null && gained > 0) department.recordWithdrawal(item, gained, day);
    }

    private static Department department(KingdomState kingdom, String holder) {
        String name = kingdom.management.departmentOf(holder);
        return name == null ? null : kingdom.management.departments.get(name);
    }

    private static boolean withdraws(KingdomState kingdom, CitizenState citizen, Villager actor, String action, Map<String, String> arguments) {
        if (action.equals("haul")) return true;
        if (!action.equals("transfer_items") || !"take".equals(arguments.get("direction")) || !"chest".equals(arguments.get("target"))
            || kingdom.construction == null) return false;
        Integer x = number(arguments.get("x")), y = number(arguments.get("y")), z = number(arguments.get("z"));
        if (x == null || y == null || z == null) return remembered(kingdom, citizen, actor);
        return registered(kingdom, actor, new net.minecraft.core.BlockPos(x, y, z));
    }

    /** transfer_items at the remembered block (no offsets) withdraws from storage when that block is registered. */
    private static boolean remembered(KingdomState kingdom, CitizenState citizen, Villager actor) {
        if (citizen.targetBlock == null) return false;
        return registered(kingdom, actor, net.minecraft.core.BlockPos.of(citizen.targetBlock));
    }

    /** Either half of a registered double chest counts, since transfer_items opens the whole chest from both. */
    private static boolean registered(KingdomState kingdom, Villager actor, net.minecraft.core.BlockPos pos) {
        ServerLevel level = (ServerLevel) actor.level();
        String dimension = Sites.dimension(level);
        return kingdom.construction.storage().sites.values().stream().anyMatch(site -> site.dimension.equals(dimension)
            && com.swishhyy.artificialsovereignty.world.logistics.StorageAccess.sameContainer(level,
                com.swishhyy.artificialsovereignty.world.logistics.StorageAccess.pos(site), pos));
    }

    private static Integer number(String value) {
        if (value == null) return null;
        try {
            return Integer.valueOf(value.strip());
        } catch (NumberFormatException malformed) {
            throw new IllegalArgumentException("transfer_items coordinate must be a whole number, got '" + value + "'");
        }
    }

    private static int count(String value) {
        if (value == null) return 1;
        try {
            return Math.max(1, Integer.parseInt(value.strip()));
        } catch (NumberFormatException malformed) {
            throw new IllegalArgumentException("count must be a whole number, got '" + value + "'");
        }
    }
}
