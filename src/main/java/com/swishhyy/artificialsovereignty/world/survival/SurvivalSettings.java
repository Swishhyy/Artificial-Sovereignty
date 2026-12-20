package com.swishhyy.artificialsovereignty.world.survival;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;

/**
 * Involuntary self-preservation of Kings and citizens in config/artificial-sovereignty/survival.json.
 * Stepping out of lava or fire is what any villager body does without being told; everything else (retreat,
 * shelter, eating when hurt, treatment, defence) is the King's decision unless the administrator opts in to
 * the eating reflex. Starvation needs no reflex: daily upkeep already takes carried bread. Missing values take
 * their defaults.
 *
 * @param escapeHazards  a member standing in lava, fire, magma or another dangerous block steps to the nearest safe ground
 * @param eatBelowHealth opt-in: a member below this health eats one carried food (cooked food before bread); 0 (default) is off
 */
public record SurvivalSettings(Boolean escapeHazards, Integer eatBelowHealth) implements SettingsFile.Validated {
    public static final String FILE_NAME = "gameplay/survival.json";
    static final int LIMIT_HEALTH = 19;

    // shortcut: one process-wide value set by the game on load/reload; reflexes run from the villager tick without game access.
    private static volatile SurvivalSettings active = defaults();

    public SurvivalSettings {
        if (escapeHazards == null) escapeHazards = true;
        if (eatBelowHealth == null) eatBelowHealth = 0;
    }

    public static SurvivalSettings defaults() {
        return new SurvivalSettings(null, null);
    }

    public static SurvivalSettings load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, SurvivalSettings.class, SurvivalSettings::defaults);
    }

    public static SurvivalSettings active() {
        return active;
    }

    public static void activate(SurvivalSettings settings) {
        settings.validate();
        active = settings;
    }

    @Override
    public void validate() {
        if (eatBelowHealth < 0 || eatBelowHealth > LIMIT_HEALTH) throw new IllegalArgumentException("eatBelowHealth must be 0-" + LIMIT_HEALTH);
    }
}
