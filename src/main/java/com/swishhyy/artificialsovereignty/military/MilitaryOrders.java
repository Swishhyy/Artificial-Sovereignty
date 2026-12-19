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
 * The validated "military" decision field. {@code squads}, when present, replaces every squad
 * ({} disbands all); {@code war} lists King ids to declare war on or make peace with. Rally
 * dimensions are filled in by the world side, so parsed rallies carry none.
 */
public record MilitaryOrders(Map<String, Squad> squads, List<String> declare, List<String> peace) {
    public static final int MAX_SQUADS = 8;
    public static final int MAX_MEMBERS = 16;
    public static final int MAX_WAR_ORDERS = 4;
    private static final int MIN_Y = -64;
    private static final int MAX_Y = 319;
    private static final int MAX_COORDINATE = 30_000_000;
    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1,32}");
    private static final Pattern KING = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final Pattern UUID = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    public static MilitaryOrders parse(JsonElement value) {
        JsonObject json = object(value, "military");
        onlyKeys(json, Set.of("squads", "war"), "military");
        Map<String, Squad> squads = json.has("squads") ? squads(object(json.get("squads"), "military.squads")) : null;
        List<String> declare = List.of();
        List<String> peace = List.of();
        if (json.has("war")) {
            JsonObject war = object(json.get("war"), "military.war");
            onlyKeys(war, Set.of("declare", "peace"), "military.war");
            if (war.has("declare")) declare = distinct(war.get("declare"), "military.war.declare", MAX_WAR_ORDERS, KING);
            if (war.has("peace")) peace = distinct(war.get("peace"), "military.war.peace", MAX_WAR_ORDERS, KING);
            for (String king : declare)
                if (peace.contains(king)) throw new IllegalArgumentException("military.war cannot both declare war on and make peace with " + king);
        }
        return new MilitaryOrders(squads, declare, peace);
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
            onlyKeys(squad, Set.of("members", "leader", "rally"), field);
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
            squads.put(name, new Squad(members, leader, rally));
        }
        return squads;
    }

    private static Squad.Rally rally(JsonObject json, String field) {
        onlyKeys(json, Set.of("x", "y", "z"), field);
        return new Squad.Rally(integer(json.get("x"), field + ".x", -MAX_COORDINATE, MAX_COORDINATE),
            integer(json.get("y"), field + ".y", MIN_Y, MAX_Y),
            integer(json.get("z"), field + ".z", -MAX_COORDINATE, MAX_COORDINATE), null);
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
