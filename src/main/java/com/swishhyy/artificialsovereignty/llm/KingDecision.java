package com.swishhyy.artificialsovereignty.llm;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.behavior.Blueprint;
import com.swishhyy.artificialsovereignty.governance.Government;
import java.util.Set;

/** Reject malformed or oversized output before it reaches any Minecraft mutation. */
public final class KingDecision {
    private static final Gson GSON = new Gson();
    private static final Set<String> FIELDS = Set.of("message", "objective", "memory", "behavior",
        "assignAll", "assignments", "titles", "kingBehavior", "recruit", "recruitTemplate", "government",
        "diplomacy", "blueprint", "membership", "knowledge", "offers");
    private KingDecision() {}

    public static JsonObject parse(String raw) {
        if (raw == null || raw.length() > 64_000) throw new IllegalArgumentException("Invalid decision size");
        String json = raw.trim();
        if (json.startsWith("```")) {
            int newline = json.indexOf('\n');
            int end = json.lastIndexOf("```");
            if (newline >= 0 && end > newline) json = json.substring(newline + 1, end).trim();
        }
        JsonObject decision = JsonParser.parseString(json).getAsJsonObject();
        for (var entry : decision.entrySet())
            if (!FIELDS.contains(entry.getKey())) {
                DecisionField extension = DecisionFields.get(entry.getKey());
                if (extension == null) throw new IllegalArgumentException("Unknown decision field: " + entry.getKey());
                extension.validate(entry.getValue());
            }
        for (String field : Set.of("message", "objective", "memory", "kingBehavior", "recruitTemplate"))
            if (decision.has(field)) requireString(decision.get(field), field.equals("memory") ? 2500 : 500);
        if (decision.has("knowledge")) {
            var queries = decision.getAsJsonArray("knowledge");
            if (queries.size() > 8) throw new IllegalArgumentException("Too many knowledge queries");
            for (var query : queries) requireString(query, 80);
        }
        if (decision.has("behavior")) BehaviorMachine.parse(decision.get("behavior").toString());
        if (decision.has("blueprint")) Blueprint.validate(GSON.fromJson(decision.get("blueprint"), Blueprint.class));
        if (decision.has("assignAll") && (!decision.get("assignAll").isJsonPrimitive()
            || !decision.getAsJsonPrimitive("assignAll").isBoolean())) throw new IllegalArgumentException("assignAll must be boolean");
        if (decision.has("recruit")) {
            var count = decision.get("recruit");
            if (!count.isJsonPrimitive() || !count.getAsJsonPrimitive().isNumber()
                    || count.getAsDouble() != count.getAsInt() || count.getAsInt() < 0 || count.getAsInt() > 1)
                throw new IllegalArgumentException("recruit must be 0 or 1");
        }
        for (String key : Set.of("assignments", "titles", "diplomacy", "membership"))
            if (decision.has(key)) validateMap(decision.getAsJsonObject(key), 128, 300);
        if (decision.has("membership")) for (var e : decision.getAsJsonObject("membership").entrySet())
            if (!Set.of("member", "invited", "denied", "none").contains(e.getValue().getAsString()))
                throw new IllegalArgumentException("Invalid membership status");
        if (decision.has("government")) {
            JsonObject gov = decision.getAsJsonObject("government");
            if (gov.has("name")) requireString(gov.get("name"), 80);
            if (gov.has("constitution")) requireString(gov.get("constitution"), 500);
            if (gov.has("radius") && (!gov.get("radius").isJsonPrimitive() || !gov.getAsJsonPrimitive("radius").isNumber()
                || gov.get("radius").getAsDouble() != gov.get("radius").getAsInt()
                || gov.get("radius").getAsInt() < 8 || gov.get("radius").getAsInt() > 256))
                throw new IllegalArgumentException("Invalid radius");
            if (gov.has("laws")) {
                validateMap(gov.getAsJsonObject("laws"), 32, 300);
                for (var law : gov.getAsJsonObject("laws").entrySet())
                    if (!law.getKey().matches("[a-zA-Z0-9_-]{1,40}")) throw new IllegalArgumentException("Invalid law id");
            }
            if (gov.has("taxBread")) {
                var tax = gov.get("taxBread");
                if (!tax.isJsonPrimitive() || !tax.getAsJsonPrimitive().isNumber() || tax.getAsDouble() != tax.getAsInt() || tax.getAsInt() < 0 || tax.getAsInt() > 64)
                    throw new IllegalArgumentException("Tax must be 0–64 bread");
            }
            if (gov.has("enforcement")) {
                var enforcement = gov.getAsJsonObject("enforcement");
                if (enforcement.size() > 32) throw new IllegalArgumentException("Too many enforcement rules");
                for (var rule : enforcement.entrySet()) {
                    var entry = rule.getValue().getAsJsonObject();
                    if (!Government.EVENTS.contains(entry.get("event").getAsString()) ||
                        !Government.RESPONSES.contains(entry.get("response").getAsString()))
                        throw new IllegalArgumentException("Invalid enforcement rule");
                    if (entry.has("membersExempt") && !entry.getAsJsonPrimitive("membersExempt").isBoolean())
                        throw new IllegalArgumentException("Invalid member exemption");
                }
            }
            if (gov.has("offices")) validateMap(gov.getAsJsonObject("offices"), 32, 200);
            if (gov.has("relationships")) {
                validateMap(gov.getAsJsonObject("relationships"), 128, 32);
                for (var relation : gov.getAsJsonObject("relationships").entrySet())
                    if (!Government.STANCES.contains(relation.getValue().getAsString()))
                        throw new IllegalArgumentException("Invalid stance");
            }
        }
        return decision;
    }

    private static void requireString(JsonElement element, int max) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()
            || element.getAsString().length() > max) throw new IllegalArgumentException("Invalid text field");
    }

    private static void validateMap(JsonObject object, int maxEntries, int maxValue) {
        if (object.size() > maxEntries) throw new IllegalArgumentException("Map too large");
        for (var entry : object.entrySet()) {
            if (entry.getKey().isBlank() || entry.getKey().length() > 64) throw new IllegalArgumentException("Invalid map key");
            requireString(entry.getValue(), maxValue);
        }
    }
}
