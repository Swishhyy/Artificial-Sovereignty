package com.swishhyy.artificialsovereignty.governance;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Declarative local government. A policy is advice to citizens, not server privileges. */
public final class Government {
    public String name = "";
    public String constitution = "";
    public int radius = 32;
    public Map<String, String> laws = new LinkedHashMap<>();
    public Map<String, String> relationships = new LinkedHashMap<>();
    public Map<String, String> offices = new LinkedHashMap<>();
    public Map<String, Enforcement> enforcement = new LinkedHashMap<>();
    public int taxBread;
    public static final int MAX_SEVERITY = 5;
    public static final int MAX_FINE_BREAD = 64;
    public static final int MAX_WANTED_DAYS = 30;

    /** Severity 0 (absent in older saves) means 1. fineBread/wantedDays apply to the fine/wanted responses. */
    public record Enforcement(String event, String response, boolean membersExempt, int severity, int fineBread, int wantedDays) {
        public Enforcement(String event, String response, boolean membersExempt) {
            this(event, response, membersExempt, 1, 0, 0);
        }

        public int effectiveSeverity() {
            return Math.max(1, severity);
        }
    }
    public static final Set<String> EVENTS = Set.of("entry", "exit", "block_break", "harm", "sprint", "armed", "blocking");
    public static final Set<String> RESPONSES = Set.of("warn", "hostile", "report", "fine", "wanted");

    public void setEnforcement(String law, Enforcement rule) {
        if (!laws.containsKey(law) || rule == null || !EVENTS.contains(rule.event) || !RESPONSES.contains(rule.response))
            throw new IllegalArgumentException("Enforcement must reference an existing law and supported event/response");
        if (rule.severity < 0 || rule.severity > MAX_SEVERITY)
            throw new IllegalArgumentException("Enforcement severity must be 1-" + MAX_SEVERITY);
        if (rule.fineBread < 0 || rule.fineBread > MAX_FINE_BREAD || rule.response.equals("fine") && rule.fineBread == 0)
            throw new IllegalArgumentException("A fine response needs fineBread 1-" + MAX_FINE_BREAD);
        if (rule.wantedDays < 0 || rule.wantedDays > MAX_WANTED_DAYS || rule.response.equals("wanted") && rule.wantedDays == 0)
            throw new IllegalArgumentException("A wanted response needs wantedDays 1-" + MAX_WANTED_DAYS);
        enforcement.put(law, rule);
    }
    public static final Set<String> STANCES = Set.of("neutral", "peaceful", "allied", "hostile");

    public boolean hostileTo(String subject) {
        return "hostile".equals(relationships.get(subject));
    }

    /** Players may be addressed as "player:Name" (legacy) or "player:<uuid>"; the UUID entry wins. */
    public String playerStance(String name, String uuid) {
        String byUuid = relationships.get("player:" + uuid);
        return byUuid != null ? byUuid : relationships.getOrDefault("player:" + name, "neutral");
    }

    public boolean hostileToPlayer(String name, String uuid) {
        return "hostile".equals(playerStance(name, uuid));
    }

    public void setRelationship(String subject, String stance) {
        if (subject == null || subject.length() > 64 || !STANCES.contains(stance))
            throw new IllegalArgumentException("Invalid diplomatic relationship");
        if (relationships.size() >= 128 && !relationships.containsKey(subject))
            throw new IllegalArgumentException("Relationship limit");
        relationships.put(subject, stance);
    }

    public void setLaw(String id, String rule) {
        if (id == null || !id.matches("[a-zA-Z0-9_-]{1,40}") || rule == null || rule.length() > 300)
            throw new IllegalArgumentException("Invalid law");
        if (rule.isBlank()) { laws.remove(id); enforcement.remove(id); }
        else {
            if (laws.size() >= 32 && !laws.containsKey(id)) throw new IllegalArgumentException("Law limit");
            laws.put(id, rule);
        }
    }

    public static boolean contains(int centerX, int centerZ, int x, int z, int radius) {
        long dx = (long) x - centerX;
        long dz = (long) z - centerZ;
        return Math.abs(dx) <= radius && Math.abs(dz) <= radius;
    }
}
