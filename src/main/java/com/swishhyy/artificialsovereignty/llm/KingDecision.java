package com.swishhyy.artificialsovereignty.llm;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.behavior.Blueprint;
import com.swishhyy.artificialsovereignty.governance.Government;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Reject malformed or oversized output before it reaches any Minecraft mutation. Every message names the
 * field and the rule it broke and shows a corrected example, so the King can fix its next decision.
 */
public final class KingDecision {
    private static final Gson GSON = new Gson();
    /** Bounds of the King's own notes; validation, storage, succession and the review prompt all use these. */
    public static final int MAX_OBJECTIVE_CHARS = 500, MAX_MEMORY_CHARS = 2500;
    private static final Set<String> FIELDS = Set.of("message", "objective", "memory", "behavior",
        "assignAll", "assignments", "titles", "kingBehavior", "recruit", "recruitTemplate", "government",
        "diplomacy", "blueprint", "membership", "knowledge", "offers");
    private static final Map<String, Integer> TEXT_LIMITS = Map.of("message", 500, "objective", MAX_OBJECTIVE_CHARS, "memory", MAX_MEMORY_CHARS,
        "kingBehavior", 500, "recruitTemplate", 500);
    private static final Map<String, String> MAP_EXAMPLES = Map.of(
        "assignments", "{\"<citizen uuid>\":\"farmer\"}",
        "titles", "{\"<citizen uuid>\":\"Head Miner\"}",
        "diplomacy", "{\"king_2\":\"We propose peace.\"}",
        "membership", "{\"PlayerName\":\"invited\"}");
    private static final int MAX_KNOWLEDGE_QUERIES = 8;
    private static final int MAX_IGNORED_FIELDS = 8;
    /** Added by parse(): the unknown top-level keys that were dropped. Not a field the King may send. */
    public static final String IGNORED = "_ignoredFields";
    private static final String LAW_ID = "[a-zA-Z0-9_-]{1,40}";

    private KingDecision() {}

    public static JsonObject parse(String raw) {
        String json = JsonExtraction.firstObject(raw);
        JsonElement tree;
        try {
            tree = JsonParser.parseString(json);
        } catch (JsonSyntaxException malformed) {
            throw new IllegalArgumentException("The decision is not valid JSON (" + malformed.getMessage()
                + "); reply with one JSON object, e.g. {\"objective\":\"gather wood\"}", malformed);
        }
        if (!tree.isJsonObject()) throw new IllegalArgumentException("The decision must be one JSON object, e.g. {\"objective\":\"gather wood\"}");
        JsonObject decision = tree.getAsJsonObject();
        // Unknown top-level keys change nothing, so they are dropped and reported instead of costing the whole decision.
        var ignored = new com.google.gson.JsonArray();
        for (String key : new java.util.ArrayList<>(decision.keySet()))
            if (!FIELDS.contains(key) && DecisionFields.get(key) == null) {
                if (ignored.size() >= MAX_IGNORED_FIELDS) throw new IllegalArgumentException("Too many unknown decision fields ("
                    + key + ", ...); use only " + allFields());
                decision.remove(key);
                ignored.add(key.length() > 40 ? key.substring(0, 40) : key);
            }
        if (decision.has("identity") && decision.get("identity").isJsonObject()) tidyIdentity(decision.getAsJsonObject("identity"), ignored);
        tidyCommonShapes(decision, ignored);
        for (var entry : decision.entrySet())
            if (!FIELDS.contains(entry.getKey())) DecisionFields.get(entry.getKey()).validate(entry.getValue());
        // A whole job written into kingBehavior (which names a job) is published as the behavior the King then runs.
        if (decision.has("kingBehavior") && decision.get("kingBehavior").isJsonObject() && !decision.has("behavior")
            && decision.getAsJsonObject("kingBehavior").has("id") && decision.getAsJsonObject("kingBehavior").get("id").isJsonPrimitive()) {
            JsonObject job = decision.remove("kingBehavior").getAsJsonObject();
            decision.addProperty("kingBehavior", job.get("id").getAsString());
            decision.add("behavior", job);
            ignored.add("kingBehavior (job moved to behavior)");
        }
        if (decision.has("behavior") && decision.get("behavior").isJsonObject()) tidyBehavior(decision, ignored);
        if (!ignored.isEmpty()) decision.add(IGNORED, ignored);
        TEXT_LIMITS.forEach((field, limit) -> {
            if (decision.has(field)) requireString(decision.get(field), field, limit, "\"" + field + "\":\"text\"");
        });
        if (decision.has("knowledge")) {
            var queries = array(decision, "knowledge", "\"knowledge\":[\"recipe:bread\",\"tool:stone\"]");
            if (queries.size() > MAX_KNOWLEDGE_QUERIES)
                throw new IllegalArgumentException("Field 'knowledge' allows at most " + MAX_KNOWLEDGE_QUERIES + " queries, got " + queries.size()
                    + "; ask the rest next review, e.g. \"knowledge\":[\"recipe:bread\"]");
            for (var query : queries) requireString(query, "knowledge entry", 80, "\"recipe:bread\"");
        }
        if (decision.has("behavior")) BehaviorMachine.parse(decision.get("behavior").toString());
        if (decision.has("blueprint")) {
            object(decision, "blueprint", "{\"id\":\"wall\",\"blocks\":[{\"x\":0,\"y\":0,\"z\":0,\"item\":\"oak_planks\"}]}");
            try {
                Blueprint.validate(GSON.fromJson(decision.get("blueprint"), Blueprint.class));
            } catch (JsonSyntaxException wrongShape) {
                throw new IllegalArgumentException("Field 'blueprint' has the wrong shape (" + wrongShape.getMessage()
                    + "); e.g. {\"id\":\"wall\",\"blocks\":[{\"x\":0,\"y\":0,\"z\":0,\"item\":\"oak_planks\"}]}", wrongShape);
            }
        }
        if (decision.has("offers")) {
            String example = "{\"lunch\":{\"give\":\"bread\",\"quantity\":1,\"receive\":\"wheat\",\"price\":3}}";
            for (var offer : object(decision, "offers", example).entrySet())
                object(decision, "offers." + offer.getKey(), example, offer.getValue());
        }
        if (decision.has("assignAll") && !isBoolean(decision.get("assignAll")))
            throw new IllegalArgumentException("Field 'assignAll' must be true or false, got " + decision.get("assignAll") + "; e.g. \"assignAll\":true");
        if (decision.has("recruit")) {
            var count = decision.get("recruit");
            if (!isWhole(count) || count.getAsInt() < 0 || count.getAsInt() > 1)
                throw new IllegalArgumentException("Field 'recruit' must be the number 0 or 1, got " + count + "; e.g. \"recruit\":1");
        }
        MAP_EXAMPLES.forEach((key, example) -> {
            if (decision.has(key)) validateMap(object(decision, key, example), key, 128, 300, example);
        });
        if (decision.has("membership")) for (var e : decision.getAsJsonObject("membership").entrySet())
            if (!Set.of("member", "invited", "denied", "none").contains(e.getValue().getAsString()))
                throw new IllegalArgumentException("Field 'membership': status for " + e.getKey() + " must be member, invited, denied or none, got '"
                    + e.getValue().getAsString() + "'; e.g. {\"" + e.getKey() + "\":\"invited\"}");
        if (decision.has("government")) validateGovernment(object(decision, "government", "{\"laws\":{\"peace\":\"No fighting in town.\"}}"));
        return decision;
    }

    private static void validateGovernment(JsonObject gov) {
        if (gov.has("name")) requireString(gov.get("name"), "government.name", 80, "\"name\":\"Oak Council\"");
        if (gov.has("constitution")) requireString(gov.get("constitution"), "government.constitution", 500, "\"constitution\":\"text\"");
        if (gov.has("radius")) {
            JsonElement radius = gov.get("radius");
            if (!isWhole(radius) || radius.getAsInt() < 8 || radius.getAsInt() > 256)
                throw new IllegalArgumentException("Field 'government.radius' must be a whole number 8-256, got " + radius + "; e.g. \"radius\":48");
        }
        if (gov.has("laws")) {
            String example = "{\"peace\":\"Sheathe weapons within town.\"}";
            JsonObject laws = object(gov, "government.laws", example);
            validateMap(laws, "government.laws", 32, 300, example);
            for (var law : laws.entrySet())
                if (!law.getKey().matches(LAW_ID))
                    throw new IllegalArgumentException("Field 'government.laws': law id '" + law.getKey()
                        + "' must be 1-40 letters, digits, '_' or '-'; e.g. " + example);
        }
        if (gov.has("taxBread")) {
            var tax = gov.get("taxBread");
            if (!isWhole(tax) || tax.getAsInt() < 0 || tax.getAsInt() > 64)
                throw new IllegalArgumentException("Field 'government.taxBread' must be a whole number 0-64, got " + tax + "; e.g. \"taxBread\":2");
        }
        if (gov.has("enforcement")) validateEnforcement(object(gov, "government.enforcement", "{\"peace\":{\"event\":\"armed\",\"response\":\"warn\"}}"));
        if (gov.has("offices")) {
            String example = "{\"treasurer\":\"keeps the granary\"}";
            validateMap(object(gov, "government.offices", example), "government.offices", 32, 200, example);
        }
        if (gov.has("relationships")) {
            String example = com.swishhyy.artificialsovereignty.diplomacy.StanceOrder.EXAMPLE;
            JsonObject relationships = object(gov, "government.relationships", example);
            if (relationships.size() > Government.MAX_RELATIONSHIPS)
                throw new IllegalArgumentException("Field 'government.relationships' allows at most " + Government.MAX_RELATIONSHIPS + " entries; e.g. " + example);
            for (var relation : relationships.entrySet()) {
                if (relation.getKey().isBlank() || relation.getKey().length() > 64)
                    throw new IllegalArgumentException("Field 'government.relationships' has a blank or over-64-character key '" + relation.getKey() + "'; e.g. " + example);
                com.swishhyy.artificialsovereignty.diplomacy.StanceOrder.parse(relation.getValue(), "government.relationships." + relation.getKey());
            }
        }
    }

    private static void validateEnforcement(JsonObject enforcement) {
        String example = "{\"peace\":{\"event\":\"armed\",\"response\":\"warn\",\"membersExempt\":true}}";
        if (enforcement.size() > 32)
            throw new IllegalArgumentException("Field 'government.enforcement' allows at most 32 rules, got " + enforcement.size() + "; e.g. " + example);
        for (var rule : enforcement.entrySet()) {
            String where = "government.enforcement." + rule.getKey();
            JsonObject entry = object(enforcement, where, example, rule.getValue());
            String event = entry.has("event") && isString(entry.get("event")) ? entry.get("event").getAsString() : null;
            if (event == null || !Government.EVENTS.contains(event))
                throw new IllegalArgumentException("Field '" + where + ".event' must be one of " + new TreeSet<>(Government.EVENTS)
                    + ", got " + entry.get("event") + "; e.g. " + example);
            String response = entry.has("response") && isString(entry.get("response")) ? entry.get("response").getAsString() : null;
            if (response == null || !Government.RESPONSES.contains(response))
                throw new IllegalArgumentException("Field '" + where + ".response' must be one of " + new TreeSet<>(Government.RESPONSES)
                    + ", got " + entry.get("response") + "; e.g. " + example);
            if (entry.has("membersExempt") && !isBoolean(entry.get("membersExempt")))
                throw new IllegalArgumentException("Field '" + where + ".membersExempt' must be true or false; e.g. " + example);
        }
    }

    /** True for a top-level decision field name, built in or registered. */
    public static boolean isField(String name) {
        return name != null && (FIELDS.contains(name) || DecisionFields.get(name) != null);
    }

    // Small models put states beside "states" and assignAll inside the job; both have one clear meaning, so move them.
    private static final List<String> OPTIONAL_IDENTITY = List.of("emblem", "citizenNaming", "settlementNames", "banner", "districts", "customs");

    /**
     * Drops identity details that do not parse, one at a time, so a bad emblem or custom does not sink the
     * name, colors and the rest of the decision. A bad name or colors still rejects the decision; a missing one keeps the
     * kingdom's current value.
     */
    private static void tidyIdentity(JsonObject identity, com.google.gson.JsonArray dropped) {
        tidyColors(identity, dropped);
        JsonObject base = new JsonObject();
        for (String key : List.of("name", "colors")) if (identity.has(key)) base.add(key, identity.get(key));
        if (!parses(base)) return; // a bad name or colors is the King's to fix
        for (String key : OPTIONAL_IDENTITY) {
            if (!identity.has(key)) continue;
            JsonObject probe = base.deepCopy();
            probe.add(key, identity.get(key));
            try {
                com.swishhyy.artificialsovereignty.identity.KingdomIdentity.parse(probe);
            } catch (IllegalArgumentException invalid) {
                identity.remove(key);
                dropped.add("identity." + key + " (dropped: " + invalid.getMessage() + ")");
            }
        }
    }

    /** Common, unambiguous shape slips that would otherwise throw a whole decision away; each is noted. */
    private static void tidyCommonShapes(JsonObject decision, com.google.gson.JsonArray notes) {
        // "adopt":["farmer","small_house"] or "adopt":"farmer" mean each with default values.
        JsonElement adopt = decision.get("adopt");
        if (adopt != null && (adopt.isJsonArray() || (adopt.isJsonPrimitive() && adopt.getAsJsonPrimitive().isString()))) {
            JsonObject byName = new JsonObject();
            for (JsonElement name : adopt.isJsonArray() ? adopt.getAsJsonArray() : List.of(adopt))
                if (name.isJsonPrimitive() && name.getAsJsonPrimitive().isString()) byName.add(name.getAsString(), new JsonObject());
            if (byName.size() > 0) {
                decision.add("adopt", byName);
                notes.add("adopt (a list of names was read as each with its default values)");
            }
        }
        tidyProjects(decision, notes);
        JsonElement queries = decision.get("knowledge");
        if (queries != null && queries.isJsonArray() && queries.getAsJsonArray().size() > MAX_KNOWLEDGE_QUERIES) {
            var kept = new com.google.gson.JsonArray();
            for (int i = 0; i < MAX_KNOWLEDGE_QUERIES; i++) kept.add(queries.getAsJsonArray().get(i));
            decision.add("knowledge", kept);
            notes.add("knowledge (kept the first " + MAX_KNOWLEDGE_QUERIES + " queries; ask the rest next review)");
        }
        if (decision.get("government") instanceof JsonObject gov && gov.get("laws") instanceof JsonObject laws) {
            JsonObject renamed = new JsonObject();
            boolean changed = false;
            for (var entry : laws.entrySet()) {
                String id = entry.getKey().strip().toLowerCase(java.util.Locale.ROOT).replace(' ', '_');
                changed |= !id.equals(entry.getKey());
                renamed.add(id, entry.getValue());
            }
            if (changed) {
                gov.add("laws", renamed);
                notes.add("government.laws (names lower-cased to ids)");
            }
        }
        // Place and field names are lower-case ids; "Hearthmere Wheat" means hearthmere_wheat.
        for (String field : List.of("fields", "places")) {
            JsonElement named = decision.get(field);
            if (named == null || !named.isJsonObject()) continue;
            JsonObject renamed = new JsonObject();
            boolean changed = false;
            for (var entry : named.getAsJsonObject().entrySet()) {
                String id = entry.getKey().strip().toLowerCase(java.util.Locale.ROOT).replace(' ', '_');
                changed |= !id.equals(entry.getKey());
                renamed.add(id, entry.getValue());
            }
            if (changed) {
                decision.add(field, renamed);
                notes.add(field + " (names lower-cased to ids)");
            }
        }
        // templates.adopt copies another King's offered jobs; a plain list of names there means the library's adopt.
        if (decision.get("templates") instanceof JsonObject templates && templates.get("adopt") instanceof com.google.gson.JsonArray names) {
            JsonObject merged = decision.get("adopt") instanceof JsonObject existing ? existing : new JsonObject();
            for (JsonElement name : names)
                if (name.isJsonPrimitive() && name.getAsJsonPrimitive().isString()) merged.add(name.getAsString(), new JsonObject());
            templates.remove("adopt");
            if (templates.size() == 0) decision.remove("templates");
            decision.add("adopt", merged);
            notes.add("templates.adopt (a list of names was read as library adopt)");
        }
        // "adopt":{"small_house":true} or {"small_house":"small_house"} mean default values.
        if (decision.get("adopt") instanceof JsonObject adopted)
            for (var entry : List.copyOf(adopted.entrySet()))
                if (!entry.getValue().isJsonObject()) adopted.add(entry.getKey(), new JsonObject());
        JsonElement recruit = decision.get("recruit");
        if (recruit != null && isWhole(recruit) && recruit.getAsInt() > 1) {
            decision.addProperty("recruit", 1);
            notes.add("recruit (lowered to 1: one recruit per decision)");
        }
    }

    /** Colours given as dye names, bare hex or a two-item list become {"primary":"#RRGGBB","secondary":"#RRGGBB"}. */
    private static void tidyColors(JsonObject identity, com.google.gson.JsonArray notes) {
        JsonElement colors = identity.get("colors");
        if (colors == null) return;
        JsonObject fixed = new JsonObject();
        if (colors.isJsonArray() && colors.getAsJsonArray().size() == 2) {
            fixed.add("primary", colors.getAsJsonArray().get(0));
            fixed.add("secondary", colors.getAsJsonArray().get(1));
        } else if (colors.isJsonObject()) {
            fixed = colors.getAsJsonObject().deepCopy();
        } else {
            dropColors(identity, notes);
            return;
        }
        boolean changed = colors.isJsonArray();
        for (String key : List.of("primary", "secondary")) {
            JsonElement value = fixed.get(key);
            if (value == null || !value.isJsonPrimitive()) continue;
            String hex = com.swishhyy.artificialsovereignty.identity.KingdomBanner.hex(value.getAsString());
            if (hex != null && !hex.equals(value.getAsString())) {
                fixed.addProperty(key, hex);
                changed = true;
            }
        }
        for (String key : List.of("primary", "secondary")) {
            JsonElement value = fixed.get(key);
            // A colour the game cannot read (say "gold") costs the colours, not the whole decision.
            if (value != null && !(value.isJsonPrimitive() && value.getAsString().matches("#[0-9A-Fa-f]{6}"))) {
                dropColors(identity, notes);
                return;
            }
        }
        if (changed) {
            identity.add("colors", fixed);
            notes.add("identity.colors (read as " + fixed + ")");
        }
    }

    private static void dropColors(JsonObject identity, com.google.gson.JsonArray notes) {
        identity.remove("colors");
        notes.add("identity.colors (dropped: use {\"primary\":\"#RRGGBB\",\"secondary\":\"#RRGGBB\"} or dye names such as red)");
    }

    /** A single project instead of a list, extra keys and punctuation in a purpose would each throw the whole plan away. */
    private static void tidyProjects(JsonObject decision, com.google.gson.JsonArray notes) {
        if (!(decision.get("projects") instanceof JsonObject projects)) return;
        // Every projects order is a list; one entry on its own (an object, or a single id) means a list of one.
        for (String key : List.of("create", "revise", "extend", "cancel", "demolish")) {
            JsonElement single = projects.get(key);
            if (single == null || single.isJsonArray() || single.isJsonNull()) continue;
            if (!single.isJsonObject() && !(single.isJsonPrimitive() && single.getAsJsonPrimitive().isString())) continue;
            var list = new com.google.gson.JsonArray();
            list.add(single);
            projects.add(key, list);
            notes.add("projects." + key + " (one entry was read as a list of one)");
        }
        if (!(projects.get("create") instanceof com.google.gson.JsonArray creates)) return;
        for (JsonElement element : creates) {
            if (!(element instanceof JsonObject create)) continue;
            for (String key : List.copyOf(create.keySet())) {
                if (com.swishhyy.artificialsovereignty.construction.ProjectsField.CREATE_KEYS.contains(key)) continue;
                create.remove(key);
                notes.add("projects.create." + key + " (ignored: not a project setting)");
            }
            if (create.get("purpose") instanceof JsonElement purpose && purpose.isJsonPrimitive()) {
                String raw = purpose.getAsString(), clean = raw.replaceAll("[^a-zA-Z0-9 _-]", " ").replaceAll(" +", " ").strip();
                if (clean.length() > 32) clean = clean.substring(0, 32).strip();
                if (!clean.equals(raw) && !clean.isEmpty()) {
                    create.addProperty("purpose", clean);
                    notes.add("projects.create.purpose (read as \"" + clean + "\")");
                }
            }
        }
    }

    private static boolean parses(JsonObject identity) {
        try {
            com.swishhyy.artificialsovereignty.identity.KingdomIdentity.parse(identity);
            return true;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private static void tidyBehavior(JsonObject decision, com.google.gson.JsonArray moved) {
        JsonObject behavior = decision.getAsJsonObject("behavior");
        for (String key : new java.util.ArrayList<>(behavior.keySet())) {
            if (com.swishhyy.artificialsovereignty.behavior.BehaviorMachine.MACHINE_FIELDS.contains(key)) continue;
            JsonElement value = behavior.get(key);
            if (value.isJsonObject() && value.getAsJsonObject().has("action")) {
                if (!behavior.has("states") || !behavior.get("states").isJsonObject()) behavior.add("states", new JsonObject());
                JsonObject states = behavior.getAsJsonObject("states");
                if (states.has(key)) continue;
                states.add(key, behavior.remove(key));
                moved.add("behavior." + key + " (moved into states)");
            } else if (isField(key) && !key.equals("behavior") && !decision.has(key)) {
                decision.add(key, behavior.remove(key));
                moved.add("behavior." + key + " (moved to the top level)");
            }
        }
    }

    private static String allFields() {
        Set<String> names = new TreeSet<>(FIELDS);
        DecisionFields.all().forEach(field -> names.add(field.name()));
        return names.toString();
    }

    private static boolean isString(JsonElement element) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString();
    }

    private static boolean isBoolean(JsonElement element) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean();
    }

    private static boolean isWhole(JsonElement element) {
        if (element == null || !element.isJsonPrimitive() || element.getAsJsonPrimitive().isBoolean()) return false;
        // Quoted numbers must be plain digits, so the later getAsInt() reads them too.
        if (element.getAsJsonPrimitive().isString() && !element.getAsString().matches("-?\\d{1,10}")) return false;
        double value;
        try {
            value = Double.parseDouble(element.getAsString().strip()); // models often quote numbers: "32"
        } catch (NumberFormatException notNumber) {
            return false;
        }
        return value == Math.rint(value) && Math.abs(value) <= Integer.MAX_VALUE;
    }

    private static JsonObject object(JsonObject parent, String field, String example) {
        return object(parent, field, example, parent.get(field.substring(field.lastIndexOf('.') + 1)));
    }

    private static JsonObject object(JsonObject parent, String field, String example, JsonElement value) {
        if (value == null || !value.isJsonObject())
            throw new IllegalArgumentException("Field '" + field + "' must be a JSON object, got " + value + "; e.g. " + example);
        return value.getAsJsonObject();
    }

    private static com.google.gson.JsonArray array(JsonObject parent, String field, String example) {
        JsonElement value = parent.get(field);
        if (value == null || !value.isJsonArray())
            throw new IllegalArgumentException("Field '" + field + "' must be a JSON array, got " + value + "; e.g. " + example);
        return value.getAsJsonArray();
    }

    private static void requireString(JsonElement element, String field, int max, String example) {
        if (!isString(element))
            throw new IllegalArgumentException("Field '" + field + "' must be a JSON string, got " + element + "; e.g. " + example);
        if (element.getAsString().length() > max)
            throw new IllegalArgumentException("Field '" + field + "' allows at most " + max + " characters, got "
                + element.getAsString().length() + "; shorten it");
    }

    private static void validateMap(JsonObject object, String field, int maxEntries, int maxValue, String example) {
        if (object.size() > maxEntries)
            throw new IllegalArgumentException("Field '" + field + "' allows at most " + maxEntries + " entries, got " + object.size() + "; e.g. " + example);
        for (var entry : object.entrySet()) {
            if (entry.getKey().isBlank() || entry.getKey().length() > 64)
                throw new IllegalArgumentException("Field '" + field + "' has a blank or over-64-character key '" + entry.getKey() + "'; e.g. " + example);
            requireString(entry.getValue(), field + "." + entry.getKey(), maxValue, example);
        }
    }
}
