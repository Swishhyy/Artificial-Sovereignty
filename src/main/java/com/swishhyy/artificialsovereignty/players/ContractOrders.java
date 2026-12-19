package com.swishhyy.artificialsovereignty.players;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The King's validated "contracts" field: contracts to post or replace and contract IDs to withdraw. */
public record ContractOrders(List<Contract> post, List<String> withdraw) {
    public static final int MAX_ORDERS = 8;
    public static final int MAX_DESCRIPTION = 160;
    public static final int MAX_ITEM_KINDS = 4;
    public static final int MAX_ITEM_COUNT = 256;
    public static final int MAX_COMPLETIONS = 1000;
    private static final long MAX_DAY = 10_000_000L;
    private static final String ID_PATTERN = "[a-z0-9_-]{1,32}";
    private static final Set<String> FIELD_KEYS = Set.of("post", "withdraw");
    private static final Set<String> CONTRACT_KEYS = Set.of("id", "description", "deliver", "reward", "expiresDay", "maxCompletions",
        "kind", "target", "amount", "radius");

    public static ContractOrders parse(JsonElement value) {
        JsonObject field = object(value, "contracts");
        for (String key : field.keySet())
            if (!FIELD_KEYS.contains(key)) throw new IllegalArgumentException("contracts has unknown key " + key + "; use post and withdraw");
        List<Contract> post = new ArrayList<>();
        List<String> withdraw = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        if (field.has("post")) for (JsonElement entry : array(field.get("post"), "contracts.post")) {
            Contract contract = contract(entry);
            if (ids.contains(contract.id())) throw new IllegalArgumentException("Contract " + contract.id() + " appears twice");
            ids.add(contract.id());
            post.add(contract);
        }
        if (field.has("withdraw")) for (JsonElement entry : array(field.get("withdraw"), "contracts.withdraw")) {
            String id = id(entry, "contracts.withdraw");
            if (ids.contains(id)) throw new IllegalArgumentException("Contract " + id + " appears twice");
            ids.add(id);
            withdraw.add(id);
        }
        if (ids.isEmpty()) throw new IllegalArgumentException("contracts needs at least one post or withdraw entry");
        return new ContractOrders(List.copyOf(post), List.copyOf(withdraw));
    }

    /** Withdrawals first, then posts. A failure can leave the board half-changed, so try it on a copy first. */
    public void apply(ContractBoard board, long day, int maxContracts) {
        for (String id : withdraw) board.withdraw(id);
        for (Contract contract : post) board.post(contract.posted(day), day, maxContracts);
    }

    private static Contract contract(JsonElement element) {
        JsonObject fields = object(element, "contracts.post entry");
        String id = id(fields.get("id"), "contract id");
        String where = "contract " + id;
        for (String key : fields.keySet())
            if (!CONTRACT_KEYS.contains(key)) throw new IllegalArgumentException(where + " has unknown key " + key + "; allowed " + CONTRACT_KEYS);
        String description = text(fields.get("description"), where + " description");
        ContractKind kind = fields.has("kind") ? ContractKind.parse(text(fields.get("kind"), where + " kind")) : ContractKind.DELIVER;
        if (kind != ContractKind.DELIVER && fields.has("deliver"))
            throw new IllegalArgumentException(where + ": only deliver contracts take deliver items");
        Map<String, Integer> deliver = kind == ContractKind.DELIVER ? items(fields.get("deliver"), where + " deliver") : Map.of();
        Map<String, Integer> reward = items(fields.get("reward"), where + " reward");
        new Exchange(deliver, reward); // rejects an item asked for and paid at once
        Long expiresDay = fields.has("expiresDay") ? whole(fields.get("expiresDay"), 1, MAX_DAY, where + " expiresDay") : null;
        Integer maxCompletions = fields.has("maxCompletions")
            ? (int) whole(fields.get("maxCompletions"), 1, MAX_COMPLETIONS, where + " maxCompletions") : null;
        String target = fields.has("target") ? text(fields.get("target"), where + " target") : null;
        Integer amount = fields.has("amount") ? (int) whole(fields.get("amount"), 1, ContractKind.MAX_MINUTES, where + " amount") : null;
        Integer radius = fields.has("radius") ? (int) whole(fields.get("radius"), 1, 64, where + " radius") : null;
        target = kind.validate(target, amount, radius, where);
        return new Contract(id, description, deliver, reward, expiresDay, maxCompletions, 0, 0,
            kind == ContractKind.DELIVER ? null : kind.id(), target, amount, radius);
    }

    private static Map<String, Integer> items(JsonElement element, String field) {
        JsonObject object = object(element, field);
        if (object.isEmpty() || object.size() > MAX_ITEM_KINDS)
            throw new IllegalArgumentException(field + " needs 1-" + MAX_ITEM_KINDS + " item IDs with counts");
        Map<String, Integer> items = new LinkedHashMap<>();
        for (var entry : object.entrySet()) {
            String item = Exchange.canonicalItem(entry.getKey());
            int count = (int) whole(entry.getValue(), 1, MAX_ITEM_COUNT, field + " " + item);
            if (items.put(item, count) != null) throw new IllegalArgumentException(field + " lists " + item + " twice");
        }
        return items;
    }

    private static JsonObject object(JsonElement element, String field) {
        if (element == null || !element.isJsonObject()) throw new IllegalArgumentException(field + " must be an object");
        return element.getAsJsonObject();
    }

    private static Iterable<JsonElement> array(JsonElement element, String field) {
        if (element == null || !element.isJsonArray()) throw new IllegalArgumentException(field + " must be an array");
        if (element.getAsJsonArray().size() > MAX_ORDERS) throw new IllegalArgumentException(field + " allows at most " + MAX_ORDERS + " entries");
        return element.getAsJsonArray();
    }

    private static String id(JsonElement element, String field) {
        String value = text(element, field);
        if (!value.matches(ID_PATTERN)) throw new IllegalArgumentException(field + " must match " + ID_PATTERN);
        return value;
    }

    private static String text(JsonElement element, String field) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException(field + " must be a string");
        String value = element.getAsString().strip();
        if (value.isEmpty() || value.length() > MAX_DESCRIPTION)
            throw new IllegalArgumentException(field + " must be 1-" + MAX_DESCRIPTION + " characters");
        return value;
    }

    private static long whole(JsonElement element, long minimum, long maximum, String field) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException(field + " must be a whole number");
        double value = element.getAsDouble();
        if (value != Math.rint(value) || value < minimum || value > maximum)
            throw new IllegalArgumentException(field + " must be a whole number " + minimum + "-" + maximum);
        return (long) value;
    }
}
