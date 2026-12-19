package com.swishhyy.artificialsovereignty.players;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * A structured "@king ..." request a player typed: petitions, settlements, tracked contracts and
 * their own records. Anything else is not a request and goes to the King as free speech.
 */
public record ChatRequest(Verb verb, String argument, Petition.Kind kind, Map<String, Integer> gives,
                          Map<String, Integer> wants, String text) {
    public enum Verb { PROPOSE, APPLY, PETITION, SETTLE, WITHDRAW, ACCEPT, ABANDON, CLAIM, RENOUNCE, PETITIONS, HISTORY }

    public static final String USAGE = "Requests: propose <n> <item> ... for <n> <item> ...; apply citizenship [words]; apply office <title>;"
        + " petition peace|alliance|non_aggression [words]; settle <petition>; withdraw <petition>; accept|abandon|claim <contract>;"
        + " renounce; petitions; history.";
    private static final Set<String> VERBS = Set.of("propose", "apply", "petition", "settle", "withdraw", "accept", "abandon",
        "claim", "renounce", "petitions", "history");
    private static final String ID = "[a-z0-9_-]{1,32}";

    /**
     * Null when the text is not a request (no request verb, or a verb followed by ordinary words). Throws
     * with usage help for a malformed propose, apply or petition.
     */
    public static ChatRequest parse(String text) {
        String trimmed = text.strip();
        int space = trimmed.indexOf(' ');
        String verb = (space < 0 ? trimmed : trimmed.substring(0, space)).toLowerCase(Locale.ROOT);
        if (!VERBS.contains(verb)) return null;
        String rest = space < 0 ? "" : trimmed.substring(space + 1).strip();
        return switch (verb) {
            case "propose" -> propose(rest);
            case "apply" -> apply(rest);
            case "petition" -> petition(rest);
            // Anything else after these verbs is ordinary speech ("accept my apology"), not a request.
            case "renounce", "petitions", "history" -> rest.isEmpty()
                ? new ChatRequest(Verb.valueOf(verb.toUpperCase(Locale.ROOT)), null, null, null, null, null) : null;
            default -> {
                String id = rest.toLowerCase(Locale.ROOT);
                yield id.matches(ID) ? new ChatRequest(Verb.valueOf(verb.toUpperCase(Locale.ROOT)), id, null, null, null, null) : null;
            }
        };
    }

    private static ChatRequest propose(String rest) {
        String[] sides = rest.toLowerCase(Locale.ROOT).split("\\s+for\\s+");
        if (sides.length != 2) throw new IllegalArgumentException("Use: propose 16 wheat for 1 emerald (up to 4 items a side)");
        Map<String, Integer> gives = items(sides[0]), wants = items(sides[1]);
        new Exchange(gives, wants);
        return new ChatRequest(Verb.PROPOSE, null, Petition.Kind.TRADE, gives, wants, null);
    }

    private static ChatRequest apply(String rest) {
        String lower = rest.toLowerCase(Locale.ROOT);
        if (lower.equals("citizenship") || lower.startsWith("citizenship "))
            return new ChatRequest(Verb.APPLY, null, Petition.Kind.CITIZENSHIP, null, null, words(rest.substring("citizenship".length())));
        if (lower.startsWith("office ")) {
            String office = rest.substring("office ".length()).strip();
            if (office.isEmpty() || office.length() > PlayersOrders.MAX_OFFICE)
                throw new IllegalArgumentException("Use: apply office <title of 1-" + PlayersOrders.MAX_OFFICE + " characters>");
            return new ChatRequest(Verb.APPLY, office, Petition.Kind.OFFICE, null, null, null);
        }
        throw new IllegalArgumentException("Use: apply citizenship [words] or apply office <title>");
    }

    private static ChatRequest petition(String rest) {
        int space = rest.indexOf(' ');
        String kind = (space < 0 ? rest : rest.substring(0, space)).toLowerCase(Locale.ROOT);
        Petition.Kind parsed;
        try {
            parsed = Petition.Kind.parse(kind);
        } catch (IllegalArgumentException unknown) {
            parsed = null;
        }
        if (parsed == null || !parsed.agreement()) throw new IllegalArgumentException("Use: petition peace|alliance|non_aggression [words]");
        return new ChatRequest(Verb.PETITION, null, parsed, null, null, words(space < 0 ? "" : rest.substring(space)));
    }

    /** "16 wheat 2 minecraft:carrot" in count-item pairs. */
    static Map<String, Integer> items(String side) {
        String[] tokens = side.strip().split("\\s+");
        if (tokens.length % 2 != 0 || tokens.length / 2 > JsonFields.MAX_ITEM_KINDS)
            throw new IllegalArgumentException("Name up to " + JsonFields.MAX_ITEM_KINDS + " items as <count> <item> pairs");
        Map<String, Integer> items = new LinkedHashMap<>();
        for (int i = 0; i < tokens.length; i += 2) {
            if (!tokens[i].matches("\\d{1,3}")) throw new IllegalArgumentException("Counts come before items, e.g. 16 wheat");
            int count = Integer.parseInt(tokens[i]);
            if (count < 1 || count > JsonFields.MAX_ITEM_COUNT) throw new IllegalArgumentException("Counts must be 1-" + JsonFields.MAX_ITEM_COUNT);
            if (items.put(Exchange.canonicalItem(tokens[i + 1]), count) != null) throw new IllegalArgumentException(tokens[i + 1] + " is listed twice");
        }
        return items;
    }

    private static String words(String text) {
        String stripped = text.strip();
        return stripped.isEmpty() ? null : stripped;
    }
}
