package com.swishhyy.artificialsovereignty.governance;

import java.util.LinkedHashMap;
import java.util.Map;

/** Cases awaiting the King's verdict, keyed by player UUID or "citizen:<uuid>". Oldest is dropped when full. */
public final class TrialDocket {
    public static final int MAX_CASES = 16;
    public static final int MAX_REASON = 120;

    public record Case(String name, long openedDay, String reason) {}

    private Map<String, Case> cases = new LinkedHashMap<>();

    public void open(String subject, String name, long day, String reason) {
        if (cases.containsKey(subject)) return;
        if (cases.size() >= MAX_CASES) cases.remove(cases.keySet().iterator().next());
        cases.put(subject, new Case(name, day, reason.length() > MAX_REASON ? reason.substring(0, MAX_REASON) : reason));
    }

    public Case close(String subject) {
        return cases.remove(subject);
    }

    public boolean pending(String subject) {
        return cases.containsKey(subject);
    }

    public String summary() {
        StringBuilder text = new StringBuilder();
        cases.forEach((subject, trial) -> text.append(trial.name()).append(' ')
            .append(subject.startsWith("citizen:") ? subject : "player:" + subject)
            .append(" since day ").append(trial.openedDay()).append(": ").append(trial.reason()).append(" | "));
        return text.toString();
    }
}
