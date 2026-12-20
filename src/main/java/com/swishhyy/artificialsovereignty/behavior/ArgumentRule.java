package com.swishhyy.artificialsovereignty.behavior;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Publish-time shape of one primitive's or condition's text arguments: required keys, whole-number
 * ranges, closed choices and registry ID formats. Values containing ${...} are resolved at runtime and
 * skipped. Unlisted keys are allowed, so optional extras keep working. Minecraft-free.
 */
public final class ArgumentRule {
    public enum IdKind { ITEM, BLOCK, ENTITY }

    private static final Pattern ID = Pattern.compile("([a-z0-9_.-]{1,32}:)?[a-z0-9_./-]{1,64}");
    private static final Pattern WHOLE = Pattern.compile("-?\\d{1,9}");

    private final List<String> required = new ArrayList<>();
    private final Map<String, int[]> ranges = new LinkedHashMap<>();
    private final Map<String, Set<String>> choices = new LinkedHashMap<>();
    private final Map<String, IdKind> ids = new LinkedHashMap<>();
    private final List<String> coordinateGroups = new ArrayList<>();
    private String example = "{}";

    /** One key, or alternatives separated by '|' of which at least one must be present. */
    ArgumentRule require(String keys) { required.add(keys); return this; }
    ArgumentRule range(String key, int min, int max) { ranges.put(key, new int[] {min, max}); return this; }
    ArgumentRule choice(String key, String... values) { choices.put(key, Set.of(values)); return this; }
    ArgumentRule id(String key, IdKind kind) { ids.put(key, kind); return this; }
    /** Keys that must appear together as whole numbers, e.g. "x,y,z". */
    ArgumentRule together(String keys) { coordinateGroups.add(keys); return this; }
    ArgumentRule example(String json) { example = json; return this; }

    public Map<String, IdKind> ids() { return ids; }

    public String example() { return example; }

    /** The publish-time checks in words, for the King's on-demand reference ("needs item; count 1-64; e.g. {...}"). */
    public String describe() {
        List<String> parts = new ArrayList<>();
        if (!required.isEmpty()) parts.add("needs " + String.join(", ", required.stream().map(keys -> keys.replace("|", " or ")).toList()));
        ranges.forEach((key, bounds) -> parts.add(key + " " + bounds[0] + "-" + bounds[1]));
        choices.forEach((key, allowed) -> parts.add(key + "=" + String.join("/", new java.util.TreeSet<>(allowed))));
        ids.forEach((key, kind) -> parts.add(key + " is a " + kind.name().toLowerCase(java.util.Locale.ROOT) + " ID"));
        for (String group : coordinateGroups) parts.add(group + " together as whole numbers");
        parts.add("e.g. " + example);
        return String.join("; ", parts);
    }

    /** Throws with the field, the broken rule and a corrected example. */
    void check(String where, String name, Map<String, String> arguments) {
        Map<String, String> args = arguments == null ? Map.of() : arguments;
        for (String keys : required)
            if (java.util.Arrays.stream(keys.split("\\|")).noneMatch(args::containsKey))
                fail(where, name + " needs '" + keys.replace("|", "' or '") + "'");
        for (String group : coordinateGroups) {
            List<String> keys = List.of(group.split(","));
            long present = keys.stream().filter(args::containsKey).count();
            if (present != 0 && present != keys.size()) fail(where, name + " coordinates " + keys + " must be given together");
            for (String key : keys)
                if (args.containsKey(key) && literal(args.get(key)) && !WHOLE.matcher(args.get(key).strip()).matches())
                    fail(where, name + " '" + key + "' must be a whole number, got '" + args.get(key) + "'");
        }
        ranges.forEach((key, bounds) -> {
            String value = args.get(key);
            if (value == null || !literal(value)) return;
            if (!WHOLE.matcher(value.strip()).matches() || Long.parseLong(value.strip()) < bounds[0] || Long.parseLong(value.strip()) > bounds[1])
                fail(where, name + " '" + key + "' must be a whole number " + bounds[0] + "-" + bounds[1] + ", got '" + value + "'");
        });
        choices.forEach((key, allowed) -> {
            String value = args.get(key);
            if (value != null && literal(value) && !allowed.contains(value))
                fail(where, name + " '" + key + "' must be one of " + new java.util.TreeSet<>(allowed) + ", got '" + value + "'");
        });
        ids.forEach((key, kind) -> {
            String value = args.get(key);
            if (value != null && kind == IdKind.BLOCK && value.startsWith("#")) value = value.substring(1); // a block tag such as #logs
            if (value != null && literal(value) && !ID.matcher(value).matches())
                fail(where, name + " '" + key + "' must be a " + kind.name().toLowerCase(java.util.Locale.ROOT)
                    + " ID like oak_log or minecraft:oak_log, got '" + value + "'");
        });
    }

    private void fail(String where, String rule) {
        throw new IllegalArgumentException(where + ": " + rule + "; e.g. " + example);
    }

    /** False for values resolved at runtime from ${...}. */
    public static boolean literal(String value) {
        return !value.contains("${");
    }
}
