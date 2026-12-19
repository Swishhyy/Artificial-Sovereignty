package com.swishhyy.artificialsovereignty.management;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Validated "departments" decision field: each named department is replaced, or dissolved by null. */
public final class DepartmentOrder {
    public static final int MAX_DEPARTMENTS = 16;
    public static final int MAX_MEMBERS = 64;
    private static final Set<String> KEYS = Set.of("members", "officers", "permissions", "workerQuota", "defaultTemplate");

    private DepartmentOrder() {}

    /** Department name to its new definition; a null value dissolves that department. */
    public static Map<String, Department> parseAll(JsonElement value) {
        JsonObject json = StrictJson.object(value, "departments");
        if (json.size() > MAX_DEPARTMENTS) throw new IllegalArgumentException("departments allows at most " + MAX_DEPARTMENTS + " entries");
        Map<String, Department> orders = new LinkedHashMap<>();
        for (var entry : json.entrySet()) {
            if (!StrictJson.ID.matcher(entry.getKey()).matches()) throw new IllegalArgumentException("Invalid department name " + entry.getKey());
            orders.put(entry.getKey(), entry.getValue().isJsonNull() ? null : parse(entry.getKey(), StrictJson.object(entry.getValue(), "department " + entry.getKey())));
        }
        return orders;
    }

    private static Department parse(String name, JsonObject json) {
        String field = "department " + name + " ";
        StrictJson.onlyKeys(json, KEYS, "department " + name);
        Department department = new Department();
        department.members = StrictJson.distinctList(json.get("members"), field + "members", MAX_MEMBERS, StrictJson.UUID);
        if (json.has("officers")) department.officers = StrictJson.distinctList(json.get("officers"), field + "officers", MAX_MEMBERS, StrictJson.UUID);
        for (String officer : department.officers)
            if (!department.members.contains(officer)) throw new IllegalArgumentException(field + "officer " + officer + " must also be a member");
        if (json.has("permissions")) {
            department.permissions = StrictJson.distinctList(json.get("permissions"), field + "permissions", Department.PERMISSIONS.size(), StrictJson.ID);
            for (String permission : department.permissions)
                if (!Department.PERMISSIONS.contains(permission))
                    throw new IllegalArgumentException(field + "permission " + permission + " is not one of " + Department.PERMISSIONS);
        }
        if (json.has("workerQuota")) department.workerQuota = StrictJson.integer(json.get("workerQuota"), field + "workerQuota", 0, MAX_MEMBERS);
        if (json.has("defaultTemplate")) department.defaultTemplate = StrictJson.matching(json.get("defaultTemplate"), field + "defaultTemplate", StrictJson.TEMPLATE);
        return department;
    }
}
