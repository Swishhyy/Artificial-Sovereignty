package com.swishhyy.artificialsovereignty.players;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A kingdom's dealings with individual players beyond the reputation ledger. Every part is bounded. */
public final class PlayerRelations {
    public static final int MAX_APPOINTMENTS = 32;
    public static final int MAX_ANNOUNCEMENTS = 8;
    public static final int MAX_ANNOUNCEMENT = 200;

    public ContractProgress contracts = new ContractProgress();
    public Petitions petitions = new Petitions();
    public Agreements agreements = new Agreements();
    public Conversations conversations = new Conversations();
    /** Player name to the office the King appointed them to. Offices grant no server privileges. */
    public Map<String, String> appointments = new LinkedHashMap<>();
    /** Public proclamations, newest last. */
    public List<String> announcements = new ArrayList<>();

    public void announce(long day, String text) {
        String line = "day " + day + ": " + text;
        announcements.add(line.length() > MAX_ANNOUNCEMENT ? line.substring(0, MAX_ANNOUNCEMENT) : line);
        while (announcements.size() > MAX_ANNOUNCEMENTS) announcements.removeFirst();
    }
}
