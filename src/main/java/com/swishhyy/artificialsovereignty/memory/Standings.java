package com.swishhyy.artificialsovereignty.memory;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The King's own permanent record of how it stands with players and other kingdoms: a status it chose, a short
 * note and debts in both directions. Never trimmed by age; bounded by entry count. Only the King writes it.
 */
public final class Standings {
    public static final int MAX_ENTRIES = 64;
    public static final int MAX_NOTE = 160;
    public static final int MAX_DEBT_ITEMS = 8;
    public static final int MAX_DEBT_COUNT = 100_000;
    public static final int MAX_RENDER = 1500;
    public static final Set<String> STATUSES = Set.of("enemy", "rival", "neutral", "friend", "ally", "trade_partner",
        "vassal", "overlord");
    /** The status that deletes an entry. */
    public static final String FORGET = "forget";

    public static final class Relation {
        public String name = "";
        public String status = "neutral";
        public String note = "";
        public Map<String, Integer> owesUs = new TreeMap<>();
        public Map<String, Integer> weOwe = new TreeMap<>();
        public long sinceDay;
    }

    /** One validated change from the King. */
    public record Change(String subject, String status, String note, Map<String, Integer> owesUs, Map<String, Integer> weOwe) {}

    private Map<String, Relation> entries = new LinkedHashMap<>();

    /** Parses {"Dylan":{"status":"enemy","note":"...","owesUs":{"diamond":4},"weOwe":{}}, "kingdom:king_2":{...}}. */
    public static List<Change> parse(JsonElement value) {
        if (value == null || !value.isJsonObject()) throw new IllegalArgumentException("standings must be an object of player or kingdom:<id> to an entry");
        JsonObject object = value.getAsJsonObject();
        if (object.size() > MAX_ENTRIES) throw new IllegalArgumentException("standings may change at most " + MAX_ENTRIES + " entries");
        List<Change> changes = new ArrayList<>();
        for (var entry : object.entrySet()) {
            String subject = entry.getKey().strip();
            if (subject.isEmpty() || subject.length() > 60) throw new IllegalArgumentException("standings subject must be 1-60 characters");
            if (!entry.getValue().isJsonObject()) throw new IllegalArgumentException("standings." + subject + " must be an object");
            JsonObject fields = entry.getValue().getAsJsonObject();
            for (String key : fields.keySet())
                if (!Set.of("status", "note", "owesUs", "weOwe").contains(key))
                    throw new IllegalArgumentException("standings." + subject + " has unknown field '" + key + "'; allowed: status, note, owesUs, weOwe");
            String status = text(fields, "status", subject, 20);
            if (status != null) {
                status = status.toLowerCase(Locale.ROOT);
                if (!STATUSES.contains(status) && !FORGET.equals(status))
                    throw new IllegalArgumentException("standings." + subject + ".status must be one of " + new java.util.TreeSet<>(STATUSES) + " or forget");
            }
            changes.add(new Change(subject, status, text(fields, "note", subject, MAX_NOTE), debts(fields, "owesUs", subject),
                debts(fields, "weOwe", subject)));
        }
        return changes;
    }

    /** Applies a change for a resolved key ("player:UUID" or "kingdom:ID"); fields left out keep their value. */
    public void apply(String key, String name, Change change, long day) {
        if (FORGET.equals(change.status())) {
            entries.remove(key);
            return;
        }
        Relation relation = entries.get(key);
        if (relation == null) {
            if (entries.size() >= MAX_ENTRIES) throw new IllegalArgumentException("standings are full (" + MAX_ENTRIES + "); forget one first");
            relation = new Relation();
            relation.sinceDay = day;
            entries.put(key, relation);
        }
        relation.name = name;
        if (change.status() != null && !change.status().equals(relation.status)) {
            relation.status = change.status();
            relation.sinceDay = day;
        }
        if (change.note() != null) relation.note = change.note();
        if (change.owesUs() != null) relation.owesUs = new TreeMap<>(change.owesUs());
        if (change.weOwe() != null) relation.weOwe = new TreeMap<>(change.weOwe());
    }

    public Relation get(String key) {
        return entries.get(key);
    }

    public int size() {
        return entries.size();
    }

    /** Enemies and rivals first, one line each, within {@link #MAX_RENDER} characters; null when empty. */
    public String render() {
        if (entries.isEmpty()) return null;
        List<Map.Entry<String, Relation>> ordered = new ArrayList<>(entries.entrySet());
        ordered.sort((a, b) -> Integer.compare(rank(a.getValue().status), rank(b.getValue().status)));
        StringBuilder out = new StringBuilder();
        for (var entry : ordered) {
            Relation relation = entry.getValue();
            String line = relation.name + " (" + entry.getKey().substring(0, entry.getKey().indexOf(':')) + "): " + relation.status
                + " since day " + relation.sinceDay + (relation.owesUs.isEmpty() ? "" : "; owes us " + relation.owesUs)
                + (relation.weOwe.isEmpty() ? "" : "; we owe " + relation.weOwe) + (relation.note.isEmpty() ? "" : "; " + relation.note) + "\n";
            if (out.length() + line.length() > MAX_RENDER) {
                out.append("(").append(entries.size()).append(" standings in all)\n");
                break;
            }
            out.append(line);
        }
        return out.toString();
    }

    private static int rank(String status) {
        return switch (status) {
            case "enemy" -> 0;
            case "rival" -> 1;
            case "overlord", "vassal" -> 2;
            case "ally" -> 3;
            default -> 4;
        };
    }

    private static String text(JsonObject fields, String key, String subject, int max) {
        if (!fields.has(key)) return null;
        JsonElement element = fields.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString() || element.getAsString().length() > max)
            throw new IllegalArgumentException("standings." + subject + "." + key + " must be text of at most " + max + " characters");
        return element.getAsString().strip();
    }

    private static Map<String, Integer> debts(JsonObject fields, String key, String subject) {
        if (!fields.has(key)) return null;
        JsonElement element = fields.get(key);
        if (!element.isJsonObject() || element.getAsJsonObject().size() > MAX_DEBT_ITEMS)
            throw new IllegalArgumentException("standings." + subject + "." + key + " must be an object of up to " + MAX_DEBT_ITEMS + " items to counts");
        Map<String, Integer> debts = new TreeMap<>();
        for (var debt : element.getAsJsonObject().entrySet()) {
            String item = debt.getKey().strip();
            JsonElement count = debt.getValue();
            if (!item.matches("[a-z0-9_.:-]{1,60}") || !count.isJsonPrimitive() || !count.getAsJsonPrimitive().isNumber()
                || count.getAsDouble() != Math.rint(count.getAsDouble()) || count.getAsDouble() < 1 || count.getAsDouble() > MAX_DEBT_COUNT)
                throw new IllegalArgumentException("standings." + subject + "." + key + " needs item IDs to whole counts 1-" + MAX_DEBT_COUNT);
            debts.put(item.startsWith("minecraft:") ? item.substring(10) : item, count.getAsInt());
        }
        return debts;
    }
}
