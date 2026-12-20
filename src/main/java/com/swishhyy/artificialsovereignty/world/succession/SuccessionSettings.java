package com.swishhyy.artificialsovereignty.world.succession;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Server-owned succession rules in config/artificial-sovereignty/succession.json. Applies to every King
 * whose deathPolicy is "succession". Missing components take defaults that match the original behaviour;
 * everything that can split, merge or re-found kingdoms is off by default.
 *
 * @param successorModels  model ids (same provider and endpoint) a successor is given in turn by generation;
 *                         empty keeps the previous model
 * @param instability      off, claimants (rival claims are recorded) or civil_war (a claimant may secede)
 * @param reservedSlots    disabled King ids in config.json the mod may enable for a seceding or civil-war kingdom
 * @param allowSecession   a King may grant a settlement independence under a reserved slot
 * @param allowMergers     accepted merge accords fold one kingdom into another
 * @param refoundCollapsed a collapsed kingdom's surviving citizens crown one of their own and start afresh
 */
public record SuccessionSettings(String mode, String memory, Boolean inheritGovernment, Boolean inheritTemplates,
                                 int maxPendingTicks, List<String> successorModels, String instability,
                                 List<String> reservedSlots, Boolean allowSecession, Boolean allowMergers,
                                 Boolean refoundCollapsed) implements SettingsFile.Validated {
    public static final String FILE_NAME = "rules/succession.json";
    public static final String MEMORY_RESET = "reset";
    public static final String MEMORY_INHERIT_FACTS = "inherit_facts";
    public static final String INSTABILITY_OFF = "off";
    public static final String INSTABILITY_CLAIMANTS = "claimants";
    public static final String INSTABILITY_CIVIL_WAR = "civil_war";
    static final int DEFAULT_MAX_PENDING_TICKS = 1200;
    static final int MINIMUM_PENDING_TICKS = 20;
    /** Citizens are frozen during an interregnum, so the wait for a preferred heir is capped at one game day. */
    static final int MAXIMUM_PENDING_TICKS = 24000;
    static final int MAX_LISTED = 16;
    private static final Pattern KING_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    public SuccessionSettings {
        if (mode == null) mode = SuccessionMode.FIRST_AVAILABLE.id();
        if (memory == null) memory = MEMORY_RESET;
        if (inheritGovernment == null) inheritGovernment = false;
        if (inheritTemplates == null) inheritTemplates = true;
        if (maxPendingTicks == 0) maxPendingTicks = DEFAULT_MAX_PENDING_TICKS;
        successorModels = successorModels == null ? List.of() : List.copyOf(successorModels);
        if (instability == null) instability = INSTABILITY_OFF;
        reservedSlots = reservedSlots == null ? List.of() : List.copyOf(reservedSlots);
        if (allowSecession == null) allowSecession = false;
        if (allowMergers == null) allowMergers = false;
        if (refoundCollapsed == null) refoundCollapsed = false;
    }

    public SuccessionSettings(String mode, String memory, Boolean inheritGovernment, Boolean inheritTemplates, int maxPendingTicks) {
        this(mode, memory, inheritGovernment, inheritTemplates, maxPendingTicks, null, null, null, null, null, null);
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

    public boolean civilWar() {
        return INSTABILITY_CIVIL_WAR.equals(instability);
    }

    public boolean claimants() {
        return !INSTABILITY_OFF.equals(instability);
    }

    /** The model for the King of {@code generation}, or null to keep the configured one. */
    public String successorModel(int generation) {
        return successorModels.isEmpty() ? null : successorModels.get(Math.floorMod(generation - 2, successorModels.size()));
    }

    @Override public void validate() {
        SuccessionMode.parse(mode);
        if (!Set.of(MEMORY_RESET, MEMORY_INHERIT_FACTS).contains(memory))
            throw new IllegalArgumentException("memory must be " + MEMORY_RESET + " or " + MEMORY_INHERIT_FACTS);
        if (maxPendingTicks < MINIMUM_PENDING_TICKS || maxPendingTicks > MAXIMUM_PENDING_TICKS)
            throw new IllegalArgumentException("maxPendingTicks must be " + MINIMUM_PENDING_TICKS + "-" + MAXIMUM_PENDING_TICKS);
        if (!Set.of(INSTABILITY_OFF, INSTABILITY_CLAIMANTS, INSTABILITY_CIVIL_WAR).contains(instability))
            throw new IllegalArgumentException("instability must be " + INSTABILITY_OFF + ", " + INSTABILITY_CLAIMANTS + " or " + INSTABILITY_CIVIL_WAR);
        if (successorModels.size() > MAX_LISTED || reservedSlots.size() > MAX_LISTED)
            throw new IllegalArgumentException("successorModels and reservedSlots allow at most " + MAX_LISTED + " entries");
        for (String model : successorModels)
            if (model == null || model.isBlank() || model.length() > 128) throw new IllegalArgumentException("successorModels entries must be 1-128 characters");
        for (String slot : reservedSlots)
            if (slot == null || !KING_ID.matcher(slot).matches()) throw new IllegalArgumentException("reservedSlots entries must be King ids");
    }
}
