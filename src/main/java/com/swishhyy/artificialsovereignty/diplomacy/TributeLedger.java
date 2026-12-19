package com.swishhyy.artificialsovereignty.diplomacy;

/**
 * Payments of one recurring treaty obligation. Period 0 starts the day the treaty became active;
 * each period lasts {@code everyDays}. A payment covers the current period; a period that ends
 * unpaid counts as missed once.
 */
public final class TributeLedger {
    public long paidPeriod = -1;
    public long settledPeriod = -1;
    public int paid;
    public int missed;

    public static long period(long activeSince, long day, int everyDays) {
        return Math.max(0, day - activeSince) / everyDays;
    }

    public boolean payable(long period) {
        return paidPeriod < period;
    }

    public void pay(long period) {
        if (!payable(period)) throw new IllegalArgumentException("Period " + period + " is already paid");
        paidPeriod = period;
        paid++;
    }

    /** Counts periods before {@code currentPeriod} that ended unpaid since the last call; returns how many were newly missed. */
    public int settle(long currentPeriod) {
        int newlyMissed = 0;
        for (long period = settledPeriod + 1; period < currentPeriod; period++) if (period > paidPeriod) newlyMissed++;
        settledPeriod = Math.max(settledPeriod, currentPeriod - 1);
        missed += newlyMissed;
        return newlyMissed;
    }

    @Override public String toString() {
        return "paid " + paid + ", missed " + missed;
    }
}
