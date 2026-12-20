package com.swishhyy.artificialsovereignty.governance;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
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
    /** Structured policy the King declared; all optional and empty in older saves. */
    public Polity polity = new Polity();
    /** Revision history and expiry of each law; repealed laws keep their last record. */
    public Map<String, LawRecord> lawRecords = new LinkedHashMap<>();
    public static final int MAX_SEVERITY = 5;
    public static final int MAX_FINE_BREAD = 64;
    public static final int MAX_WANTED_DAYS = 30;
    public static final int MAX_EXILE_DAYS = 30;
    public static final int MAX_DETAIN_DAYS = 7;
    public static final int MAX_WARNINGS = 5;
    public static final int MAX_REPEAT_AFTER = 20;
    public static final int MAX_ZONE_RADIUS = 64;
    public static final int DEFAULT_ZONE_RADIUS = 8;
    public static final int MAX_RESTITUTION = 64;
    public static final int MAX_EXTRA_RESPONSES = 3;
    public static final int MAX_LAW_RECORDS = 48;

    /**
     * Severity 0 (absent in older saves) means 1. fineBread/wantedDays apply to the fine/wanted responses.
     * The remaining components are optional structure: {@code item} parameterises carrying/wearing,
     * {@code zone}/{@code zoneRadius} limit jurisdiction to a named place, {@code exceptions} exempt groups,
     * the first {@code warnings} offenses only warn, {@code repeatAfter} offenses add {@code repeatResponse},
     * {@code also} lists further responses, and {@code authority} names the office that enforces it.
     */
    public record Enforcement(String event, String response, boolean membersExempt, int severity, int fineBread, int wantedDays,
                              String item, String zone, int zoneRadius, List<String> exceptions, int warnings,
                              int repeatAfter, String repeatResponse, List<String> also, String authority,
                              String restitutionItem, int restitutionCount, int exileDays, int detainDays) {
        public Enforcement(String event, String response, boolean membersExempt) {
            this(event, response, membersExempt, 1, 0, 0);
        }

        public Enforcement(String event, String response, boolean membersExempt, int severity, int fineBread, int wantedDays) {
            this(event, response, membersExempt, severity, fineBread, wantedDays, null, null, 0, null, 0, 0, null, null, null, null, 0, 0, 0);
        }

        public int effectiveSeverity() {
            return Math.max(1, severity);
        }

        public int effectiveZoneRadius() {
            return zoneRadius <= 0 ? DEFAULT_ZONE_RADIUS : zoneRadius;
        }

        /** The response first, then {@code also}; null-safe for older saves. */
        public List<String> responses() {
            List<String> all = new ArrayList<>();
            all.add(response);
            if (also != null) all.addAll(also);
            return all;
        }

        /**
         * Responses to an offender's offense against this law, given how many earlier offenses against it are on
         * record: the first {@code warnings} offenses only warn; from the {@code repeatAfter}-th on the repeat response is added.
         */
        public List<String> responsesFor(int priorOffenses) {
            int offense = priorOffenses + 1;
            if (offense <= warnings) return List.of("warn");
            List<String> all = responses();
            if (repeatAfter > 0 && offense >= repeatAfter && !all.contains(repeatResponse)) all.add(repeatResponse);
            return all;
        }

        /** Whether an offender in this standing falls under one of the rule's exceptions. */
        public boolean exempts(String membership, String stance, boolean officeholder) {
            for (String group : exemptGroups()) {
                boolean match = switch (group) {
                    case "members" -> "member".equals(membership);
                    case "invited" -> "invited".equals(membership);
                    case "allies" -> "allied".equals(stance);
                    case "peaceful" -> "peaceful".equals(stance);
                    case "officeholders" -> officeholder;
                    default -> false;
                };
                if (match) return true;
            }
            return false;
        }

        /** Only the parts that are set, for law listings shown to players, operators and the King. */
        @Override public String toString() {
            StringBuilder text = new StringBuilder(event).append(" -> ").append(String.join("+", responses()));
            if (!exemptGroups().isEmpty()) text.append(", except ").append(exemptGroups());
            if (item != null) text.append(", item ").append(item);
            if (zone != null) text.append(", in ").append(zone).append(" radius ").append(effectiveZoneRadius());
            if (warnings > 0) text.append(", ").append(warnings).append(" warnings first");
            if (repeatAfter > 0) text.append(", ").append(repeatResponse).append(" from offense ").append(repeatAfter);
            if (fineBread > 0) text.append(", fine ").append(fineBread).append(" bread");
            if (wantedDays > 0) text.append(", wanted ").append(wantedDays).append(" days");
            if (exileDays > 0) text.append(", exile ").append(exileDays).append(" days");
            if (detainDays > 0) text.append(", detention ").append(detainDays).append(" days");
            if (restitutionItem != null) text.append(", restitution ").append(restitutionCount).append(' ').append(restitutionItem);
            if (severity > 1) text.append(", severity ").append(severity);
            if (authority != null) text.append(", enforced by ").append(authority);
            return text.toString();
        }

        public List<String> exemptGroups() {
            List<String> groups = new ArrayList<>(exceptions == null ? List.of() : exceptions);
            if (membersExempt && !groups.contains("members")) groups.add("members");
            return groups;
        }
    }

    public static final Set<String> EVENTS = Set.of("entry", "exit", "block_break", "harm", "sprint", "armed", "blocking",
        "block_place", "container_open", "item_taken", "carrying", "wearing", "zone_entry", "unauthorized_trade", "curfew",
        "harm_king", "harm_citizen", "trespass", "exile_violation", "escape", "tax_arrears");
    public static final Set<String> RESPONSES = Set.of("warn", "hostile", "report", "fine", "wanted", "restitution", "exile", "detain", "trial");
    public static final Set<String> EXCEPTIONS = Set.of("members", "invited", "allies", "officeholders", "peaceful");
    private static final Set<String> ITEM_EVENTS = Set.of("carrying", "wearing");

    public void setEnforcement(String law, Enforcement rule) {
        if (!laws.containsKey(law) || rule == null || !EVENTS.contains(rule.event) || !RESPONSES.contains(rule.response))
            throw new IllegalArgumentException("Enforcement must reference an existing law and supported event/response");
        if (rule.severity < 0 || rule.severity > MAX_SEVERITY)
            throw new IllegalArgumentException("Enforcement severity must be 1-" + MAX_SEVERITY);
        List<String> responses = rule.responses();
        if (rule.also != null && rule.also.size() > MAX_EXTRA_RESPONSES)
            throw new IllegalArgumentException("Enforcement 'also' takes at most " + MAX_EXTRA_RESPONSES + " responses");
        if (rule.repeatResponse != null) responses.add(rule.repeatResponse);
        for (String response : responses)
            if (!RESPONSES.contains(response)) throw new IllegalArgumentException("Unknown enforcement response " + response + "; use " + RESPONSES);
        if (rule.fineBread < 0 || rule.fineBread > MAX_FINE_BREAD || responses.contains("fine") && rule.fineBread == 0)
            throw new IllegalArgumentException("A fine response needs fineBread 1-" + MAX_FINE_BREAD);
        if (rule.wantedDays < 0 || rule.wantedDays > MAX_WANTED_DAYS || responses.contains("wanted") && rule.wantedDays == 0)
            throw new IllegalArgumentException("A wanted response needs wantedDays 1-" + MAX_WANTED_DAYS);
        if (rule.exileDays < 0 || rule.exileDays > MAX_EXILE_DAYS || responses.contains("exile") && rule.exileDays == 0)
            throw new IllegalArgumentException("An exile response needs exileDays 1-" + MAX_EXILE_DAYS);
        if (rule.detainDays < 0 || rule.detainDays > MAX_DETAIN_DAYS || responses.contains("detain") && rule.detainDays == 0)
            throw new IllegalArgumentException("A detain response needs detainDays 1-" + MAX_DETAIN_DAYS);
        if (responses.contains("restitution") && (rule.restitutionItem == null || !Polity.itemId(rule.restitutionItem)
            || rule.restitutionCount < 1 || rule.restitutionCount > MAX_RESTITUTION))
            throw new IllegalArgumentException("A restitution response needs restitutionItem (item ID) and restitutionCount 1-" + MAX_RESTITUTION);
        if (ITEM_EVENTS.contains(rule.event) && (rule.item == null || !Polity.itemId(rule.item)))
            throw new IllegalArgumentException("Event " + rule.event + " needs \"item\": an item ID such as minecraft:tnt");
        if (rule.event.equals("zone_entry") && rule.zone == null)
            throw new IllegalArgumentException("Event zone_entry needs \"zone\": a named place");
        if (rule.zone != null && !rule.zone.matches("[a-z0-9_-]{1,32}"))
            throw new IllegalArgumentException("Enforcement zone must be a place name");
        if (rule.zoneRadius < 0 || rule.zoneRadius > MAX_ZONE_RADIUS)
            throw new IllegalArgumentException("zoneRadius must be 1-" + MAX_ZONE_RADIUS);
        if (rule.exceptions != null && !EXCEPTIONS.containsAll(rule.exceptions))
            throw new IllegalArgumentException("Enforcement exceptions must be among " + EXCEPTIONS);
        if (rule.warnings < 0 || rule.warnings > MAX_WARNINGS)
            throw new IllegalArgumentException("warnings must be 0-" + MAX_WARNINGS);
        if (rule.repeatAfter < 0 || rule.repeatAfter > MAX_REPEAT_AFTER || (rule.repeatAfter > 0) != (rule.repeatResponse != null))
            throw new IllegalArgumentException("repeatAfter (2-" + MAX_REPEAT_AFTER + ") and repeatResponse go together");
        if (rule.repeatAfter == 1) throw new IllegalArgumentException("repeatAfter must be at least 2; use 'also' for first offenses");
        if (rule.authority != null && !offices.containsKey(rule.authority))
            throw new IllegalArgumentException("Enforcement authority " + rule.authority + " is not an office");
        enforcement.put(law, rule);
    }
    /** "wary" carries no mechanics beyond neutral; it lets a King record distrust without hostility. */
    public static final Set<String> STANCES = Set.of("neutral", "wary", "peaceful", "allied", "hostile");
    public static final int MAX_RELATIONSHIPS = 128;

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
        if (relationships.size() >= MAX_RELATIONSHIPS && !relationships.containsKey(subject))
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

    /** Sets or repeals a law and records the revision on {@code day}. Unchanged text is not a revision. */
    public void setLaw(String id, String rule, long day) {
        String previous = laws.get(id);
        if (rule != null && rule.equals(previous)) return;
        setLaw(id, rule);
        if (previous == null && rule.isBlank()) return; // repealing a law that never existed
        if (lawRecords == null) lawRecords = new LinkedHashMap<>();
        LawRecord record = lawRecords.computeIfAbsent(id, ignored -> new LawRecord());
        record.revise(previous, rule.isBlank(), day);
        if (lawRecords.size() > MAX_LAW_RECORDS) LawRecord.evictOldestRepealed(lawRecords);
    }

    /** Repeals every law whose expiry day has passed; returns the repealed IDs. */
    public List<String> expireLaws(long day) {
        List<String> expired = new ArrayList<>();
        if (lawRecords == null) return expired;
        for (var entry : lawRecords.entrySet())
            if (laws.containsKey(entry.getKey()) && entry.getValue().expired(day)) expired.add(entry.getKey());
        for (String id : expired) setLaw(id, "", day);
        return expired;
    }

    /**
     * The King's view of its own government: core fields as JSON with each enforcement rule in its compact
     * form. Polity and law history are reported in the civic affairs observation instead.
     */
    public String observation() {
        var gson = new com.google.gson.Gson();
        var view = new com.google.gson.JsonObject();
        view.addProperty("name", name);
        view.addProperty("constitution", constitution);
        view.addProperty("radius", radius);
        view.add("laws", gson.toJsonTree(laws));
        view.add("relationships", gson.toJsonTree(relationships));
        view.add("offices", gson.toJsonTree(offices));
        var rules = new com.google.gson.JsonObject();
        enforcement.forEach((law, rule) -> rules.addProperty(law, rule.toString()));
        view.add("enforcement", rules);
        view.addProperty("taxBread", taxBread);
        return view.toString();
    }

    public Polity polity() {
        if (polity == null) polity = new Polity();
        return polity;
    }

    public static boolean contains(int centerX, int centerZ, int x, int z, int radius) {
        long dx = (long) x - centerX;
        long dz = (long) z - centerZ;
        return Math.abs(dx) <= radius && Math.abs(dz) <= radius;
    }
}
