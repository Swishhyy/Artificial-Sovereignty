package com.swishhyy.artificialsovereignty.governance;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Deterministic citizen loyalty, King-defined factions and rebellion. Loyalty moves once per day from
 * observable conditions (hunger, homelessness, detention, office, faction leaders' mood); no model is
 * consulted. A rebellion is a strike of disloyal citizens that the King can only end by changing those conditions.
 */
public final class Politics {
    public static final int DEFAULT_LOYALTY = 60;
    public static final int MAX_LOYALTY = 100;
    public static final int MAX_FACTIONS = 8;
    public static final int MAX_FACTION_MEMBERS = 64;
    public static final int MAX_AIM = 160;
    static final int HUNGER_PENALTY = 8;
    static final int HOMELESS_PENALTY = 4;
    static final int DETAINED_PENALTY = 6;
    static final int CONTENT_GAIN = 2;
    static final int OFFICE_GAIN = 2;
    static final int DISCONTENTED_LEADER = 30;
    static final int CONTENTED_LEADER = 70;
    static final int FACTION_PULL = 3;
    /** Rebels return to work only once loyalty is this far above the rebellion threshold. */
    static final int RECONCILE_MARGIN = 15;
    static final int MIN_REBELS = 2;

    public record Faction(String leader, List<String> members, String aim) {}

    /** What the kingdom can observe about one citizen today. */
    public record Condition(String uuid, int hungerDays, boolean homeless, boolean detained, boolean office) {}

    public record Change(String category, String summary) {}

    public Map<String, Faction> factions = new LinkedHashMap<>();
    private Map<String, Integer> loyalty = new HashMap<>();
    private List<String> rebels = new ArrayList<>();
    private int rebellionDays;
    private long lastDay = -1;

    public int loyalty(String uuid) {
        return loyalty.getOrDefault(uuid, DEFAULT_LOYALTY);
    }

    public boolean rebel(String uuid) {
        return rebels.contains(uuid);
    }

    public List<String> rebels() {
        return List.copyOf(rebels);
    }

    public int rebellionDays() {
        return rebellionDays;
    }

    /** Runs at most once per day; {@code citizens} is in recruitment order. Returns events for the King's record. */
    public List<Change> advance(long day, List<Condition> citizens, int rebelBelow, int sharePercent, boolean rebellionAllowed) {
        if (day <= lastDay) return List.of();
        lastDay = day;
        Map<String, Integer> before = new HashMap<>();
        for (Condition citizen : citizens) before.put(citizen.uuid(), loyalty(citizen.uuid()));
        Map<String, Integer> updated = new HashMap<>();
        for (Condition citizen : citizens) {
            int delta = 0;
            if (citizen.hungerDays() > 0) delta -= HUNGER_PENALTY * citizen.hungerDays();
            if (citizen.homeless()) delta -= HOMELESS_PENALTY;
            if (citizen.detained()) delta -= DETAINED_PENALTY;
            if (citizen.hungerDays() == 0 && !citizen.homeless() && !citizen.detained()) delta += CONTENT_GAIN;
            if (citizen.office()) delta += OFFICE_GAIN;
            delta += factionPull(citizen.uuid(), before);
            updated.put(citizen.uuid(), clamp(before.get(citizen.uuid()) + delta));
        }
        loyalty = updated;
        List<Change> changes = new ArrayList<>();
        if (!rebellionAllowed) {
            if (!rebels.isEmpty()) changes.add(new Change("rebellion_ended", "Rebellion ended: the server does not allow rebellions."));
            rebels = new ArrayList<>();
            rebellionDays = 0;
            return changes;
        }
        List<String> disloyal = citizens.stream().map(Condition::uuid).filter(uuid -> loyalty(uuid) < rebelBelow).toList();
        if (rebels.isEmpty()) {
            if (disloyal.size() >= MIN_REBELS && disloyal.size() * 100 >= sharePercent * citizens.size()) {
                rebels = new ArrayList<>(disloyal);
                rebellionDays = 1;
                changes.add(new Change("rebellion", disloyal.size() + " of " + citizens.size() + " citizens rebelled and stopped working"));
            }
            return changes;
        }
        List<String> continuing = new ArrayList<>();
        for (Condition citizen : citizens) {
            String uuid = citizen.uuid();
            boolean stays = rebels.contains(uuid) && loyalty(uuid) < rebelBelow + RECONCILE_MARGIN;
            if (stays || disloyal.contains(uuid)) continuing.add(uuid);
        }
        if (continuing.size() < MIN_REBELS) {
            rebels = new ArrayList<>();
            rebellionDays = 0;
            changes.add(new Change("rebellion_ended", "The rebels returned to work"));
        } else {
            rebels = continuing;
            rebellionDays++;
            changes.add(new Change("rebellion", rebels.size() + " of " + citizens.size() + " citizens still rebel (day " + rebellionDays + ")"));
        }
        return changes;
    }

    private int factionPull(String uuid, Map<String, Integer> before) {
        int pull = 0;
        for (Faction faction : factions.values()) {
            if (faction.leader() == null || faction.leader().equals(uuid) || !faction.members().contains(uuid)) continue;
            int leaderLoyalty = before.getOrDefault(faction.leader(), loyalty(faction.leader()));
            if (leaderLoyalty < DISCONTENTED_LEADER) pull -= FACTION_PULL;
            else if (leaderLoyalty > CONTENTED_LEADER) pull += 1;
        }
        return pull;
    }

    /**
     * Rebels who may challenge for the throne, best claim first: leaders of factions with the most rebel
     * members, then other rebels in recruitment order. Empty unless a majority rebels for {@code minDays}.
     */
    public List<String> challengers(List<String> citizens, int minDays) {
        if (rebels.isEmpty() || rebellionDays < minDays || rebels.size() * 2 <= citizens.size()) return List.of();
        List<String> ranked = new ArrayList<>();
        factions.values().stream()
            .filter(faction -> faction.leader() != null && rebels.contains(faction.leader()))
            .sorted((a, b) -> Long.compare(rebelCount(b), rebelCount(a)))
            .forEach(faction -> { if (!ranked.contains(faction.leader())) ranked.add(faction.leader()); });
        for (String uuid : citizens) if (rebels.contains(uuid) && !ranked.contains(uuid)) ranked.add(uuid);
        return ranked;
    }

    private long rebelCount(Faction faction) {
        return faction.members().stream().filter(rebels::contains).count();
    }

    /** After a successful challenge the rebellion is over and the new order starts from neutral loyalty. */
    public void settleChallenge() {
        rebels = new ArrayList<>();
        rebellionDays = 0;
        loyalty.clear();
    }

    public void forget(String uuid) {
        loyalty.remove(uuid);
        rebels.remove(uuid);
        for (var entry : factions.entrySet()) {
            Faction faction = entry.getValue();
            if (!faction.members().contains(uuid) && !uuid.equals(faction.leader())) continue;
            entry.setValue(new Faction(uuid.equals(faction.leader()) ? null : faction.leader(),
                faction.members().stream().filter(member -> !member.equals(uuid)).toList(), faction.aim()));
        }
    }

    public void setFaction(String name, Faction faction, Set<String> citizens) {
        if (!name.matches("[a-z0-9_-]{1,32}")) throw new IllegalArgumentException("Faction names are lowercase IDs");
        if (faction == null) { factions.remove(name); return; }
        if (faction.members().size() > MAX_FACTION_MEMBERS) throw new IllegalArgumentException("A faction has at most " + MAX_FACTION_MEMBERS + " members");
        for (String member : faction.members())
            if (!citizens.contains(member)) throw new IllegalArgumentException("Faction member " + member + " is not your citizen");
        if (faction.leader() != null && !faction.members().contains(faction.leader()))
            throw new IllegalArgumentException("Faction leader must be one of its members");
        if (!factions.containsKey(name) && factions.size() >= MAX_FACTIONS) throw new IllegalArgumentException("At most " + MAX_FACTIONS + " factions");
        factions.put(name, faction);
    }

    public String summary(List<String> citizens) {
        if (citizens.isEmpty()) return "";
        int total = 0, low = 0;
        for (String uuid : citizens) {
            total += loyalty(uuid);
            if (loyalty(uuid) < DISCONTENTED_LEADER) low++;
        }
        StringBuilder text = new StringBuilder("average loyalty ").append(total / citizens.size()).append(", ")
            .append(low).append(" discontented");
        if (!rebels.isEmpty()) text.append("; REBELLION day ").append(rebellionDays).append(", rebels ")
            .append(rebels.stream().map(uuid -> uuid + "=" + loyalty(uuid)).toList());
        factions.forEach((name, faction) -> text.append("; faction ").append(name).append(" leader ").append(faction.leader())
            .append(faction.leader() == null ? "" : " (loyalty " + loyalty(faction.leader()) + ")")
            .append(" members ").append(faction.members().size()).append(" aim ").append(faction.aim()));
        return text.toString();
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(MAX_LOYALTY, value));
    }
}
