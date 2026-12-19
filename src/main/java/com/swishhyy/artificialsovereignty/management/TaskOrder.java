package com.swishhyy.artificialsovereignty.management;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** One validated entry of the "tasks" decision field: create/replace, cancel or release a task. */
public record TaskOrder(Operation operation, String id, Task specification) {
    public enum Operation { UPSERT, CANCEL, RELEASE }

    public static final int MAX_ORDERS = 32;
    public static final int MAX_DESCRIPTION = 200;
    public static final int MAX_REQUIREMENTS = 8;
    public static final int MAX_REQUIRED_COUNT = 4096;
    public static final int MAX_DEPENDENCIES = 8;
    public static final int MAX_ARGS = 8;
    public static final int MAX_ARG_LENGTH = 100;
    public static final int MAX_DEADLINE_DAY = 1_000_000;
    public static final int DEFAULT_PRIORITY = 5;
    private static final Set<String> KEYS = Set.of("op", "id", "description", "department", "priority", "requires",
        "dependsOn", "deadlineDay", "assignee", "template", "args");

    public static List<TaskOrder> parseAll(JsonElement value) {
        List<TaskOrder> orders = new ArrayList<>();
        for (JsonElement entry : StrictJson.array(value, "tasks", MAX_ORDERS)) orders.add(parse(StrictJson.object(entry, "tasks entry")));
        return orders;
    }

    private static TaskOrder parse(JsonObject json) {
        StrictJson.onlyKeys(json, KEYS, "task");
        String id = StrictJson.matching(json.get("id"), "task id", StrictJson.ID);
        String op = json.has("op") ? StrictJson.text(json.get("op"), "task " + id + " op", 16) : "upsert";
        return switch (op) {
            case "upsert" -> new TaskOrder(Operation.UPSERT, id, specification(id, json));
            case "cancel" -> new TaskOrder(Operation.CANCEL, id, null);
            case "release" -> new TaskOrder(Operation.RELEASE, id, null);
            default -> throw new IllegalArgumentException("task " + id + " op must be upsert, cancel or release");
        };
    }

    private static Task specification(String id, JsonObject json) {
        String field = "task " + id + " ";
        Task task = new Task();
        task.id = id;
        task.description = StrictJson.text(json.get("description"), field + "description", MAX_DESCRIPTION);
        if (json.has("department")) task.department = StrictJson.matching(json.get("department"), field + "department", StrictJson.ID);
        task.priority = json.has("priority") ? StrictJson.integer(json.get("priority"), field + "priority", 0, 9) : DEFAULT_PRIORITY;
        if (json.has("requires")) task.requires = requirements(StrictJson.object(json.get("requires"), field + "requires"), field);
        if (json.has("dependsOn")) {
            task.dependsOn = StrictJson.distinctList(json.get("dependsOn"), field + "dependsOn", MAX_DEPENDENCIES, StrictJson.ID);
            if (task.dependsOn.contains(id)) throw new IllegalArgumentException(field + "cannot depend on itself");
        }
        if (json.has("deadlineDay")) task.deadlineDay = (long) StrictJson.integer(json.get("deadlineDay"), field + "deadlineDay", 0, MAX_DEADLINE_DAY);
        if (json.has("assignee")) task.assignee = StrictJson.matching(json.get("assignee"), field + "assignee", StrictJson.UUID);
        if (json.has("template")) task.template = StrictJson.matching(json.get("template"), field + "template", StrictJson.TEMPLATE);
        if (json.has("args")) task.args = StrictJson.stringMap(json.get("args"), field + "args", MAX_ARGS, MAX_ARG_LENGTH);
        return task;
    }

    private static Map<String, Integer> requirements(JsonObject json, String field) {
        if (json.size() > MAX_REQUIREMENTS) throw new IllegalArgumentException(field + "requires allows at most " + MAX_REQUIREMENTS + " items");
        Map<String, Integer> requires = new LinkedHashMap<>();
        for (var entry : json.entrySet()) {
            if (!StrictJson.ITEM.matcher(entry.getKey()).matches()) throw new IllegalArgumentException(field + "requires has invalid item ID " + entry.getKey());
            String item = entry.getKey().contains(":") ? entry.getKey() : "minecraft:" + entry.getKey();
            requires.merge(item, StrictJson.integer(entry.getValue(), field + "requires." + entry.getKey(), 1, MAX_REQUIRED_COUNT), Integer::sum);
        }
        return requires;
    }
}
