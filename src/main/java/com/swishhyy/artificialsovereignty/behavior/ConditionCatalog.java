package com.swishhyy.artificialsovereignty.behavior;

import com.swishhyy.artificialsovereignty.behavior.ArgumentRule.IdKind;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Every condition name check_condition, transitions and interrupts accept, with its argument rule.
 * A condition implemented anywhere must be listed here, or publishing a template that uses it is rejected.
 */
public final class ConditionCatalog {
    /** Used when a check_condition state omits "condition", as older templates did. */
    public static final String DEFAULT = "inventory";
    public static final Set<String> SCOPES = Set.of("self", "department", "kingdom");
    private static final Map<String, ArgumentRule> CONDITIONS = new LinkedHashMap<>();

    static {
        add("inventory", rule().require("item").id("item", IdKind.ITEM).range("count", 1, 512)
            .example("{\"condition\":\"inventory\",\"item\":\"bread\",\"count\":\"3\"}"));
        add("hungry", rule().example("{\"condition\":\"hungry\"}"));
        add("has_bed", rule().example("{\"condition\":\"has_bed\"}"));
        add("health_below", rule().range("health", 1, 200).example("{\"condition\":\"health_below\",\"health\":\"8\"}"));
        add("hostile_nearby", rule().range("radius", 1, 32).example("{\"condition\":\"hostile_nearby\",\"radius\":\"12\"}"));
        add("block", rule().require("block").id("block", IdKind.BLOCK).together("x,y,z")
            .example("{\"condition\":\"block\",\"block\":\"chest\",\"x\":\"10\",\"y\":\"64\",\"z\":\"-3\"}"));
        add("var", rule().require("name").choice("scope", "self", "department", "kingdom")
            .example("{\"condition\":\"var\",\"name\":\"loads\",\"at_least\":\"3\"} or with \"scope\":\"kingdom\""));
        add("time", rule().require("from").require("to").range("from", 0, 23999).range("to", 0, 23999)
            .example("{\"condition\":\"time\",\"from\":\"0\",\"to\":\"12000\"} (day ticks; 0 = sunrise, wraps past 23999)"));
        add("weather", rule().require("is").choice("is", "clear", "rain", "thunder")
            .example("{\"condition\":\"weather\",\"is\":\"rain\"}"));
        add("equipped", rule().require("item").id("item", IdKind.ITEM).choice("slot", "mainhand", "offhand", "head", "chest", "legs", "feet")
            .example("{\"condition\":\"equipped\",\"item\":\"iron_helmet\",\"slot\":\"head\"}"));
        add("storage_has", rule().require("storage").require("item").id("item", IdKind.ITEM).range("count", 1, 100000)
            .example("{\"condition\":\"storage_has\",\"storage\":\"granary\",\"item\":\"wheat\",\"count\":\"32\"}"));
        add("project_complete", rule().require("project").example("{\"condition\":\"project_complete\",\"project\":\"wall\"}"));
        add("project_progress", rule().require("project").require("at_least").range("at_least", 0, 100)
            .example("{\"condition\":\"project_progress\",\"project\":\"wall\",\"at_least\":\"50\"}"));
        add("citizens_nearby", rule().range("radius", 1, 32).range("count", 1, 64)
            .example("{\"condition\":\"citizens_nearby\",\"radius\":\"8\",\"count\":\"2\"}"));
        add("in_territory", rule().require("which").choice("which", "own", "foreign", "none")
            .example("{\"condition\":\"in_territory\",\"which\":\"own\"}"));
        add("at_war", rule().example("{\"condition\":\"at_war\"} or {\"condition\":\"at_war\",\"king\":\"king_2\"}"));
        add("relation", rule().require("king").require("status").choice("status", "neutral", "wary", "peaceful", "allied", "hostile")
            .example("{\"condition\":\"relation\",\"king\":\"king_2\",\"status\":\"hostile\"}"));
        add("emergency", rule().example("{\"condition\":\"emergency\"}"));
        add("has_task", rule().example("{\"condition\":\"has_task\"}"));
        add("hydrated", rule().together("x,y,z").example("{\"condition\":\"hydrated\",\"x\":\"10\",\"y\":\"63\",\"z\":\"-3\"} (or a remembered place)"));
        add("mature", rule().together("x,y,z").example("{\"condition\":\"mature\",\"x\":\"10\",\"y\":\"64\",\"z\":\"-3\"}"));
        add("alert", rule().range("radius", 1, 128).example("{\"condition\":\"alert\",\"radius\":\"48\"}"));
        add("objective", rule().example("{\"condition\":\"objective\"} or with \"place\":\"ford\" or \"king\":\"king_2\""));
        add("night", rule().example("{\"condition\":\"night\"}"));
        add("time_between", rule().range("from", 0, 23999).range("to", 0, 23999)
            .example("{\"condition\":\"time_between\",\"from\":\"12000\",\"to\":\"23999\"}"));
        add("alarm", rule().example("{\"condition\":\"alarm\"}"));
        add("theft", rule().range("minutes", 1, 60).choice("seen", "true", "false")
            .example("{\"condition\":\"theft\",\"minutes\":\"5\",\"seen\":\"true\"} (something was taken from your containers; seen: a citizen saw who)"));
        add("tool_durability_below", rule().range("percent", 1, 100).example("{\"condition\":\"tool_durability_below\",\"percent\":\"10\"}"));
        add("dark", rule().range("light", 1, 15).example("{\"condition\":\"dark\",\"light\":\"8\"}"));
        add("block_tag", rule().require("tag").together("x,y,z")
            .example("{\"condition\":\"block_tag\",\"tag\":\"minecraft:logs\",\"x\":\"10\",\"y\":\"64\",\"z\":\"-3\"}"));
        // Evaluated by the dimensions cluster in WorldActions; listed so templates using them can be published.
        add("lava_nearby", rule().range("radius", 1, 8).example("{\"condition\":\"lava_nearby\",\"radius\":\"4\"}"));
        add("mob_nearby", rule().require("entity").id("entity", IdKind.ENTITY).range("radius", 1, 32)
            .example("{\"condition\":\"mob_nearby\",\"entity\":\"ghast\",\"radius\":\"16\"}"));
        add("in_dimension", rule().require("dimension").example("{\"condition\":\"in_dimension\",\"dimension\":\"the_nether\"}"));
        add("hurt_recently", rule().range("seconds", 1, 60).example("{\"condition\":\"hurt_recently\",\"seconds\":\"10\"}"));
        add("site_status", rule().require("site").require("status").choice("status", "active", "depleted", "abandoned")
            .example("{\"condition\":\"site_status\",\"site\":\"north_mine\",\"status\":\"depleted\"}"));
    }

    private ConditionCatalog() {}

    /** True when day time (any tick count) falls in [from, to) of the 24000-tick day, wrapping past midnight when to < from. */
    public static boolean withinDayWindow(int from, int to, long time) {
        long tick = Math.floorMod(time, 24000L);
        return from <= to ? tick >= from && tick < to : tick >= from || tick < to;
    }

    private static ArgumentRule rule() {
        return new ArgumentRule();
    }

    private static void add(String name, ArgumentRule rule) {
        if (CONDITIONS.put(name, rule) != null) throw new IllegalStateException("Duplicate condition " + name);
    }

    public static Set<String> names() {
        return Collections.unmodifiableSet(CONDITIONS.keySet());
    }

    /** Rule for the condition named in the map, or null for unknown names. */
    public static ArgumentRule rule(Map<String, String> condition) {
        return CONDITIONS.get(condition.getOrDefault("condition", DEFAULT));
    }

    /** Validates a condition map; ${...} condition names are resolved at runtime and only checked then. */
    static void check(String where, Map<String, String> condition) {
        String name = condition.getOrDefault("condition", DEFAULT);
        if (!ArgumentRule.literal(name)) return;
        ArgumentRule rule = CONDITIONS.get(name);
        if (rule == null)
            throw new IllegalArgumentException(where + ": unknown condition '" + name
                + "'; e.g. {\"condition\":\"hostile_nearby\",\"radius\":\"12\"}; allowed: " + names());
        rule.check(where, "condition " + name, condition);
    }
}
