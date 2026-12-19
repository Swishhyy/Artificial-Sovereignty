package com.swishhyy.artificialsovereignty.economy;

/**
 * A bilateral agreement between two Kings: the proposer provides {@code give}, the counterparty
 * provides {@code receive}; either side may be empty (tribute, gifts). Deliveries are physical
 * exchanges at the other King's inventory; a scheduled deal expects one delivery every {@code everyDays}.
 */
public final class Deal {
    public static final String PROPOSED = "proposed", ACCEPTED = "accepted", REJECTED = "rejected",
        CANCELLED = "cancelled", BROKEN = "broken", COMPLETED = "completed";

    public String proposer;
    public String counterparty;
    public String give;
    public int quantity;
    public String receive;
    public int price;
    public int times = 1;
    public int everyDays;
    public String status = PROPOSED;
    public long proposedDay;
    public long acceptedDay = -1;
    public long lastDeliveryDay = -1;
    public int deliveries;
    /** King whose cancellation ended an accepted deal early; null otherwise. */
    public String brokenBy;
    /** Missed scheduled deliveries already journaled as breaches. */
    public int missedReported;

    public boolean isParty(String king) {
        return king.equals(proposer) || king.equals(counterparty);
    }

    public String other(String king) {
        return king.equals(proposer) ? counterparty : proposer;
    }

    public boolean expired(long day, int proposalDays) {
        return PROPOSED.equals(status) && day - proposedDay > proposalDays;
    }

    public boolean closed() {
        return !PROPOSED.equals(status) && !ACCEPTED.equals(status);
    }

    /** Deliveries due by {@code day}: delivery k is due by acceptedDay + k * everyDays; all at once when unscheduled. */
    public int dueBy(long day) {
        if (!ACCEPTED.equals(status) && !COMPLETED.equals(status)) return 0;
        if (everyDays == 0) return times;
        return (int) Math.min(times, Math.max(0, (day - acceptedDay) / everyDays));
    }

    /** Scheduled deliveries whose due day has passed without delivery; 0 for unscheduled deals. */
    public int missed(long day) {
        return everyDays == 0 ? 0 : Math.max(0, dueBy(day) - deliveries);
    }

    /**
     * Deliveries newly overdue since the last call, journaled once each as treaty breaches.
     * A late delivery lowers the overdue count, so a later lapse is reported again.
     */
    public int newlyMissed(long day) {
        int overdue = ACCEPTED.equals(status) ? missed(day) : 0;
        int fresh = Math.max(0, overdue - missedReported);
        missedReported = overdue;
        return fresh;
    }

    /** True when another delivery may be made today: accepted, not finished, and not ahead of the current period. */
    public boolean deliverable(long day) {
        if (!ACCEPTED.equals(status) || deliveries >= times) return false;
        return everyDays == 0 || deliveries <= dueBy(day);
    }

    public void delivered(long day) {
        deliveries++;
        lastDeliveryDay = day;
        if (deliveries >= times) status = COMPLETED;
    }

    public String terms() {
        String proposerSide = give == null ? "nothing" : quantity + " " + give;
        String counterSide = receive == null ? "nothing" : price + " " + receive;
        return proposer + " gives " + proposerSide + ", " + counterparty + " gives " + counterSide
            + (times == 1 ? "" : ", " + times + " deliveries") + (everyDays == 0 ? "" : " every " + everyDays + " days");
    }

    public String summary(String reference, long day, int proposalDays) {
        StringBuilder text = new StringBuilder(reference).append(" [").append(expired(day, proposalDays) ? "expired" : status).append("] ")
            .append(terms());
        if (ACCEPTED.equals(status) || COMPLETED.equals(status)) text.append(", delivered ").append(deliveries).append('/').append(times);
        int missed = missed(day);
        if (missed > 0) text.append(", MISSED ").append(missed);
        if (brokenBy != null) text.append(", broken by ").append(brokenBy);
        return text.toString();
    }
}
