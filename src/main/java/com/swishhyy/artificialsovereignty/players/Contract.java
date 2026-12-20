package com.swishhyy.artificialsovereignty.players;

import java.util.Map;

/**
 * A King's public request. For a delivery a player who brings {@code deliver} in person receives
 * {@code reward}; for other kinds (see {@link ContractKind}) the player accepts first and claims the
 * reward in person once the server has verified the work. The reward is never set aside; it is paid
 * only if the King holds it at completion. {@code expiresDay}, {@code maxCompletions}, {@code kind}
 * (null = deliver, as in older saves), {@code target}, {@code amount} and {@code radius} are optional.
 */
public record Contract(String id, String description, Map<String, Integer> deliver, Map<String, Integer> reward,
                       Long expiresDay, Integer maxCompletions, int completions, long postedDay,
                       String kind, String target, Integer amount, Integer radius) {
    /** A delivery contract, the only kind that existed before contract kinds. */
    public Contract(String id, String description, Map<String, Integer> deliver, Map<String, Integer> reward,
                    Long expiresDay, Integer maxCompletions, int completions, long postedDay) {
        this(id, description, deliver, reward, expiresDay, maxCompletions, completions, postedDay, null, null, null, null);
    }

    public ContractKind type() {
        return kind == null ? ContractKind.DELIVER : ContractKind.parse(kind);
    }

    /** Progress units a player needs before claiming the reward once. */
    public int required() {
        return type().required(amount);
    }

    public Exchange exchange() {
        return new Exchange(deliver == null ? Map.of() : deliver, reward);
    }

    /** Open until the start of its expiry day. */
    public boolean open(long day) {
        return expiresDay == null || day < expiresDay;
    }

    public boolean exhausted() {
        return maxCompletions != null && completions >= maxCompletions;
    }

    Contract completedOnce() {
        return new Contract(id, description, deliver, reward, expiresDay, maxCompletions, completions + 1, postedDay, kind, target, amount, radius);
    }

    Contract posted(long day) {
        return new Contract(id, description, deliver, reward, expiresDay, maxCompletions, 0, day, kind, target, amount, radius);
    }

    /** What the player must do, in words. */
    public String task() {
        ContractKind type = type();
        return switch (type) {
            case DELIVER -> "deliver " + deliver;
            case SERVE -> "serve " + amount + " min " + ("claim".equals(target) ? "inside the claim" : "within " + type.radius(radius) + " of " + target);
            case ESCORT -> "stay " + amount + " min within " + type.radius(radius) + " of citizen " + target;
            case EXPLORE -> "reach within " + type.radius(radius) + " of " + target;
            case BOUNTY -> "kill " + required() + " " + target;
            case BUILD -> "help build project " + target + " (1 min at the site) until it is complete";
        };
    }

    @Override public String toString() {
        return id + " [" + type().id() + "]: " + task() + " for " + reward + " (" + description + "); completed " + completions
            + (maxCompletions == null ? "" : "/" + maxCompletions) + (expiresDay == null ? "" : ", until day " + expiresDay);
    }
}
