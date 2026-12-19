package com.swishhyy.artificialsovereignty.simulation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Per-kingdom record of measured production rates, pending (estimated) transactions, recently settled
 * ones and the IDs already applied. Settling is idempotent: an ID is applied at most once.
 */
public final class SimulationLedger {
    public static final int MAX_PENDING = 64;
    static final int MAX_SETTLED = 16;
    static final int MAX_APPLIED_IDS = 512;
    private static final int RENDERED_PENDING = 8, RENDERED_SETTLED = 4;
    static final String BREAD = "minecraft:bread";

    public Map<String, ProductionRate> rates = new HashMap<>();
    public List<Transaction> pending = new ArrayList<>();
    public List<Transaction> settled = new ArrayList<>();
    public Set<String> applied = new LinkedHashSet<>();
    /** The last loaded look at the kingdom (game day, free valid beds, bread the King carried); -1 until taken. */
    public long surveyDay = -1;
    public int surveyFreeBeds;
    public int surveyKingBread;
    /** Recruitments the King ordered to be queued while its kingdom is unloaded. */
    public int standingRecruits;
    public long lastQueuedRecruitDay = -1;

    /** The template's rate, restarted when the template has been revised since it was measured. */
    public ProductionRate rate(String template, int revision) {
        ProductionRate rate = rates.get(template);
        if (rate == null || rate.revision != revision) {
            rate = new ProductionRate(revision);
            rates.put(template, rate);
        }
        return rate;
    }

    /** Forgets rates of templates that no longer exist. */
    public void retainRates(Collection<String> templates) {
        rates.keySet().retainAll(Set.copyOf(templates));
    }

    public boolean add(Transaction transaction) {
        if (pending.size() >= MAX_PENDING || applied.contains(transaction.id)) return false;
        pending.add(transaction);
        return true;
    }

    /** Records what the King's loaded surroundings showed, the only basis for offline recruitment. */
    public void survey(long day, int freeValidBeds, int kingBread) {
        surveyDay = day;
        surveyFreeBeds = Math.max(0, freeValidBeds);
        surveyKingBread = Math.max(0, kingBread);
    }

    /**
     * Queues at most one offline recruitment per game day while the King's standing order lasts, gated by
     * the free beds and bread of a survey at most {@code maxSurveyAgeDays} old. Returns null when nothing is queued.
     */
    public Transaction queueRecruitment(String id, long day, long tick, int recruitmentBread, int maxSurveyAgeDays, int populationRoom) {
        if (standingRecruits <= 0 || day <= lastQueuedRecruitDay || surveyDay < 0 || day - surveyDay > maxSurveyAgeDays) return null;
        int queued = pending(Transaction.Kind.RECRUITMENT).size();
        if (queued >= surveyFreeBeds || queued >= populationRoom || (long) recruitmentBread * (queued + 1) > surveyKingBread) return null;
        Transaction transaction = new Transaction(id, Transaction.Kind.RECRUITMENT, null, null, 0, tick, tick);
        transaction.costs.put(BREAD, (long) recruitmentBread);
        if (!add(transaction)) return null;
        standingRecruits--;
        lastQueuedRecruitDay = day;
        return transaction;
    }

    /** Rolls back pending production of citizens that are gone; their estimates can never be confirmed. */
    public void rollBackMissing(Set<String> citizens, long tick) {
        for (Transaction transaction : List.copyOf(pending))
            if (transaction.citizen != null && !citizens.contains(transaction.citizen))
                settle(transaction, Transaction.State.ROLLED_BACK, "citizen no longer in the kingdom", tick);
    }

    public List<Transaction> pendingFor(String citizen) {
        return pending.stream().filter(transaction -> citizen.equals(transaction.citizen)).toList();
    }

    public List<Transaction> pending(Transaction.Kind kind) {
        return pending.stream().filter(transaction -> transaction.kind == kind).toList();
    }

    /** The citizen's single pending production estimate, or null. */
    public Transaction production(String citizen) {
        return pending.stream().filter(transaction -> transaction.kind == Transaction.Kind.PRODUCTION && citizen.equals(transaction.citizen))
            .findFirst().orElse(null);
    }

    /** Adds the estimate, or replaces the same citizen's pending estimate in place when it carries the same ID. */
    public boolean accrue(Transaction estimate) {
        Transaction existing = production(estimate.citizen);
        if (existing == null) return add(estimate);
        if (!existing.id.equals(estimate.id)) return false;
        existing.items = estimate.items;
        existing.costs = estimate.costs;
        existing.toTick = estimate.toTick;
        return true;
    }

    public boolean wasApplied(String id) {
        return applied.contains(id);
    }

    /**
     * Moves a pending transaction to its final state. Returns false, changing nothing, when the ID was
     * already settled or is not pending, so a replayed settlement can never apply twice.
     */
    public boolean settle(Transaction transaction, Transaction.State outcome, String note, long tick) {
        if (outcome == Transaction.State.PENDING || applied.contains(transaction.id) || !pending.remove(transaction)) return false;
        applied.add(transaction.id);
        while (applied.size() > MAX_APPLIED_IDS) applied.remove(applied.iterator().next());
        transaction.state = outcome;
        transaction.note = note == null ? "" : note;
        transaction.settledTick = tick;
        settled.add(transaction);
        while (settled.size() > MAX_SETTLED) settled.removeFirst();
        return true;
    }

    /** Pending estimates and recent settlements for the King, always labelled as estimates. */
    public String render() {
        if (pending.isEmpty() && settled.isEmpty() && standingRecruits <= 0) return null;
        StringBuilder text = new StringBuilder();
        if (standingRecruits > 0) text.append("standing order: ").append(standingRecruits).append(" recruitments while unloaded; ");
        if (!pending.isEmpty()) {
            text.append("ESTIMATED, not in any inventory until the citizen or King loads again and the work site still exists: ");
            pending.stream().limit(RENDERED_PENDING).forEach(transaction -> text.append(transaction.describe()).append("; "));
            if (pending.size() > RENDERED_PENDING) text.append(pending.size() - RENDERED_PENDING).append(" more; ");
        }
        if (!settled.isEmpty()) {
            text.append("recent settlements: ");
            settled.subList(Math.max(0, settled.size() - RENDERED_SETTLED), settled.size())
                .forEach(transaction -> text.append(transaction.describe()).append("; "));
        }
        return text.toString();
    }

    public int size() {
        return pending.size() + settled.size() + rates.size();
    }
}
