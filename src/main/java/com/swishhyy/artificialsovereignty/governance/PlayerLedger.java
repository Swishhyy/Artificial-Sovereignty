package com.swishhyy.artificialsovereignty.governance;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Facts a kingdom has observed about players, keyed by player UUID. Totals per kind are never
 * trimmed; only the recent fact list and the number of tracked players are bounded. No score is
 * derived: the King interprets the facts.
 */
public final class PlayerLedger {
    public static final int MAX_PLAYERS = 256;
    public static final int RECENT_FACTS = 12;
    public static final int MAX_DETAIL = 80;
    public static final Set<String> KINDS = Set.of("entered", "left", "broke_block", "harmed_citizen", "harmed_king",
        "traded", "donated", "joined", "left_kingdom", "paid_tax", "law_violation", "fine_paid", "pardoned",
        "restitution_paid", "exiled", "detained", "acquitted", "convicted", "bounty_claimed", "appointed", "applied",
        "took_items", "arrested", "surrendered");
        "assisted", "stole", "betrayed", "contract_fulfilled", "fought_alongside", "agreement");

    public record Fact(long day, String kind, String detail) {
        @Override public String toString() {
            return "d" + day + " " + kind + (detail.isEmpty() ? "" : " " + detail);
        }
    }

    public static final class PlayerRecord {
        public String name = "";
        public long firstDay;
        public long lastDay;
        public Map<String, Integer> counts = new TreeMap<>();
        public List<Fact> recent = new ArrayList<>();
    }

    private Map<String, PlayerRecord> players = new LinkedHashMap<>();

    public void record(String uuid, String name, long day, String kind, String detail) {
        if (!KINDS.contains(kind)) throw new IllegalArgumentException("Unknown ledger fact " + kind);
        PlayerRecord player = players.get(uuid);
        if (player == null) {
            if (players.size() >= MAX_PLAYERS) evictLeastRecent();
            player = new PlayerRecord();
            player.firstDay = day;
            players.put(uuid, player);
        }
        player.name = name;
        player.lastDay = Math.max(player.lastDay, day);
        player.counts.merge(kind, 1, Integer::sum);
        if (player.recent.size() >= RECENT_FACTS) player.recent.removeFirst();
        String text = detail == null ? "" : detail;
        player.recent.add(new Fact(day, kind, text.length() > MAX_DETAIL ? text.substring(0, MAX_DETAIL) : text));
    }

    public PlayerRecord get(String uuid) {
        return players.get(uuid);
    }

    /** UUID of a player this kingdom has observed, by UUID, "player:UUID" or a unique last-known name; null when unknown. */
    public String resolve(String subject) {
        String key = subject.startsWith("player:") ? subject.substring(7) : subject;
        if (players.containsKey(key)) return key;
        List<String> matches = players.entrySet().stream()
            .filter(entry -> entry.getValue().name.equalsIgnoreCase(key)).map(Map.Entry::getKey).toList();
        if (matches.size() > 1) throw new IllegalArgumentException("Name " + key + " matches several players; use one of "
            + matches.stream().map(uuid -> "player:" + uuid).toList());
        return matches.isEmpty() ? null : matches.getFirst();
    }

    public int size() {
        return players.size();
    }

    private void evictLeastRecent() {
        players.entrySet().stream().min(Comparator.comparingLong(e -> e.getValue().lastDay))
            .map(Map.Entry::getKey).ifPresent(players::remove);
    }

    /** Most recently active players first, each with totals and their latest few facts. */
    public String summary(int limit, int factsPerPlayer) {
        StringBuilder text = new StringBuilder();
        players.entrySet().stream()
            .sorted(Comparator.comparingLong((Map.Entry<String, PlayerRecord> e) -> e.getValue().lastDay).reversed())
            .limit(limit)
            .forEach(e -> {
                PlayerRecord player = e.getValue();
                List<Fact> latest = player.recent.subList(Math.max(0, player.recent.size() - factsPerPlayer), player.recent.size());
                text.append(player.name).append(" player:").append(e.getKey())
                    .append(" days ").append(player.firstDay).append('-').append(player.lastDay)
                    .append(' ').append(player.counts).append(" latest ").append(latest).append(" | ");
            });
        return text.toString();
    }
}
