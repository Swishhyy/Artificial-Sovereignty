package com.swishhyy.artificialsovereignty.governance;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The validated "civics" decision field: trial verdicts, bounties, appointments, factions, the prison
 * area and answers to citizenship applications. Parsing checks shape and bounds only; the world handler
 * checks that subjects exist and the prison lies inside the claim.
 */
public record CivicOrders(Map<String, Verdict> verdicts, Map<String, BountyOrder> bounties, Map<String, String> appointments,
                          Map<String, Politics.Faction> factions, Set<String> dissolved,
                          PrisonOrder prison, boolean clearPrison, Map<String, Boolean> applications) {
    public static final int MAX_ENTRIES = 8;
    private static final Set<String> KEYS = Set.of("verdicts", "bounties", "appointments", "factions", "prison", "applications");
    private static final Set<String> VERDICT_KEYS = Set.of("verdict", "detainDays", "fineBread", "exileDays", "restitutionItem", "restitutionCount");

    /** A guilty verdict's sentence parts are each optional; an innocent verdict carries none. */
    public record Verdict(boolean guilty, int detainDays, int fineBread, int exileDays, String restitutionItem, int restitutionCount) {}

    public record BountyOrder(String item, int count, int days) {}

    public record PrisonOrder(int x, int y, int z, int radius) {}

    public static CivicOrders parse(JsonElement value) {
        JsonObject object = object(value, "civics");
        for (String key : object.keySet())
            if (!KEYS.contains(key)) throw new IllegalArgumentException("Unknown civics key " + key + "; use " + KEYS);
        Map<String, Verdict> verdicts = new LinkedHashMap<>();
        for (var entry : entries(object, "verdicts")) verdicts.put(subject(entry.getKey()), verdict(entry.getValue(), entry.getKey()));
        Map<String, BountyOrder> bounties = new LinkedHashMap<>();
        for (var entry : entries(object, "bounties"))
            bounties.put(subject(entry.getKey()), entry.getValue().isJsonNull() ? null : bounty(entry.getValue(), entry.getKey()));
        Map<String, String> appointments = new LinkedHashMap<>();
        for (var entry : entries(object, "appointments")) {
            String holder = DecisionJson.text(entry.getValue(), 80, "civics.appointments." + entry.getKey());
            if (!holder.isEmpty() && !holder.matches("(citizen|player):\\S{1,64}"))
                throw new IllegalArgumentException("civics.appointments values are citizen:<uuid>, player:<name or uuid>, or \"\" to vacate");
            appointments.put(entry.getKey(), holder);
        }
        Map<String, Politics.Faction> factions = new LinkedHashMap<>();
        Set<String> dissolved = new java.util.LinkedHashSet<>();
        for (var entry : entries(object, "factions")) {
            if (entry.getValue().isJsonNull()) dissolved.add(entry.getKey());
            else factions.put(entry.getKey(), faction(entry.getValue(), entry.getKey()));
        }
        PrisonOrder prison = null;
        boolean clearPrison = false;
        if (object.has("prison")) {
            if (object.get("prison").isJsonNull()) clearPrison = true;
            else {
                JsonObject area = object(object.get("prison"), "civics.prison");
                prison = new PrisonOrder((int) DecisionJson.whole(area.get("x"), -30_000_000, 30_000_000, "civics.prison.x"),
                    (int) DecisionJson.whole(area.get("y"), -64, 320, "civics.prison.y"),
                    (int) DecisionJson.whole(area.get("z"), -30_000_000, 30_000_000, "civics.prison.z"),
                    (int) DecisionJson.whole(area.get("radius"), 1, Polity.MAX_PRISON_RADIUS, "civics.prison.radius"));
            }
        }
        Map<String, Boolean> applications = new LinkedHashMap<>();
        for (var entry : entries(object, "applications")) {
            String answer = DecisionJson.text(entry.getValue(), 8, "civics.applications." + entry.getKey());
            if (!answer.equals("accept") && !answer.equals("deny")) throw new IllegalArgumentException("civics.applications values are accept or deny");
            applications.put(subject(entry.getKey()), answer.equals("accept"));
        }
        return new CivicOrders(verdicts, bounties, appointments, factions, dissolved, prison, clearPrison, applications);
    }

    private static Verdict verdict(JsonElement element, String subject) {
        String field = "civics.verdicts." + subject;
        JsonObject verdict = object(element, field);
        for (String key : verdict.keySet())
            if (!VERDICT_KEYS.contains(key)) throw new IllegalArgumentException("Unknown " + field + " key " + key + "; use " + VERDICT_KEYS);
        String outcome = DecisionJson.text(verdict.get("verdict"), 8, field + ".verdict");
        if (!outcome.equals("guilty") && !outcome.equals("innocent")) throw new IllegalArgumentException(field + ".verdict must be guilty or innocent");
        boolean guilty = outcome.equals("guilty");
        int detain = (int) optional(verdict, "detainDays", Government.MAX_DETAIN_DAYS, field);
        int fine = (int) optional(verdict, "fineBread", Government.MAX_FINE_BREAD, field);
        int exile = (int) optional(verdict, "exileDays", Government.MAX_EXILE_DAYS, field);
        int restitution = (int) optional(verdict, "restitutionCount", Government.MAX_RESTITUTION, field);
        String item = verdict.has("restitutionItem") ? DecisionJson.text(verdict.get("restitutionItem"), 97, field + ".restitutionItem") : null;
        if ((item == null) != (restitution == 0) || item != null && !Polity.itemId(item))
            throw new IllegalArgumentException(field + " restitutionItem (an item ID) and restitutionCount go together");
        if (!guilty && (detain > 0 || fine > 0 || exile > 0 || item != null))
            throw new IllegalArgumentException(field + ": an innocent verdict carries no sentence");
        return new Verdict(guilty, detain, fine, exile, item, restitution);
    }

    private static BountyOrder bounty(JsonElement element, String subject) {
        String field = "civics.bounties." + subject;
        JsonObject bounty = object(element, field);
        String item = DecisionJson.text(bounty.get("item"), 97, field + ".item");
        if (!Polity.itemId(item)) throw new IllegalArgumentException(field + ".item must be an item ID such as minecraft:emerald");
        return new BountyOrder(item.contains(":") ? item : "minecraft:" + item,
            (int) DecisionJson.whole(bounty.get("count"), 1, Bounties.MAX_REWARD, field + ".count"),
            (int) DecisionJson.whole(bounty.get("days"), 1, Bounties.MAX_DAYS, field + ".days"));
    }

    private static Politics.Faction faction(JsonElement element, String name) {
        String field = "civics.factions." + name;
        if (!name.matches("[a-z0-9_-]{1,32}")) throw new IllegalArgumentException(field + ": faction names are lowercase IDs");
        JsonObject faction = object(element, field);
        if (!faction.has("members") || !faction.get("members").isJsonArray())
            throw new IllegalArgumentException(field + ".members must be an array of citizen UUIDs");
        List<String> members = new ArrayList<>();
        for (JsonElement member : faction.getAsJsonArray("members")) members.add(DecisionJson.identifier(member, field + ".members entry"));
        if (members.size() > Politics.MAX_FACTION_MEMBERS) throw new IllegalArgumentException(field + " has more than " + Politics.MAX_FACTION_MEMBERS + " members");
        String leader = faction.has("leader") && !faction.get("leader").isJsonNull() ? DecisionJson.identifier(faction.get("leader"), field + ".leader") : null;
        String aim = faction.has("aim") ? DecisionJson.text(faction.get("aim"), Politics.MAX_AIM, field + ".aim") : "";
        return new Politics.Faction(leader, List.copyOf(members), aim);
    }

    private static long optional(JsonObject object, String key, int max, String field) {
        return object.has(key) ? DecisionJson.whole(object.get(key), 0, max, field + "." + key) : 0;
    }

    private static String subject(String key) {
        if (!key.matches("\\S{1,64}")) throw new IllegalArgumentException("civics subjects are player names, player:<uuid> or citizen:<uuid>");
        return key;
    }

    private static Set<Map.Entry<String, JsonElement>> entries(JsonObject object, String key) {
        if (!object.has(key)) return Set.of();
        JsonObject entries = object(object.get(key), "civics." + key);
        if (entries.size() > MAX_ENTRIES) throw new IllegalArgumentException("At most " + MAX_ENTRIES + " civics." + key + " entries per decision");
        return entries.entrySet();
    }

    private static JsonObject object(JsonElement element, String field) {
        if (element == null || !element.isJsonObject()) throw new IllegalArgumentException(field + " must be an object");
        return element.getAsJsonObject();
    }
}
