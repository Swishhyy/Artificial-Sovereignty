package com.swishhyy.artificialsovereignty.world.succession;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;
import java.util.Set;

/**
 * Server-owned succession rules in config/artificial-sovereignty/succession.json. Applies to every King
 * whose deathPolicy is "succession". Missing components take defaults that match the original behaviour.
 */
public record SuccessionSettings(String mode, String memory, Boolean inheritGovernment, Boolean inheritTemplates,
                                 int maxPendingTicks) implements SettingsFile.Validated {
    public static final String FILE_NAME = "succession.json";
    public static final String MEMORY_RESET = "reset";
    public static final String MEMORY_INHERIT_FACTS = "inherit_facts";
    static final int DEFAULT_MAX_PENDING_TICKS = 1200;
    static final int MINIMUM_PENDING_TICKS = 20;
    /** Citizens are frozen during an interregnum, so the wait for a preferred heir is capped at one game day. */
    static final int MAXIMUM_PENDING_TICKS = 24000;

    public SuccessionSettings {
        if (mode == null) mode = SuccessionMode.FIRST_AVAILABLE.id();
        if (memory == null) memory = MEMORY_RESET;
        if (inheritGovernment == null) inheritGovernment = false;
        if (inheritTemplates == null) inheritTemplates = true;
        if (maxPendingTicks == 0) maxPendingTicks = DEFAULT_MAX_PENDING_TICKS;
    }

    public static SuccessionSettings defaults() {
        return new SuccessionSettings(null, null, null, null, 0);
    }

    public static SuccessionSettings load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, SuccessionSettings.class, SuccessionSettings::defaults);
    }

    public SuccessionMode successionMode() {
        return SuccessionMode.parse(mode);
    }

    public boolean inheritFacts() {
        return MEMORY_INHERIT_FACTS.equals(memory);
    }

    @Override public void validate() {
        SuccessionMode.parse(mode);
        if (!Set.of(MEMORY_RESET, MEMORY_INHERIT_FACTS).contains(memory))
            throw new IllegalArgumentException("memory must be " + MEMORY_RESET + " or " + MEMORY_INHERIT_FACTS);
        if (maxPendingTicks < MINIMUM_PENDING_TICKS || maxPendingTicks > MAXIMUM_PENDING_TICKS)
            throw new IllegalArgumentException("maxPendingTicks must be " + MINIMUM_PENDING_TICKS + "-" + MAXIMUM_PENDING_TICKS);
    }
}
