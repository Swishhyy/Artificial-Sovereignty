package com.swishhyy.artificialsovereignty.memory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Summarize activity by simulation day without another model request or a journal scan. */
public final class Chronicle {
    private static final int DAYS = 14;
    private final List<Day> days = new ArrayList<>();

    private record Day(long number, Map<String, Integer> counts) {
        @Override public String toString() { return "day " + number + " " + counts; }
    }

    public void add(long day, String category) {
        if (days.isEmpty() || days.getLast().number() != day) {
            if (days.size() >= DAYS) days.removeFirst();
            days.add(new Day(day, new TreeMap<>()));
        }
        days.getLast().counts().merge(category, 1, Integer::sum);
    }

    public String recent(int budget) {
        StringBuilder summary = new StringBuilder();
        for (int i = days.size() - 1; i >= 0; i--) {
            String line = days.get(i) + "\n";
            if (summary.length() + line.length() > budget) break;
            summary.append(line);
        }
        return summary.toString();
    }
}
