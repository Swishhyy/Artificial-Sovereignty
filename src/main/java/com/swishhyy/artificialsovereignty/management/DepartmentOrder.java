package com.swishhyy.artificialsovereignty.management;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Validated "departments" decision field: each named department is replaced, or dissolved by null. */
public final class DepartmentOrder {
    public static final int MAX_DEPARTMENTS = 16;
    public static final int MAX_MEMBERS = 64;
    public static final int MAX_ROLES = 8;
    public static final int MAX_SHIFTS = 4;
    public static final int MAX_BUDGET_ITEMS = 8;
    public static final int MAX_BUDGET_COUNT = 4096;
    static final String EXAMPLE = "{\"farm\":{\"members\":[\"<uuid>\"],\"officers\":[\"<uuid>\"],\"permissions\":[\"assign_idle\",\"report\"],\"defaultTemplate\":\"farmer\"}}";
    private static final Set<String> KEYS = Set.of("members", "officers", "permissions", "workerQuota", "defaultTemplate",
        "roles", "roleOf", "shifts", "budget", "emergencyTemplate");
    private static final Set<String> ROLE_KEYS = Set.of("permissions", "template");
    private static final Set<String> SHIFT_KEYS = Set.of("from", "to", "template");

    private DepartmentOrder() {}

    /** Department name to its new definition; a null value dissolves that department. */
    public static Map<String, Department> parseAll(JsonElement value) {
        JsonObject json = StrictJson.object(value, "departments", EXAMPLE);
        if (json.size() > MAX_DEPARTMENTS)
            throw StrictJson.invalid("departments", "allows at most " + MAX_DEPARTMENTS + " entries, got " + json.size(), EXAMPLE);
        Map<String, Department> orders = new LinkedHashMap<>();
        for (var entry : json.entrySet()) {
            if (!StrictJson.ID.matcher(entry.getKey()).matches())
                throw StrictJson.invalid("departments", "name '" + entry.getKey() + "' must be 1-32 lowercase letters, digits, '_' or '-'", EXAMPLE);
            orders.put(entry.getKey(), entry.getValue().isJsonNull() ? null
                : parse(entry.getKey(), StrictJson.object(entry.getValue(), "department " + entry.getKey(), EXAMPLE)));
        }
        return orders;
    }

    private static Department parse(String name, JsonObject json) {
        String field = "department " + name + " ";
        StrictJson.onlyKeys(json, KEYS, "department " + name);
        Department department = new Department();
        department.members = StrictJson.distinctList(json.get("members"), field + "members", MAX_MEMBERS, StrictJson.UUID, StrictJson.UUID_EXAMPLE);
        if (json.has("officers"))
            department.officers = StrictJson.distinctList(json.get("officers"), field + "officers", MAX_MEMBERS, StrictJson.UUID, StrictJson.UUID_EXAMPLE);
        for (String officer : department.officers)
            if (!department.members.contains(officer))
                throw StrictJson.invalid(field + "officers", "lists " + officer + ", who is not in members; officers must also be members",
                    "\"members\":[\"" + officer + "\"],\"officers\":[\"" + officer + "\"]");
        if (json.has("permissions")) department.permissions = permissions(json.get("permissions"), field + "permissions");
        if (json.has("workerQuota")) department.workerQuota = StrictJson.integer(json.get("workerQuota"), field + "workerQuota", 0, MAX_MEMBERS);
        if (json.has("defaultTemplate"))
            department.defaultTemplate = StrictJson.matching(json.get("defaultTemplate"), field + "defaultTemplate", StrictJson.TEMPLATE, "\"farmer\"");
        if (json.has("roles")) department.roles = roles(json.get("roles"), field + "roles");
        if (json.has("roleOf")) department.roleOf = roleOf(json.get("roleOf"), field + "roleOf", department);
        if (json.has("shifts")) department.shifts = shifts(json.get("shifts"), field + "shifts");
        if (json.has("budget")) department.budget = StrictJson.itemCounts(json.get("budget"), field + "budget", MAX_BUDGET_ITEMS, MAX_BUDGET_COUNT);
        if (json.has("emergencyTemplate"))
            department.emergencyTemplate = StrictJson.matching(json.get("emergencyTemplate"), field + "emergencyTemplate", StrictJson.TEMPLATE, "\"defend_gate\"");
        return department;
    }

    private static List<String> permissions(JsonElement value, String field) {
        List<String> permissions = StrictJson.distinctList(value, field, Department.PERMISSIONS.size(), StrictJson.ID, "\"assign_idle\"");
        for (String permission : permissions)
            if (!Department.PERMISSIONS.contains(permission))
                throw StrictJson.invalid(field, "'" + permission + "' is not one of " + Department.PERMISSIONS, "[\"assign_idle\",\"report\"]");
        return permissions;
    }

    private static Map<String, Department.Role> roles(JsonElement value, String field) {
        String example = "{\"foreman\":{\"permissions\":[\"assign_tasks\"],\"template\":\"foreman_v1\"},\"miner\":{\"template\":\"miner_v1\"}}";
        JsonObject json = StrictJson.object(value, field, example);
        if (json.size() > MAX_ROLES) throw StrictJson.invalid(field, "allows at most " + MAX_ROLES + " roles, got " + json.size(), example);
        Map<String, Department.Role> roles = new LinkedHashMap<>();
        for (var entry : json.entrySet()) {
            if (!StrictJson.ID.matcher(entry.getKey()).matches()) throw StrictJson.invalid(field, "role name '" + entry.getKey() + "' must match " + StrictJson.ID.pattern(), example);
            String where = field + "." + entry.getKey();
            JsonObject role = StrictJson.object(entry.getValue(), where, example);
            StrictJson.onlyKeys(role, ROLE_KEYS, where);
            List<String> permissions = role.has("permissions") ? permissions(role.get("permissions"), where + " permissions") : List.of();
            String template = role.has("template") ? StrictJson.matching(role.get("template"), where + " template", StrictJson.TEMPLATE, "\"miner_v1\"") : null;
            roles.put(entry.getKey(), new Department.Role(permissions, template));
        }
        return roles;
    }

    private static Map<String, String> roleOf(JsonElement value, String field, Department department) {
        String example = "{\"<member uuid>\":\"foreman\"}";
        JsonObject json = StrictJson.object(value, field, example);
        Map<String, String> roleOf = new LinkedHashMap<>();
        for (var entry : json.entrySet()) {
            if (!department.members.contains(entry.getKey()))
                throw StrictJson.invalid(field, "names " + entry.getKey() + ", who is not in members", example);
            String role = StrictJson.matching(entry.getValue(), field + "." + entry.getKey(), StrictJson.ID, "\"foreman\"");
            if (department.roles == null || !department.roles.containsKey(role))
                throw StrictJson.invalid(field, "role '" + role + "' is not defined in roles " + (department.roles == null ? "{}" : department.roles.keySet()),
                    "\"roles\":{\"" + role + "\":{\"permissions\":[]}},\"roleOf\":{\"" + entry.getKey() + "\":\"" + role + "\"}");
            roleOf.put(entry.getKey(), role);
        }
        return roleOf;
    }

    private static List<Department.Shift> shifts(JsonElement value, String field) {
        String example = "[{\"from\":0,\"to\":12000,\"template\":\"day_farmer\"},{\"from\":12000,\"to\":0,\"template\":\"night_guard\"}]";
        List<Department.Shift> shifts = new ArrayList<>();
        for (JsonElement entry : StrictJson.array(value, field, MAX_SHIFTS, example)) {
            JsonObject shift = StrictJson.object(entry, field + " entry", example);
            StrictJson.onlyKeys(shift, SHIFT_KEYS, field + " entry");
            int from = StrictJson.integer(shift.get("from"), field + " from", 0, 23999);
            int to = StrictJson.integer(shift.get("to"), field + " to", 0, 23999);
            if (from == to) throw StrictJson.invalid(field, "entry from and to must differ (day ticks 0-23999)", example);
            shifts.add(new Department.Shift(from, to, StrictJson.matching(shift.get("template"), field + " template", StrictJson.TEMPLATE, "\"day_farmer\"")));
        }
        return shifts;
    }
}
