package com.swishhyy.artificialsovereignty.economy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * A kingdom's logistics and economy policy and records: material requests, transport routes, its
 * optional currency, wages, department budgets, embargoes, trade statistics and inter-King deals.
 * Minecraft-free; every item moved under these rules is a real stack moved by a citizen.
 */
public final class EconomyRecords {
    public static final int MAX_REQUESTS = 16;
    public static final int MAX_ROUTES = 8;
    public static final int MAX_EMBARGO = 32;
    public static final int MAX_DEALS = 12;
    /** Open plus finished deals kept with the proposer; the oldest finished ones are dropped beyond this. */
    public static final int MAX_STORED_DEALS = 24;

    /** The King's named unit of money, backed one-to-one by a physical item. */
    public record Currency(String name, String item) {}

    /** Daily pay for members of one department, owed from {@code sinceDay}. */
    public record Wage(String item, int count, long sinceDay) {}

    public Map<String, MaterialRequest> requests = new LinkedHashMap<>();
    /** Route name to ordered place names. */
    public Map<String, List<String>> routes = new LinkedHashMap<>();
    public Currency currency;
    public Map<String, Wage> wages = new LinkedHashMap<>();
    /** Citizen UUID to the last day its wages are paid through. */
    public Map<String, Long> wagesPaidThrough = new HashMap<>();
    /** Department to the last day a wage shortfall was journaled. */
    public Map<String, Long> wageShortfallDay = new HashMap<>();
    /** Department to item to the most its members may take from treasury storage per day. */
    public Map<String, Map<String, Integer>> budgets = new LinkedHashMap<>();
    public Map<String, Map<String, Integer>> budgetSpent = new HashMap<>();
    public long budgetDay = -1;
    /** Subjects ("king:id", "player:name" or "player:uuid") this kingdom refuses to trade with. */
    public List<String> embargo = new ArrayList<>();
    public TradeBook trades = new TradeBook();
    /** Deals this kingdom proposed, by deal ID; deals proposed to it live with the proposer. */
    public Map<String, Deal> deals = new LinkedHashMap<>();

    public boolean embargoes(String subject) {
        return embargo.contains(subject);
    }

    public boolean embargoesPlayer(String name, String uuid) {
        return embargoes("player:" + name) || embargoes("player:" + uuid);
    }

    /**
     * How many of an item a department member may still take from treasury storage today.
     * Unlimited until the King defines any budget; afterwards only budgeted departments and items may draw.
     */
    public int budgetRemaining(String department, String item, long day) {
        if (budgets.isEmpty()) return Integer.MAX_VALUE;
        Map<String, Integer> limits = department == null ? null : budgets.get(department);
        Integer limit = limits == null ? null : limits.get(item);
        if (limit == null) return 0;
        return Math.max(0, limit - spent(department, day).getOrDefault(item, 0));
    }

    public void spend(String department, String item, int count, long day) {
        if (budgets.isEmpty() || department == null) return;
        spent(department, day).merge(item, count, Integer::sum);
    }

    private Map<String, Integer> spent(String department, long day) {
        if (budgetDay != day) {
            budgetSpent.clear();
            budgetDay = day;
        }
        return budgetSpent.computeIfAbsent(department, ignored -> new TreeMap<>());
    }

    /** Whole days of unpaid wages, at most {@code maxDays}; zero without a wage for the department. */
    public int wageDaysOwed(String citizen, String department, long day, int maxDays) {
        Wage wage = department == null ? null : wages.get(department);
        if (wage == null) return 0;
        long paidThrough = Math.max(wage.sinceDay(), wagesPaidThrough.getOrDefault(citizen, wage.sinceDay()));
        return (int) Math.min(maxDays, Math.max(0, day - paidThrough));
    }

    /** Credits {@code days} of paid wages; days older than the backpay window are forgiven. */
    public void paidWages(String citizen, String department, long day, int days, int maxDays) {
        Wage wage = wages.get(department);
        if (wage == null) return;
        long paidThrough = Math.max(Math.max(wage.sinceDay(), wagesPaidThrough.getOrDefault(citizen, wage.sinceDay())), day - maxDays);
        wagesPaidThrough.put(citizen, paidThrough + days);
    }
}
