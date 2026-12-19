package com.swishhyy.artificialsovereignty.governance;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pending membership applications and the UUID each member name belongs to. Membership itself stays
 * keyed by name in the kingdom state for compatibility; the binding lets a renamed member keep it.
 */
public final class Citizenship {
    public static final int MAX_APPLICATIONS = 16;
    public static final int MAX_BINDINGS = 128;

    public record Application(String name, long day) {}

    private Map<String, Application> applications = new LinkedHashMap<>();
    /** Player UUID to the name its membership entry is stored under. */
    private Map<String, String> memberNames = new LinkedHashMap<>();

    /** Returns false when the queue is full of other applicants. */
    public boolean apply(String uuid, String name, long day) {
        if (!applications.containsKey(uuid) && applications.size() >= MAX_APPLICATIONS) return false;
        applications.put(uuid, new Application(name, day));
        return true;
    }

    public Application application(String uuid) {
        return applications.get(uuid);
    }

    public Application withdraw(String uuid) {
        return applications.remove(uuid);
    }

    /** UUID of an applicant by UUID, "player:UUID" or exact name; null when none. */
    public String applicant(String subject) {
        String key = subject.startsWith("player:") ? subject.substring(7) : subject;
        if (applications.containsKey(key)) return key;
        return applications.entrySet().stream().filter(entry -> entry.getValue().name().equalsIgnoreCase(key))
            .map(Map.Entry::getKey).findFirst().orElse(null);
    }

    /** Drops applications the King already answered through the membership field (member or denied). */
    public void retainUndecided(Map<String, String> members) {
        applications.values().removeIf(application -> {
            String status = members.get(application.name());
            return "member".equals(status) || "denied".equals(status);
        });
    }

    public void bind(String uuid, String name) {
        if (!memberNames.containsKey(uuid) && memberNames.size() >= MAX_BINDINGS) memberNames.remove(memberNames.keySet().iterator().next());
        memberNames.put(uuid, name);
    }

    /**
     * Moves a renamed player's membership entry to its current name and returns the old name, or null when
     * nothing moved. The caller moves anything else keyed by the old name.
     */
    public String followRename(Map<String, String> members, String uuid, String currentName) {
        String bound = memberNames.get(uuid);
        if (bound == null || bound.equals(currentName) || !members.containsKey(bound) || members.containsKey(currentName)) return null;
        members.put(currentName, members.remove(bound));
        memberNames.put(uuid, currentName);
        return bound;
    }

    public String summary() {
        StringBuilder text = new StringBuilder();
        applications.forEach((uuid, application) -> text.append(application.name()).append(" player:").append(uuid)
            .append(" applied day ").append(application.day()).append(" | "));
        return text.toString();
    }
}
