package com.swishhyy.artificialsovereignty.military;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The validated "military" decision field. {@code squads} and {@code platoons}, when present, replace
 * every squad or platoon ({} disbands all); {@code war} lists King ids to declare war on, make peace with
 * or surrender to, plus stated war aims; {@code accords} proposes and answers binding accords;
 * {@code prisoners} releases held prisoners. Rally dimensions are filled in by the world side.
 */
public record MilitaryOrders(Map<String, Squad> squads, List<String> declare, List<String> peace,
                             Map<String, Platoon> platoons, Map<String, String> aims, List<String> surrender,
                             AccordOrders accords, List<String> release) {
    public static final int MAX_SQUADS = 8;
    public static final int MAX_MEMBERS = 16;
    public static final int MAX_WAR_ORDERS = 4;
    public static final int MAX_PLATOONS = 4;
    public static final int MAX_OBJECTIVE = 160;
    public static final int MAX_AIM = 200;
    public static final int MAX_TERMS = 300;
    public static final int MAX_PROPOSALS = 2;
    public static final int MIN_CESSION_RADIUS = 4;
    public static final int MAX_CESSION_RADIUS = 32;
    private static final int MIN_Y = -64;
    private static final int MAX_Y = 319;
    private static final int MAX_COORDINATE = 30_000_000;
    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1,32}");
    private static final Pattern KING = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final Pattern UUID = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern ACCORD_KEY = Pattern.compile("[A-Za-z0-9_-]{1,64}:[a-z0-9_-]{1,32}");
    private static final Set<String> ROLES = Set.of(Accord.PROPOSER, Accord.PARTNER);

    /** Proposals, and accord keys (proposerKingId:id) to accept or reject, and own accord ids to withdraw. */
    public record AccordOrders(List<Accord> propose, List<String> accept, List<String> reject, List<String> withdraw) {
        static final AccordOrders NONE = new AccordOrders(List.of(), List.of(), List.of(), List.of());
    }

    public static MilitaryOrders parse(JsonElement value) {
        JsonObject json = object(value, "military");
        onlyKeys(json, Set.of("squads", "platoons", "war", "accords", "prisoners"), "military");
        Map<String, Squad> squads = json.has("squads") ? squads(object(json.get("squads"), "military.squads")) : null;
        Map<String, Platoon> platoons = json.has("platoons") ? platoons(object(json.get("platoons"), "military.platoons"), squads) : null;
        List<String> declare = List.of();
        List<String> peace = List.of();
        List<String> surrender = List.of();
        Map<String, String> aims = Map.of();
        if (json.has("war")) {
            JsonObject war = object(json.get("war"), "military.war");
            onlyKeys(war, Set.of("declare", "peace", "aims", "surrender"), "military.war");
            if (war.has("declare")) declare = distinct(war.get("declare"), "military.war.declare", MAX_WAR_ORDERS, KING);
            if (war.has("peace")) peace = distinct(war.get("peace"), "military.war.peace", MAX_WAR_ORDERS, KING);
            if (war.has("surrender")) surrender = distinct(war.get("surrender"), "military.war.surrender", MAX_WAR_ORDERS, KING);
            if (war.has("aims")) aims = aims(object(war.get("aims"), "military.war.aims"));
            for (String king : declare) {
                if (peace.contains(king)) throw new IllegalArgumentException("military.war cannot both declare war on and make peace with " + king);
                if (surrender.contains(king)) throw new IllegalArgumentException("military.war cannot both declare war on and surrender to " + king);
            }
        }
        AccordOrders accords = json.has("accords") ? accords(object(json.get("accords"), "military.accords")) : AccordOrders.NONE;
        List<String> release = List.of();
        if (json.has("prisoners")) {
            JsonObject prisoners = object(json.get("prisoners"), "military.prisoners");
            onlyKeys(prisoners, Set.of("release"), "military.prisoners");
            if (prisoners.has("release")) release = distinct(prisoners.get("release"), "military.prisoners.release", Military.MAX_PRISONERS, UUID);
        }
        return new MilitaryOrders(squads, declare, peace, platoons, aims, surrender, accords, release);
    }

    private static Map<String, Platoon> platoons(JsonObject json, Map<String, Squad> squads) {
        if (json.size() > MAX_PLATOONS) throw new IllegalArgumentException("military.platoons allows at most " + MAX_PLATOONS + " platoons");
        Map<String, Platoon> platoons = new LinkedHashMap<>();
        Set<String> assigned = new HashSet<>();
        for (var entry : json.entrySet()) {
            String name = entry.getKey();
            if (!NAME.matcher(name).matches()) throw new IllegalArgumentException("Invalid platoon name " + name + "; use [a-z0-9_-]{1,32}");
            String field = "military.platoons." + name;
            JsonObject platoon = object(entry.getValue(), field);
            onlyKeys(platoon, Set.of("squads", "officer"), field);
            if (!platoon.has("squads") || !platoon.has("officer")) throw new IllegalArgumentException(field + " needs squads and officer");
            List<String> members = distinct(platoon.get("squads"), field + ".squads", MAX_SQUADS, NAME);
            if (members.isEmpty()) throw new IllegalArgumentException(field + ".squads must name at least one squad");
            for (String squad : members) {
                if (!assigned.add(squad)) throw new IllegalArgumentException("squad " + squad + " is in more than one platoon");
                if (squads != null && !squads.containsKey(squad)) throw new IllegalArgumentException(field + ".squads names unknown squad " + squad);
            }
            String officer = text(platoon.get("officer"), field + ".officer");
            if (!UUID.matcher(officer).matches()) throw new IllegalArgumentException(field + ".officer must be a lowercase citizen UUID");
            platoons.put(name, new Platoon(members, officer));
        }
        return platoons;
    }

    private static Map<String, String> aims(JsonObject json) {
        if (json.size() > MAX_WAR_ORDERS) throw new IllegalArgumentException("military.war.aims allows at most " + MAX_WAR_ORDERS + " entries");
        Map<String, String> aims = new LinkedHashMap<>();
        for (var entry : json.entrySet()) {
            if (!KING.matcher(entry.getKey()).matches()) throw new IllegalArgumentException("military.war.aims has invalid King id");
            aims.put(entry.getKey(), bounded(entry.getValue(), "military.war.aims." + entry.getKey(), MAX_AIM).strip());
        }
        return aims;
    }

    private static AccordOrders accords(JsonObject json) {
        onlyKeys(json, Set.of("propose", "accept", "reject", "withdraw"), "military.accords");
        List<Accord> proposals = new ArrayList<>();
        if (json.has("propose")) {
            if (!json.get("propose").isJsonArray()) throw new IllegalArgumentException("military.accords.propose must be an array");
            JsonArray array = json.getAsJsonArray("propose");
            if (array.size() > MAX_PROPOSALS) throw new IllegalArgumentException("military.accords.propose allows at most " + MAX_PROPOSALS + " entries");
            for (JsonElement element : array) proposals.add(proposal(object(element, "military.accords.propose[]")));
            if (proposals.stream().map(accord -> accord.id).distinct().count() < proposals.size())
                throw new IllegalArgumentException("military.accords.propose repeats an accord id");
        }
        List<String> accept = json.has("accept") ? distinct(json.get("accept"), "military.accords.accept", MAX_WAR_ORDERS, ACCORD_KEY) : List.of();
        List<String> reject = json.has("reject") ? distinct(json.get("reject"), "military.accords.reject", MAX_WAR_ORDERS, ACCORD_KEY) : List.of();
        List<String> withdraw = json.has("withdraw") ? distinct(json.get("withdraw"), "military.accords.withdraw", MAX_WAR_ORDERS, NAME) : List.of();
        for (String key : accept)
            if (reject.contains(key)) throw new IllegalArgumentException("military.accords cannot both accept and reject " + key);
        return new AccordOrders(proposals, accept, reject, withdraw);
    }

    private static Accord proposal(JsonObject json) {
        onlyKeys(json, Set.of("id", "with", "terms", "peace", "cede", "merge"), "military.accords.propose[]");
        Accord accord = new Accord();
        accord.id = text(json.get("id"), "accord id");
        if (!NAME.matcher(accord.id).matches()) throw new IllegalArgumentException("accord id must match [a-z0-9_-]{1,32}");
        accord.partner = text(json.get("with"), "accord with");
        if (!KING.matcher(accord.partner).matches()) throw new IllegalArgumentException("accord with must be a King id");
        accord.terms = bounded(json.get("terms"), "accord terms", MAX_TERMS).strip();
        if (accord.terms.isEmpty()) throw new IllegalArgumentException("accord terms must not be blank");
        if (json.has("peace")) {
            JsonElement peace = json.get("peace");
            if (!peace.isJsonPrimitive() || !peace.getAsJsonPrimitive().isBoolean()) throw new IllegalArgumentException("accord peace must be true or false");
            accord.peace = peace.getAsBoolean();
        }
        if (json.has("cede")) {
            JsonObject cede = object(json.get("cede"), "accord cede");
            onlyKeys(cede, Set.of("by", "x", "z", "radius"), "accord cede");
            accord.cede = new Accord.Cession(role(cede.get("by"), "accord cede.by"),
                integer(cede.get("x"), "accord cede.x", -MAX_COORDINATE, MAX_COORDINATE),
                integer(cede.get("z"), "accord cede.z", -MAX_COORDINATE, MAX_COORDINATE),
                integer(cede.get("radius"), "accord cede.radius", MIN_CESSION_RADIUS, MAX_CESSION_RADIUS));
        }
        if (json.has("merge")) accord.merge = role(json.get("merge"), "accord merge");
        return accord;
    }

    private static String role(JsonElement element, String field) {
        String role = text(element, field);
        if (!ROLES.contains(role)) throw new IllegalArgumentException(field + " must be proposer or partner");
        return role;
    }

    private static String bounded(JsonElement element, String field, int max) {
        String value = text(element, field);
        if (value.length() > max) throw new IllegalArgumentException(field + " is longer than " + max + " characters");
        return value;
    }

    private static Map<String, Squad> squads(JsonObject json) {
        if (json.size() > MAX_SQUADS) throw new IllegalArgumentException("military.squads allows at most " + MAX_SQUADS + " squads");
        Map<String, Squad> squads = new LinkedHashMap<>();
        Set<String> enlisted = new HashSet<>();
        for (var entry : json.entrySet()) {
            String name = entry.getKey();
            if (!NAME.matcher(name).matches()) throw new IllegalArgumentException("Invalid squad name " + name + "; use [a-z0-9_-]{1,32}");
            String field = "military.squads." + name;
            JsonObject squad = object(entry.getValue(), field);
            onlyKeys(squad, Set.of("members", "leader", "rally", "objective", "formation"), field);
            if (!squad.has("members")) throw new IllegalArgumentException(field + ".members is required");
            List<String> members = distinct(squad.get("members"), field + ".members", MAX_MEMBERS, UUID);
            if (members.isEmpty()) throw new IllegalArgumentException(field + ".members must list at least one citizen UUID");
            for (String member : members)
                if (!enlisted.add(member)) throw new IllegalArgumentException(member + " is in more than one squad");
            String leader = null;
            if (squad.has("leader")) {
                leader = text(squad.get("leader"), field + ".leader");
                if (!members.contains(leader)) throw new IllegalArgumentException(field + ".leader must be one of its members");
            }
            Squad.Rally rally = squad.has("rally") ? rally(object(squad.get("rally"), field + ".rally"), field + ".rally") : null;
            Squad.Objective objective = squad.has("objective") ? objective(object(squad.get("objective"), field + ".objective"), field + ".objective") : null;
            Formation formation = squad.has("formation") ? formation(object(squad.get("formation"), field + ".formation"), field + ".formation") : null;
            squads.put(name, new Squad(members, leader, rally, objective, formation));
        }
        return squads;
    }

    private static Squad.Rally rally(JsonObject json, String field) {
        onlyKeys(json, Set.of("x", "y", "z"), field);
        return new Squad.Rally(integer(json.get("x"), field + ".x", -MAX_COORDINATE, MAX_COORDINATE),
            integer(json.get("y"), field + ".y", MIN_Y, MAX_Y),
            integer(json.get("z"), field + ".z", -MAX_COORDINATE, MAX_COORDINATE), null);
    }

    private static Squad.Objective objective(JsonObject json, String field) {
        onlyKeys(json, Set.of("text", "place", "king"), field);
        String text = bounded(json.get("text"), field + ".text", MAX_OBJECTIVE).strip();
        String place = json.has("place") ? bounded(json.get("place"), field + ".place", 32).strip() : null;
        String king = json.has("king") ? text(json.get("king"), field + ".king") : null;
        if (king != null && !KING.matcher(king).matches()) throw new IllegalArgumentException(field + ".king must be a King id");
        return new Squad.Objective(text, place, king);
    }

    private static Formation formation(JsonObject json, String field) {
        onlyKeys(json, Set.of("shape", "spacing"), field);
        String shape = text(json.get("shape"), field + ".shape");
        Formation.shape(shape);
        int spacing = json.has("spacing") ? integer(json.get("spacing"), field + ".spacing", Formation.MIN_SPACING, Formation.MAX_SPACING) : Formation.DEFAULT_SPACING;
        return new Formation(shape, spacing);
    }

    private static JsonObject object(JsonElement element, String field) {
        if (element == null || !element.isJsonObject()) throw new IllegalArgumentException(field + " must be an object");
        return element.getAsJsonObject();
    }

    private static void onlyKeys(JsonObject object, Set<String> allowed, String field) {
        for (String key : object.keySet())
            if (!allowed.contains(key)) throw new IllegalArgumentException(field + " has unknown key " + key + "; allowed " + allowed);
    }

    private static String text(JsonElement element, String field) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException(field + " must be a string");
        return element.getAsString();
    }

    private static List<String> distinct(JsonElement element, String field, int maxSize, Pattern pattern) {
        if (element == null || !element.isJsonArray()) throw new IllegalArgumentException(field + " must be an array");
        JsonArray array = element.getAsJsonArray();
        if (array.size() > maxSize) throw new IllegalArgumentException(field + " allows at most " + maxSize + " entries");
        List<String> values = new ArrayList<>();
        for (JsonElement entry : array) {
            String value = text(entry, field);
            if (!pattern.matcher(value).matches()) throw new IllegalArgumentException(field + " has invalid entry " + (value.length() > 64 ? value.substring(0, 64) : value));
            if (values.contains(value)) throw new IllegalArgumentException(field + " lists " + value + " twice");
            values.add(value);
        }
        return values;
    }

    private static int integer(JsonElement element, String field, int minimum, int maximum) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException(field + " must be a whole number");
        double value = element.getAsDouble();
        if (value != Math.rint(value) || value < minimum || value > maximum)
            throw new IllegalArgumentException(field + " must be a whole number " + minimum + " to " + maximum);
        return (int) value;
    }
}
