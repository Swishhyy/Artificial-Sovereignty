package com.swishhyy.artificialsovereignty.world.settlement;

import com.swishhyy.artificialsovereignty.config.SettingsFile;

import java.nio.file.Path;
import java.util.Map;

/**
 * Server-owned goals in config/artificial-sovereignty/goals.json, told to each King on every review.
 * The King still decides how to pursue it. A blank goal tells the King nothing, leaving it to choose its own.
 *
 * @param goal    the goal for every King without its own entry
 * @param perKing goals for particular Kings, by King id; a blank entry gives that King no goal
 */
public record GoalSettings(String goal, Map<String, String> perKing) implements SettingsFile.Validated {
    public static final String FILE_NAME = "gameplay/goals.json";
    public static final String DEFAULT_GOAL = "Grow your kingdom to as many citizens as you can feed and house.";
    static final int MAX_GOAL_CHARS = 300;

    // shortcut: one process-wide value set by the game on load/reload, like the other subsystem settings.
    private static volatile GoalSettings active = defaults();

    public GoalSettings {
        if (goal == null) goal = DEFAULT_GOAL;
        perKing = perKing == null ? Map.of() : Map.copyOf(perKing);
    }

    public static GoalSettings defaults() {
        return new GoalSettings(null, null);
    }

    public static GoalSettings load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, GoalSettings.class, GoalSettings::defaults);
    }

    public static GoalSettings active() {
        return active;
    }

    public static void activate(GoalSettings settings) {
        settings.validate();
        active = settings;
    }

    /** This King's goal, or blank for none. */
    public String goalFor(String kingId) {
        return perKing.getOrDefault(kingId, goal).strip();
    }

    @Override
    public void validate() {
        if (goal.length() > MAX_GOAL_CHARS) throw new IllegalArgumentException("goal must be at most " + MAX_GOAL_CHARS + " characters");
        for (var entry : perKing.entrySet())
            if (entry.getValue() == null || entry.getValue().length() > MAX_GOAL_CHARS)
                throw new IllegalArgumentException("perKing." + entry.getKey() + " must be text of at most " + MAX_GOAL_CHARS + " characters");
    }
}
