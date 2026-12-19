package com.swishhyy.artificialsovereignty.governance;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One kingdom's bounded treaty records and diplomatic history. */
public final class TreatyBook {
    public static final int MAX_TREATIES = 32;
    public static final int MAX_HISTORY = 24;
    public static final int MAX_OPEN_PROPOSALS_PER_PAIR = 3;
    public static final int PROPOSAL_DAYS = 7;

    private Map<String, Treaty> treaties = new LinkedHashMap<>();
    private List<String> history = new ArrayList<>();
    private long lastExpiryDay = -1;

    public Treaty get(String key) {
        return treaties.get(key);
    }

    /** Treaties currently in force. */
    public List<Treaty> active() {
        return treaties.values().stream().filter(treaty -> treaty.status == Treaty.Status.ACTIVE).toList();
    }

    public List<String> history() {
        return List.copyOf(history);
    }

    public TreatyBook copy() {
        TreatyBook copy = new TreatyBook();
        treaties.forEach((key, treaty) -> copy.treaties.put(key, treaty.copy()));
        copy.history.addAll(history);
        copy.lastExpiryDay = lastExpiryDay;
        return copy;
    }

    /** Records a new proposal, replacing an ended treaty with the same key. Throws when the book cannot hold it. */
    public void add(Treaty treaty) {
        Treaty existing = treaties.get(treaty.key());
        if (existing != null && existing.live()) throw new IllegalArgumentException("Treaty " + treaty.key() + " is already open");
        long open = treaties.values().stream().filter(t -> t.status == Treaty.Status.PROPOSED
            && t.proposer.equals(treaty.proposer) && t.partner.equals(treaty.partner)).count();
        if (open >= MAX_OPEN_PROPOSALS_PER_PAIR)
            throw new IllegalArgumentException(treaty.proposer + " already has " + open + " unanswered proposals to " + treaty.partner);
        treaties.remove(treaty.key());
        if (treaties.size() >= MAX_TREATIES && !dropOldestEnded())
            throw new IllegalArgumentException("Treaty records of " + treaty.partner + " or " + treaty.proposer + " are full of open treaties");
        treaties.put(treaty.key(), treaty);
    }

    /** Copies the other party's view of a treaty after a transition, if this book can hold it. */
    public void mirror(Treaty treaty) {
        if (!treaties.containsKey(treaty.key()) && treaties.size() >= MAX_TREATIES && !dropOldestEnded()) return;
        treaties.put(treaty.key(), treaty.copy());
    }

    public void note(long day, String text) {
        if (history.size() >= MAX_HISTORY) history.removeFirst();
        history.add("day " + day + ": " + text);
    }

    /** Runs at most once per day. Returns the treaties this sweep ended. */
    public List<Treaty> expire(long day) {
        if (day == lastExpiryDay) return List.of();
        lastExpiryDay = day;
        List<Treaty> ended = new ArrayList<>();
        for (Treaty treaty : treaties.values()) {
            if (!treaty.expireIfDue(day, PROPOSAL_DAYS)) continue;
            ended.add(treaty);
            note(day, "treaty " + treaty.key() + " expired");
        }
        return ended;
    }

    private boolean dropOldestEnded() {
        for (var iterator = treaties.values().iterator(); iterator.hasNext(); ) {
            if (iterator.next().live()) continue;
            iterator.remove();
            return true;
        }
        return false;
    }

    public String summary(int historyLines) {
        StringBuilder text = new StringBuilder();
        for (Treaty treaty : treaties.values()) if (treaty.live()) text.append(treaty).append(" | ");
        if (!history.isEmpty())
            text.append("history: ").append(history.subList(Math.max(0, history.size() - historyLines), history.size())).append(" | ");
        for (Treaty treaty : treaties.values()) if (!treaty.live()) text.append(treaty).append(" | ");
        return text.toString();
    }
}
