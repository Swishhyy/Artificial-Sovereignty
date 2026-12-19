package com.swishhyy.artificialsovereignty.logistics;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.construction.JsonRead;
import com.swishhyy.artificialsovereignty.economy.EconomyField;
import com.swishhyy.artificialsovereignty.economy.EconomyRecords;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** The "requests" decision field: standing material requests that deliver_request haulers work off. */
public final class RequestsField implements DecisionField {
    public static final String NAME = "requests";
    public static final int MAX_COUNT = 4096;
    public static final int MAX_PRIORITY = 100;
    private static final Set<String> KEYS = Set.of("item", "count", "to", "from", "priority");
    private static final Pattern DESTINATION = Pattern.compile("(project:)?[a-z0-9_-]{1,32}");

    /** A request to create or replace; a null value in {@link #parse} cancels that request. */
    public record Order(String item, int count, String to, String from, int priority) {}

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"stone_for_hall\":{\"item\":\"minecraft:cobblestone\",\"count\":128,\"to\":\"project:hall\",\"from\":\"quarry\",\"priority\":5},\"old\":\"\"}\n"
            + "  standing material requests (at most " + EconomyRecords.MAX_REQUESTS + "): to is a storage or project:<id>, from is an optional\n"
            + "  source storage (default: the counted storage holding most), item may be \"currency\". \"\" cancels. Citizens running\n"
            + "  deliver_request haul them in real loads; a request closes once its count is delivered.";
    }

    @Override public void validate(JsonElement value) {
        parse(value);
    }

    public static Map<String, Order> parse(JsonElement value) {
        JsonObject requests = JsonRead.object(value, NAME);
        if (requests.size() > EconomyRecords.MAX_REQUESTS)
            throw new IllegalArgumentException(NAME + " allows at most " + EconomyRecords.MAX_REQUESTS + " entries");
        Map<String, Order> orders = new LinkedHashMap<>();
        for (var entry : requests.entrySet()) {
            String id = entry.getKey();
            String field = NAME + "." + id;
            if (!JsonRead.NAME.matcher(id).matches()) throw new IllegalArgumentException("Invalid request id " + id + "; use " + JsonRead.NAME);
            if (JsonRead.isString(entry.getValue()) && entry.getValue().getAsString().isEmpty()) {
                orders.put(id, null);
                continue;
            }
            JsonObject request = JsonRead.object(entry.getValue(), field);
            JsonRead.onlyKeys(request, KEYS, field);
            String from = request.has("from") ? JsonRead.matching(request.get("from"), field + ".from", JsonRead.NAME) : null;
            int priority = request.has("priority") ? JsonRead.integer(request.get("priority"), field + ".priority", -MAX_PRIORITY, MAX_PRIORITY) : 0;
            orders.put(id, new Order(JsonRead.matching(request.get("item"), field + ".item", EconomyField.ITEM),
                JsonRead.integer(request.get("count"), field + ".count", 1, MAX_COUNT),
                JsonRead.matching(request.get("to"), field + ".to", DESTINATION), from, priority));
        }
        return orders;
    }
}
