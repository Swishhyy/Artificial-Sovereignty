package com.swishhyy.artificialsovereignty.management;

import com.swishhyy.artificialsovereignty.behavior.Blackboard;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * A King-defined group of citizens. Officers act only inside their own department, with the powers the
 * department grants its officers plus those of their role. Every field beyond members is optional.
 */
public final class Department {
    /** Closed set of delegated powers; each gates one part of manage_department and never grants server power. */
    public static final List<String> PERMISSIONS = List.of("assign_idle", "release_missing", "report", "assign_tasks",
        "distribute", "request_assistance", "respond_emergency");
    public static final int MAX_REQUESTS = 4;
    public static final int MAX_SHARED_VARIABLES = 32;

    public List<String> members = List.of();
    public List<String> officers = List.of();
    public List<String> permissions = List.of();
    public Integer workerQuota;
    public String defaultTemplate;
    public String lastReport;
    /** Role name to its powers and template; null when the King defined none. */
    public Map<String, Role> roles;
    /** Member UUID to its role name. */
    public Map<String, String> roleOf;
    /** Time-of-day staffing; the active shift's template replaces defaultTemplate. */
    public List<Shift> shifts;
    /** Item to the most members may withdraw from registered storage per game day. */
    public Map<String, Integer> budget;
    /** Withdrawals counted against the budget on {@link #withdrawnDay}. */
    public Map<String, Integer> withdrawn;
    public long withdrawnDay = -1;
    /** Template members switch to during an emergency; their previous assignment is restored afterwards. */
    public String emergencyTemplate;
    /** Department-level emergency declared by an officer (the kingdom-wide one is in {@link Management}). */
    public boolean emergency;
    /** Variables shared by members through set_var scope=department and ${dept.name}. */
    public Blackboard variables;
    /** Recent assistance requests other departments' officers sent here, newest last. */
    public List<String> requests;
    /** Server tick of this department's last assistance request; resets on restart. */
    public transient long lastRequestTick = NEVER;
    static final long NEVER = Long.MIN_VALUE;

    public record Role(List<String> permissions, String template) {}

    /** Active from {@code from} until {@code to} in day ticks (0-23999), wrapping past midnight when to < from. */
    public record Shift(int from, int to, String template) {
        public boolean covers(long dayTime) {
            return com.swishhyy.artificialsovereignty.behavior.ConditionCatalog.withinDayWindow(from, to, dayTime);
        }
    }

    /** Department permissions for its officers plus the permissions of the citizen's role. */
    public Set<String> powers(String citizen) {
        Set<String> powers = new LinkedHashSet<>();
        if (officers.contains(citizen)) powers.addAll(permissions);
        Role role = role(citizen);
        if (role != null && role.permissions() != null) powers.addAll(role.permissions());
        return powers;
    }

    public Role role(String citizen) {
        String name = roleOf == null ? null : roleOf.get(citizen);
        return name == null || roles == null ? null : roles.get(name);
    }

    /** The template idle members are staffed with now: the active shift's, else the default. */
    public String staffingTemplate(long dayTime) {
        if (shifts != null) for (Shift shift : shifts) if (shift.covers(dayTime)) return shift.template();
        return defaultTemplate;
    }

    public Blackboard variables() {
        if (variables == null) variables = new Blackboard();
        return variables;
    }

    /** Remaining daily allowance of an item, or Integer.MAX_VALUE when the budget does not limit it. */
    public int allowance(String item, long day) {
        Integer limit = budget == null ? null : budget.get(item);
        if (limit == null) return Integer.MAX_VALUE;
        int used = withdrawnDay == day && withdrawn != null ? withdrawn.getOrDefault(item, 0) : 0;
        return Math.max(0, limit - used);
    }

    public void recordWithdrawal(String item, int count, long day) {
        if (budget == null || !budget.containsKey(item)) return;
        if (withdrawnDay != day || withdrawn == null) {
            withdrawn = new TreeMap<>();
            withdrawnDay = day;
        }
        withdrawn.merge(item, count, Integer::sum);
    }

    /** Budget use today as item=used/limit, or empty when there is no budget. */
    public String budgetUse(long day) {
        if (budget == null || budget.isEmpty()) return "";
        Map<String, String> use = new TreeMap<>();
        budget.forEach((item, limit) -> use.put(item, (limit - allowance(item, day)) + "/" + limit));
        return use.toString();
    }

    public void addRequest(String text) {
        if (requests == null) requests = new ArrayList<>();
        requests.add(text);
        while (requests.size() > MAX_REQUESTS) requests.removeFirst();
    }
}
