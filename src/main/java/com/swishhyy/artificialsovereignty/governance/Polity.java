package com.swishhyy.artificialsovereignty.governance;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Structured parts of the King's government: form, ideology, faith and customs, declared rights,
 * membership rules, tax item, storage ownership, office powers, a curfew window and a prison area.
 * Everything is optional; nothing here grants server permissions.
 */
public final class Polity {
    public static final int MAX_TEXT = 200;
    public static final int MAX_RIGHTS = 8;
    public static final int MAX_RIGHT_TEXT = 120;
    public static final int MAX_OWNERSHIP = 24;
    public static final int MAX_AUTHORITY = 16;
    public static final int MAX_FEE = 64;
    public static final int MAX_PRISON_RADIUS = 8;
    public static final Set<String> POWERS = Set.of("arrest", "command", "diplomacy");
    private static final Set<String> KEYS = Set.of("form", "ideology", "religion", "customs", "citizenRights", "playerRights",
        "membershipRules", "taxItem", "ownership", "authority", "curfew", "lawExpiry");

    /** maxOffenses 0 means no limit; a fee is paid in person when joining. */
    public record MembershipRules(int maxOffenses, boolean refuseWanted, String feeItem, int feeCount) {}

    /** Hours 0-23 of the in-game clock (0 = midnight); the window may wrap past midnight. */
    public record Curfew(int fromHour, int toHour) {
        /** Minecraft day time 0 is 06:00. */
        public boolean active(long dayTime) {
            int hour = (int) (((dayTime % 24000 + 24000) % 24000 / 1000 + 6) % 24);
            return fromHour <= toHour ? hour >= fromHour && hour < toHour : hour >= fromHour || hour < toHour;
        }
    }

    /** An area inside the claim where detained people serve their sentence. */
    public record Prison(int x, int y, int z, int radius, String dimension) {
        public boolean contains(String atDimension, int px, int py, int pz) {
            return dimension.equals(atDimension) && Math.abs(px - x) <= radius && Math.abs(pz - z) <= radius && Math.abs(py - y) <= radius + 2;
        }
    }

    public String form = "";
    public String ideology = "";
    public String religion = "";
    public String customs = "";
    public List<String> citizenRights = new ArrayList<>();
    public List<String> playerRights = new ArrayList<>();
    public MembershipRules membershipRules;
    /** Item ID of the member tax; null means bread. */
    public String taxItem;
    /** Registered storage name to public, crown or department:<id>. */
    public Map<String, String> ownership = new LinkedHashMap<>();
    /** Office to powers among {@link #POWERS}. */
    public Map<String, List<String>> authority = new LinkedHashMap<>();
    public Curfew curfew;
    public Prison prison;

    /** Applies the "polity" part of a government decision to this detached copy, validating every value. */
    void apply(JsonObject decision, Government government, long day) {
        for (String key : decision.keySet())
            if (!KEYS.contains(key)) throw new IllegalArgumentException("Unknown government.polity key " + key + "; use " + KEYS);
        if (decision.has("form")) form = DecisionJson.text(decision.get("form"), 40, "polity.form");
        if (decision.has("ideology")) ideology = DecisionJson.text(decision.get("ideology"), MAX_TEXT, "polity.ideology");
        if (decision.has("religion")) religion = DecisionJson.text(decision.get("religion"), MAX_TEXT, "polity.religion");
        if (decision.has("customs")) customs = DecisionJson.text(decision.get("customs"), MAX_TEXT, "polity.customs");
        if (decision.has("citizenRights")) citizenRights = rights(decision.get("citizenRights"), "polity.citizenRights");
        if (decision.has("playerRights")) playerRights = rights(decision.get("playerRights"), "polity.playerRights");
        if (decision.has("membershipRules")) membershipRules = membershipRules(decision.get("membershipRules"));
        if (decision.has("taxItem")) taxItem = optionalItem(decision.get("taxItem"), "polity.taxItem");
        if (decision.has("ownership")) ownership(object(decision.get("ownership"), "polity.ownership"));
        if (decision.has("authority")) authority(object(decision.get("authority"), "polity.authority"), government);
        if (decision.has("curfew")) curfew = curfew(decision.get("curfew"));
        if (decision.has("lawExpiry")) lawExpiry(object(decision.get("lawExpiry"), "polity.lawExpiry"), government, day);
    }

    public String taxItemId() {
        return taxItem == null ? "minecraft:bread" : taxItem;
    }

    public boolean holdsPower(String office, String power) {
        List<String> powers = authority == null ? null : authority.get(office);
        return powers != null && powers.contains(power);
    }

    public boolean anyoneHolds(String power) {
        return authority != null && authority.values().stream().anyMatch(powers -> powers.contains(power));
    }

    /** "public", "crown" (the default) or "department:<id>". */
    public String owner(String storage) {
        return ownership == null ? "crown" : ownership.getOrDefault(storage, "crown");
    }

    public static boolean itemId(String value) {
        return value != null && value.matches("([a-z0-9_.-]{1,32}:)?[a-z0-9_./-]{1,64}");
    }

    private static List<String> rights(JsonElement element, String field) {
        if (!element.isJsonArray() || element.getAsJsonArray().size() > MAX_RIGHTS)
            throw new IllegalArgumentException(field + " must be an array of at most " + MAX_RIGHTS + " statements");
        List<String> rights = new ArrayList<>();
        for (JsonElement right : element.getAsJsonArray()) rights.add(DecisionJson.text(right, MAX_RIGHT_TEXT, field + " entry"));
        return rights;
    }

    private static MembershipRules membershipRules(JsonElement element) {
        if (element.isJsonNull()) return null;
        JsonObject rules = object(element, "polity.membershipRules");
        for (String key : rules.keySet())
            if (!Set.of("maxOffenses", "refuseWanted", "feeItem", "feeCount").contains(key))
                throw new IllegalArgumentException("Unknown membershipRules key " + key);
        int maxOffenses = rules.has("maxOffenses") ? (int) DecisionJson.whole(rules.get("maxOffenses"), 0, 100, "membershipRules.maxOffenses") : 0;
        boolean refuseWanted = rules.has("refuseWanted") && bool(rules.get("refuseWanted"), "membershipRules.refuseWanted");
        String feeItem = rules.has("feeItem") ? optionalItem(rules.get("feeItem"), "membershipRules.feeItem") : null;
        int feeCount = rules.has("feeCount") ? (int) DecisionJson.whole(rules.get("feeCount"), 0, MAX_FEE, "membershipRules.feeCount") : 0;
        if ((feeItem == null) != (feeCount == 0)) throw new IllegalArgumentException("membershipRules feeItem and feeCount go together");
        return new MembershipRules(maxOffenses, refuseWanted, feeItem, feeCount);
    }

    private void ownership(JsonObject entries) {
        Map<String, String> updated = new LinkedHashMap<>(ownership == null ? Map.of() : ownership);
        for (var entry : entries.entrySet()) {
            if (!entry.getKey().matches("[a-z0-9_-]{1,32}")) throw new IllegalArgumentException("polity.ownership keys are storage names");
            String owner = DecisionJson.text(entry.getValue(), 48, "polity.ownership." + entry.getKey());
            if (owner.isEmpty()) { updated.remove(entry.getKey()); continue; }
            if (!owner.equals("public") && !owner.equals("crown") && !owner.matches("department:[a-z0-9_-]{1,32}"))
                throw new IllegalArgumentException("polity.ownership values are public, crown or department:<id>");
            updated.put(entry.getKey(), owner);
        }
        if (updated.size() > MAX_OWNERSHIP) throw new IllegalArgumentException("At most " + MAX_OWNERSHIP + " ownership entries");
        ownership = updated;
    }

    private void authority(JsonObject entries, Government government) {
        Map<String, List<String>> updated = new LinkedHashMap<>(authority == null ? Map.of() : authority);
        for (var entry : entries.entrySet()) {
            if (!entry.getValue().isJsonArray()) throw new IllegalArgumentException("polity.authority." + entry.getKey() + " must be an array of powers");
            List<String> powers = new ArrayList<>();
            for (JsonElement power : entry.getValue().getAsJsonArray()) {
                String value = DecisionJson.text(power, 16, "polity.authority power");
                if (!POWERS.contains(value)) throw new IllegalArgumentException("Unknown power " + value + "; use " + POWERS);
                powers.add(value);
            }
            if (powers.isEmpty()) { updated.remove(entry.getKey()); continue; }
            if (!government.offices.containsKey(entry.getKey()))
                throw new IllegalArgumentException("polity.authority names office " + entry.getKey() + ", which is not in offices");
            updated.put(entry.getKey(), powers);
        }
        if (updated.size() > MAX_AUTHORITY) throw new IllegalArgumentException("At most " + MAX_AUTHORITY + " offices with powers");
        authority = updated;
    }

    private static Curfew curfew(JsonElement element) {
        if (element.isJsonNull()) return null;
        JsonObject window = object(element, "polity.curfew");
        int from = (int) DecisionJson.whole(window.get("fromHour"), 0, 23, "curfew.fromHour");
        int to = (int) DecisionJson.whole(window.get("toHour"), 0, 23, "curfew.toHour");
        if (from == to) throw new IllegalArgumentException("curfew fromHour and toHour must differ");
        return new Curfew(from, to);
    }

    private static void lawExpiry(JsonObject entries, Government government, long day) {
        for (var entry : entries.entrySet()) {
            if (!government.laws.containsKey(entry.getKey()))
                throw new IllegalArgumentException("polity.lawExpiry names law " + entry.getKey() + ", which does not exist");
            long days = DecisionJson.whole(entry.getValue(), 0, 365, "polity.lawExpiry." + entry.getKey());
            LawRecord record = government.lawRecords.computeIfAbsent(entry.getKey(), ignored -> {
                LawRecord created = new LawRecord();
                created.revise(null, false, day);
                return created;
            });
            record.expiresDay = days == 0 ? -1 : day + days;
        }
    }

    private static String optionalItem(JsonElement element, String field) {
        if (element.isJsonNull()) return null;
        String value = DecisionJson.text(element, 97, field);
        if (!itemId(value)) throw new IllegalArgumentException(field + " must be an item ID such as minecraft:emerald");
        return value.contains(":") ? value : "minecraft:" + value;
    }

    private static JsonObject object(JsonElement element, String field) {
        if (element == null || !element.isJsonObject()) throw new IllegalArgumentException(field + " must be an object");
        return element.getAsJsonObject();
    }

    private static boolean bool(JsonElement element, String field) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) throw new IllegalArgumentException(field + " must be true or false");
        return element.getAsBoolean();
    }

    /** Lines for players and the King; empty parts are omitted. */
    public String describe() {
        StringBuilder text = new StringBuilder();
        append(text, "Form", form);
        append(text, "Ideology", ideology);
        append(text, "Religion", religion);
        append(text, "Customs", customs);
        if (citizenRights != null && !citizenRights.isEmpty()) text.append("Citizen rights: ").append(citizenRights).append('\n');
        if (playerRights != null && !playerRights.isEmpty()) text.append("Player rights: ").append(playerRights).append('\n');
        if (membershipRules != null) text.append("Membership rules: ").append(membershipRules).append('\n');
        if (taxItem != null) text.append("Tax item: ").append(taxItem).append('\n');
        if (ownership != null && !ownership.isEmpty()) text.append("Storage ownership: ").append(ownership).append('\n');
        if (authority != null && !authority.isEmpty()) text.append("Office powers: ").append(authority).append('\n');
        if (curfew != null) text.append("Curfew: ").append(curfew.fromHour()).append(":00-").append(curfew.toHour()).append(":00\n");
        if (prison != null) text.append("Prison: ").append(prison.x()).append(',').append(prison.y()).append(',').append(prison.z())
            .append(" radius ").append(prison.radius()).append('\n');
        return text.toString().stripTrailing();
    }

    private static void append(StringBuilder text, String label, String value) {
        if (value != null && !value.isBlank()) text.append(label).append(": ").append(value).append('\n');
    }
}
