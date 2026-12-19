package com.swishhyy.artificialsovereignty.players;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Each player's bounded exchange with one kingdom: what they said to the King, the King's replies,
 * citizen dialogue, petition answers and warnings, keyed by player UUID. Least recently active
 * players are forgotten first.
 */
public final class Conversations {
    public static final int MAX_PLAYERS = 64;
    public static final int MAX_LINES = 16;
    public static final int MAX_WARNINGS = 8;
    public static final int MAX_LINE = 200;

    public static final class Log {
        public String name = "";
        public long lastDay;
        public List<String> lines = new ArrayList<>();
        public List<String> warnings = new ArrayList<>();
    }

    private Map<String, Log> logs = new LinkedHashMap<>();

    public void add(String uuid, String name, long day, String speaker, String text) {
        append(log(uuid, name, day).lines, "d" + day + " " + speaker + ": " + text, MAX_LINES);
    }

    public void warn(String uuid, String name, long day, String text) {
        Log log = log(uuid, name, day);
        append(log.warnings, "d" + day + " " + text, MAX_WARNINGS);
        append(log.lines, "d" + day + " warning: " + text, MAX_LINES);
    }

    public Log of(String uuid) {
        return logs.get(uuid);
    }

    /** UUID of the most recently active known player with this name, or null. */
    public String uuidOf(String name) {
        return logs.entrySet().stream().filter(entry -> entry.getValue().name.equalsIgnoreCase(name))
            .max(Comparator.comparingLong(entry -> entry.getValue().lastDay)).map(Map.Entry::getKey).orElse(null);
    }

    private Log log(String uuid, String name, long day) {
        Log log = logs.get(uuid);
        if (log == null) {
            if (logs.size() >= MAX_PLAYERS)
                logs.entrySet().stream().min(Comparator.comparingLong(entry -> entry.getValue().lastDay))
                    .map(Map.Entry::getKey).ifPresent(logs::remove);
            log = new Log();
            logs.put(uuid, log);
        }
        log.name = name;
        log.lastDay = Math.max(log.lastDay, day);
        return log;
    }

    private static void append(List<String> lines, String line, int max) {
        lines.add(line.length() > MAX_LINE ? line.substring(0, MAX_LINE) : line);
        while (lines.size() > max) lines.removeFirst();
    }
}
