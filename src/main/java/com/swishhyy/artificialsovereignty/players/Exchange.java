package com.swishhyy.artificialsovereignty.players;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import java.util.regex.Pattern;

/**
 * Item counts moving between a player and a King in one all-or-nothing exchange, keyed by
 * namespaced item ID. Either side may be empty (a donation), but no item moves both ways.
 */
public record Exchange(Map<String, Integer> fromPlayer, Map<String, Integer> fromKing) {
    public static final int MAX_DONATION = 36 * 64;
    private static final Pattern ITEM = Pattern.compile("([a-z0-9_.-]{1,32}:)?[a-z0-9_./-]{1,64}");

    public Exchange {
        fromPlayer = Collections.unmodifiableMap(new LinkedHashMap<>(fromPlayer));
        fromKing = Collections.unmodifiableMap(new LinkedHashMap<>(fromKing));
        if (fromPlayer.isEmpty() && fromKing.isEmpty()) throw new IllegalArgumentException("Nothing to exchange");
        for (var entry : fromPlayer.entrySet()) requireCount(entry.getKey(), entry.getValue());
        for (var entry : fromKing.entrySet()) requireCount(entry.getKey(), entry.getValue());
        for (String item : fromPlayer.keySet())
            if (fromKing.containsKey(item)) throw new IllegalArgumentException(item + " cannot move both ways in one exchange");
    }

    /** Parses a player's "<item> <count>" donation; a full player inventory is the most one gift can move. */
    public static Exchange donation(String arguments) {
        String[] parts = arguments.strip().split("\\s+");
        if (parts.length != 2 || !parts[1].matches("\\d{1,5}"))
            throw new IllegalArgumentException("Use: donate <item> <count>");
        int count = Integer.parseInt(parts[1]);
        if (count < 1 || count > MAX_DONATION) throw new IllegalArgumentException("Donate 1-" + MAX_DONATION + " items at a time");
        return new Exchange(Map.of(canonicalItem(parts[0].toLowerCase(java.util.Locale.ROOT)), count), Map.of());
    }

    /** "wheat" becomes "minecraft:wheat"; anything that is not an item ID is rejected. */
    public static String canonicalItem(String value) {
        if (value == null || !ITEM.matcher(value).matches()) throw new IllegalArgumentException("Invalid item ID " + value);
        return value.contains(":") ? value : "minecraft:" + value;
    }

    /** Items, with the missing amounts, that the player does not hold. Empty when the player can pay. */
    public List<String> playerShortfall(ToIntFunction<String> playerHolds) {
        return shortfall(fromPlayer, playerHolds);
    }

    /** Items, with the missing amounts, that the King does not physically hold right now. */
    public List<String> kingShortfall(ToIntFunction<String> kingHolds) {
        return shortfall(fromKing, kingHolds);
    }

    private static List<String> shortfall(Map<String, Integer> needed, ToIntFunction<String> holds) {
        List<String> missing = new ArrayList<>();
        for (var entry : needed.entrySet()) {
            int lacking = entry.getValue() - holds.applyAsInt(entry.getKey());
            if (lacking > 0) missing.add(lacking + " " + entry.getKey());
        }
        return missing;
    }

    private static void requireCount(String item, Integer count) {
        canonicalItem(item);
        if (count == null || count < 1) throw new IllegalArgumentException("Count of " + item + " must be at least 1");
    }
}
