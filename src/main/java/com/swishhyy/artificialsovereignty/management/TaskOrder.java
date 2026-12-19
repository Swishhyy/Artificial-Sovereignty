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
    public static final int MAX_SLOTS = 8;
    static final String EXAMPLE = "{\"id\":\"t1\",\"description\":\"stock the granary\",\"department\":\"farm\",\"priority\":5}";
    private static final Set<String> KEYS = Set.of("op", "id", "description", "department", "priority", "requires",
        "dependsOn", "deadlineDay", "assignee", "template", "args", "slots", "reserve");

    public static List<TaskOrder> parseAll(JsonElement value) {
        List<TaskOrder> orders = new ArrayList<>();
        for (JsonElement entry : StrictJson.array(value, "tasks", MAX_ORDERS, "[" + EXAMPLE + "]"))
            orders.add(parse(StrictJson.object(entry, "tasks entry", EXAMPLE)));
        return orders;
    }

    private static TaskOrder parse(JsonObject json) {
        StrictJson.onlyKeys(json, KEYS, "task");
        String id = StrictJson.matching(json.get("id"), "task id", StrictJson.ID, "\"t1\"");
        String op = json.has("op") ? StrictJson.text(json.get("op"), "task " + id + " op", 16, "\"cancel\"") : "upsert";
        return switch (op) {
            case "upsert" -> new TaskOrder(Operation.UPSERT, id, specification(id, json));
            case "cancel" -> new TaskOrder(Operation.CANCEL, id, null);
            case "release" -> new TaskOrder(Operation.RELEASE, id, null);
            default -> throw new IllegalArgumentException("task " + id + " op must be upsert, cancel or release, got '" + op
                + "'; e.g. {\"op\":\"cancel\",\"id\":\"" + id + "\"}");
        };
    }

    private static Task specification(String id, JsonObject json) {
        String field = "task " + id + " ";
        Task task = new Task();
        task.id = id;
        task.description = StrictJson.text(json.get("description"), field + "description", MAX_DESCRIPTION, "\"stock the granary\"");
        if (json.has("department")) task.department = StrictJson.matching(json.get("department"), field + "department", StrictJson.ID, "\"farm\"");
        task.priority = json.has("priority") ? StrictJson.integer(json.get("priority"), field + "priority", 0, 9) : DEFAULT_PRIORITY;
        if (json.has("requires")) task.requires = StrictJson.itemCounts(json.get("requires"), field + "requires", MAX_REQUIREMENTS, MAX_REQUIRED_COUNT);
        if (json.has("dependsOn")) {
            task.dependsOn = StrictJson.distinctList(json.get("dependsOn"), field + "dependsOn", MAX_DEPENDENCIES, StrictJson.ID, "\"t0\"");
            if (task.dependsOn.contains(id)) throw new IllegalArgumentException(field + "dependsOn cannot list the task itself; e.g. \"dependsOn\":[\"t0\"]");
        }
        if (json.has("deadlineDay")) task.deadlineDay = (long) StrictJson.integer(json.get("deadlineDay"), field + "deadlineDay", 0, MAX_DEADLINE_DAY);
        if (json.has("assignee")) task.assignee = StrictJson.matching(json.get("assignee"), field + "assignee", StrictJson.UUID, StrictJson.UUID_EXAMPLE);
        if (json.has("template")) task.template = StrictJson.matching(json.get("template"), field + "template", StrictJson.TEMPLATE, "\"farmer_v2\"");
        if (json.has("slots")) {
            task.slots = StrictJson.integer(json.get("slots"), field + "slots", 1, MAX_SLOTS);
            if (task.assignee != null && task.slots > 1)
                throw new IllegalArgumentException(field + "slots above 1 cannot be combined with one assignee; drop \"assignee\" or use \"slots\":1");
        }
        if (json.has("reserve")) {
            task.reserve = StrictJson.matching(json.get("reserve"), field + "reserve", StrictJson.ID, "\"granary\"");
            if (task.requires.isEmpty())
                throw new IllegalArgumentException(field + "reserve needs requires to say what to reserve; e.g. \"requires\":{\"bread\":8},\"reserve\":\"granary\"");
        }
        if (json.has("args")) task.args = StrictJson.stringMap(json.get("args"), field + "args", MAX_ARGS, MAX_ARG_LENGTH);
        return task;
    }
}
