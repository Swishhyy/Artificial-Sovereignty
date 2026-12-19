package com.swishhyy.artificialsovereignty.governance;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Rewards the King has promised for defeating a player with a criminal record, keyed by the target's
 * UUID. A bounty is earned only by a verified player kill and paid only from the King's real inventory.
 */
public final class Bounties {
    public static final int MAX_BOUNTIES = 8;
    public static final int MAX_REWARD = 64;
    public static final int MAX_DAYS = 30;

    public static final class Bounty {
        public String targetName = "";
        public String item;
        public int count;
        public long postedDay;
        public long expiresDay;
        /** UUID and name of the player who earned it; null while open. */
        public String claimant;
        public String claimantName;
        public long earnedDay = -1;

        @Override public String toString() {
            return targetName + " reward " + count + " " + item + (claimant == null ? " open until day " + expiresDay
                : " earned by " + claimantName + " on day " + earnedDay + ", unpaid");
        }
    }

    private Map<String, Bounty> bounties = new LinkedHashMap<>();

    public void post(String targetUuid, String targetName, String item, int count, long day, int days) {
        if (count < 1 || count > MAX_REWARD) throw new IllegalArgumentException("Bounty reward count must be 1-" + MAX_REWARD);
        if (days < 1 || days > MAX_DAYS) throw new IllegalArgumentException("Bounty days must be 1-" + MAX_DAYS);
        if (bounties.size() >= MAX_BOUNTIES && !bounties.containsKey(targetUuid))
            throw new IllegalArgumentException("At most " + MAX_BOUNTIES + " bounties");
        Bounty bounty = new Bounty();
        bounty.targetName = targetName;
        bounty.item = item;
        bounty.count = count;
        bounty.postedDay = day;
        bounty.expiresDay = day + days;
        bounties.put(targetUuid, bounty);
    }

    public boolean cancel(String targetUuid) {
        return bounties.remove(targetUuid) != null;
    }

    public boolean has(String targetUuid) {
        return bounties.containsKey(targetUuid);
    }

    /** Credits an open bounty on the target to the killer; null when there was none to earn. */
    public Bounty earn(String targetUuid, String killerUuid, String killerName, long day) {
        Bounty bounty = bounties.get(targetUuid);
        if (bounty == null || bounty.claimant != null || bounty.expiresDay < day || targetUuid.equals(killerUuid)) return null;
        bounty.claimant = killerUuid;
        bounty.claimantName = killerName;
        bounty.earnedDay = day;
        return bounty;
    }

    /** Target UUIDs of bounties this player earned and has not been paid for. */
    public List<String> earnedBy(String claimantUuid) {
        List<String> targets = new ArrayList<>();
        for (var entry : bounties.entrySet()) if (claimantUuid.equals(entry.getValue().claimant)) targets.add(entry.getKey());
        return targets;
    }

    public java.util.Set<String> targets() {
        return java.util.Collections.unmodifiableSet(bounties.keySet());
    }

    public Bounty get(String targetUuid) {
        return bounties.get(targetUuid);
    }

    /** Closes a paid bounty. */
    public void settle(String targetUuid) {
        bounties.remove(targetUuid);
    }

    /** Removes open bounties past their day; earned ones stay until paid. Returns the removed targets' names. */
    public List<String> expire(long day) {
        List<String> expired = new ArrayList<>();
        bounties.entrySet().removeIf(entry -> {
            boolean due = entry.getValue().claimant == null && entry.getValue().expiresDay < day;
            if (due) expired.add(entry.getValue().targetName);
            return due;
        });
        return expired;
    }

    public String summary() {
        return bounties.isEmpty() ? "" : String.join(" | ", bounties.values().stream().map(Bounty::toString).toList());
    }
}
