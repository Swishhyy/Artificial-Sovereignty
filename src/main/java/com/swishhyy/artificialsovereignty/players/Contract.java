package com.swishhyy.artificialsovereignty.players;

import java.util.Map;

/**
 * A King's public request: a player who brings {@code deliver} in person receives {@code reward}
 * from the King's own inventory. The reward is never set aside; it is paid only if the King holds
 * it at completion. {@code expiresDay} and {@code maxCompletions} are optional (null).
 */
public record Contract(String id, String description, Map<String, Integer> deliver, Map<String, Integer> reward,
                       Long expiresDay, Integer maxCompletions, int completions, long postedDay) {
    public Exchange exchange() {
        return new Exchange(deliver, reward);
    }

    /** Open until the start of its expiry day. */
    public boolean open(long day) {
        return expiresDay == null || day < expiresDay;
    }

    public boolean exhausted() {
        return maxCompletions != null && completions >= maxCompletions;
    }

    Contract completedOnce() {
        return new Contract(id, description, deliver, reward, expiresDay, maxCompletions, completions + 1, postedDay);
    }

    @Override public String toString() {
        return id + ": deliver " + deliver + " for " + reward + " (" + description + "); completed " + completions
            + (maxCompletions == null ? "" : "/" + maxCompletions) + (expiresDay == null ? "" : ", until day " + expiresDay);
    }
}
