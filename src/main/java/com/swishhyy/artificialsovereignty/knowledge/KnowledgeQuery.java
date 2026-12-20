package com.swishhyy.artificialsovereignty.knowledge;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * A prefixed King knowledge query answered from live game data ("recipe:bread", "tool:stone").
 * Parsing and answer bounding are Minecraft-free so they stay unit-testable.
 */
public record KnowledgeQuery(Kind kind, String subject) {
    /** Longest answer to one query; eight queries must fit in the King's knowledge notes. */
    public static final int MAX_ANSWER_CHARS = 600;
    public static final int MAX_ALTERNATIVES = 3;
    private static final Pattern IDENTIFIER = Pattern.compile("([a-z0-9_.-]{1,32}:)?[a-z0-9_./-]{1,64}");

    public enum Kind {
        RECIPE("recipe"), USES("uses"), TOOL("tool"), WORKSTATION("workstation"),
        /** Multi-stage plan down to raw materials, ignoring stock. */
        REQUIRES("requires"),
        /** The same plan against the King's carried items and recorded storage. */
        CRAFTABLE("craftable"),
        /** Every way to come by an item: recipes, blocks that drop it, and the routes no registry lists. */
        OBTAIN("obtain"),
        BLOCK("block"), ITEM("item"), FOOD("food"), ANIMAL("animal"), MOB("mob"), BIOME("biome"),
        ENCHANTMENT("enchantment"), BREWING("brewing"), STRUCTURE("structure"), DIMENSION("dimension");

        final String prefix;

        Kind(String prefix) { this.prefix = prefix; }
    }

    /** Empty when the term is not a prefixed query; such terms fall through to the fact catalog. */
    public static Optional<KnowledgeQuery> parse(String term) {
        if (term == null) return Optional.empty();
        String lower = term.trim().toLowerCase(Locale.ROOT);
        for (Kind kind : Kind.values()) {
            if (!lower.startsWith(kind.prefix + ":")) continue;
            String subject = lower.substring(kind.prefix.length() + 1).trim();
            if (!IDENTIFIER.matcher(subject).matches()) throw new IllegalArgumentException(
                "expected " + kind.prefix + ":<registry ID>");
            return Optional.of(new KnowledgeQuery(kind, subject));
        }
        return Optional.empty();
    }

    /** Canonical spelling ("recipe:bread" for "Recipe: minecraft:bread"), so the same question is recognised. */
    public String term() {
        return kind.prefix + ":" + shortId(subject);
    }

    /** "minecraft:oak_planks" reads as "oak_planks"; modded namespaces are kept. */
    public static String shortId(String id) {
        return id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
    }

    /** One ingredient slot: up to {@link #MAX_ALTERNATIVES} accepted items, then a count of the rest. */
    public static String alternatives(List<String> ids) {
        if (ids.isEmpty()) return "-";
        String shown = String.join("|", ids.stream().limit(MAX_ALTERNATIVES).map(KnowledgeQuery::shortId).toList());
        return ids.size() > MAX_ALTERNATIVES ? shown + "|+" + (ids.size() - MAX_ALTERNATIVES) + " more" : shown;
    }

    /** Joins answer lines under the query, never exceeding {@link #MAX_ANSWER_CHARS}. */
    public static String answer(String term, List<String> lines, String whenEmpty) {
        StringBuilder text = new StringBuilder(term).append(": ");
        if (lines.isEmpty()) return text.append(whenEmpty).toString();
        int written = 0;
        for (String line : lines) {
            String separator = written == 0 ? "" : "; ";
            String omitted = " (+" + (lines.size() - written) + " more)";
            int reserve = written == lines.size() - 1 ? 0 : omitted.length();
            if (text.length() + separator.length() + line.length() + reserve > MAX_ANSWER_CHARS) {
                text.append(omitted);
                return text.toString();
            }
            text.append(separator).append(line);
            written++;
        }
        return text.toString();
    }
}
