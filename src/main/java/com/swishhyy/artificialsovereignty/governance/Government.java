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
    public record Enforcement(String event, String response, boolean membersExempt) {}
    public static final Set<String> EVENTS = Set.of("entry", "exit", "block_break", "harm", "sprint", "armed", "blocking");
    public static final Set<String> RESPONSES = Set.of("warn", "hostile", "report");

    public void setEnforcement(String law, Enforcement rule) {
        if (!laws.containsKey(law) || rule == null || !EVENTS.contains(rule.event) || !RESPONSES.contains(rule.response))
            throw new IllegalArgumentException("Enforcement must reference an existing law and supported event/response");
        enforcement.put(law, rule);
    }
    public static final Set<String> STANCES = Set.of("neutral", "peaceful", "allied", "hostile");

    public boolean hostileTo(String subject) {
        return "hostile".equals(relationships.get(subject));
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
