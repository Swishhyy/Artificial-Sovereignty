package com.swishhyy.artificialsovereignty.economy;

/**
 * Day arithmetic of citizen food upkeep, reconciled when a loaded citizen is stepped. At most
 * {@link #MAX_CHARGED_DAYS} unpaid days are charged at once; debt older than that is forgiven rather than
 * collected over the next steps. A citizen dies after {@link #STARVATION_DAYS} unpaid days in a row. Minecraft-free.
 */
public final class UpkeepReckoning {
    public static final int MAX_CHARGED_DAYS = 7;
    public static final int STARVATION_DAYS = 3;

    private UpkeepReckoning() {}

    /** Days of upkeep to charge now; after charging, the citizen's last upkeep day becomes {@code today}. */
    public static long chargedDays(long lastUpkeepDay, long today) {
        return Math.min(MAX_CHARGED_DAYS, Math.max(0, today - lastUpkeepDay));
    }

    /** Consecutive unpaid days after one day's upkeep was paid or not. */
    public static int hungerAfter(int hungerDays, boolean paid) {
        return paid ? 0 : hungerDays + 1;
    }

    public static boolean starved(int hungerDays) {
        return hungerDays >= STARVATION_DAYS;
    }
}
