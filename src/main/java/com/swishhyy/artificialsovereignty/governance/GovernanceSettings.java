package com.swishhyy.artificialsovereignty.governance;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * Server-owned governance settings in governance.json. Every disruptive mechanic is off by default;
 * missing components take their defaults so older files keep loading.
 *
 * @param allowForcedFines         a nearby King collects an owed fine without the player's chat consent
 * @param disabledEvents           law events that never fire on this server (e.g. "sprint", "curfew")
 * @param disabledResponses        law responses that are skipped on this server (e.g. "exile", "detain")
 * @param playerDetention          "record" (default): detention is a sentence the player is asked to serve in the prison,
 *                                 and leaving it is an "escape" law event; "effects": additionally a detained player outside
 *                                 the prison but inside the claim gets brief Slowness; "off": the detain response skips players
 * @param allowArrests             citizens (arrest and escort_prisoner primitives) and player officers with the arrest power may arrest players
 * @param allowBounties            Kings may post bounties (also needs allowPlayerHostility in config.json)
 * @param allowRebellion           disloyal citizens may strike
 * @param allowLeadershipChallenge a long majority rebellion may crown its leader in place of the King
 * @param rebellionLoyalty         loyalty below which a citizen joins a rebellion (1-99)
 * @param rebellionSharePercent    share of citizens that must be disloyal for a rebellion to start (1-100)
 * @param challengeAfterDays       days a majority rebellion lasts before a challenge (1-30)
 * @param fineExpiryDays           unpaid fines lapse after this many days; 0 keeps them
 */
public record GovernanceSettings(boolean allowForcedFines, List<String> disabledEvents, List<String> disabledResponses,
                                 String playerDetention, boolean allowArrests, boolean allowBounties,
                                 boolean allowRebellion, boolean allowLeadershipChallenge, int rebellionLoyalty,
                                 int rebellionSharePercent, int challengeAfterDays, int fineExpiryDays)
    implements SettingsFile.Validated {
    public static final String FILE = "rules/governance.json";
    public static final Set<String> DETENTION_MODES = Set.of("off", "record", "effects");

    public GovernanceSettings {
        disabledEvents = disabledEvents == null ? List.of() : List.copyOf(disabledEvents);
        disabledResponses = disabledResponses == null ? List.of() : List.copyOf(disabledResponses);
        if (playerDetention == null) playerDetention = "record";
        if (rebellionLoyalty == 0) rebellionLoyalty = 25;
        if (rebellionSharePercent == 0) rebellionSharePercent = 50;
        if (challengeAfterDays == 0) challengeAfterDays = 3;
    }

    public static GovernanceSettings defaults() {
        return new GovernanceSettings(false, List.of(), List.of(), "record", false, false, false, false, 0, 0, 0, 0);
    }

    public static GovernanceSettings load(Path directory) {
        return SettingsFile.load(directory, FILE, GovernanceSettings.class, GovernanceSettings::defaults);
    }

    public boolean eventEnabled(String event) {
        return !disabledEvents.contains(event);
    }

    public boolean responseEnabled(String response) {
        return !disabledResponses.contains(response);
    }

    @Override public void validate() {
        for (String event : disabledEvents)
            if (!Government.EVENTS.contains(event)) throw new IllegalArgumentException("Unknown disabledEvents entry " + event + "; use " + Government.EVENTS);
        for (String response : disabledResponses)
            if (!Government.RESPONSES.contains(response)) throw new IllegalArgumentException("Unknown disabledResponses entry " + response + "; use " + Government.RESPONSES);
        if (!DETENTION_MODES.contains(playerDetention)) throw new IllegalArgumentException("playerDetention must be one of " + DETENTION_MODES);
        if (rebellionLoyalty < 1 || rebellionLoyalty > 99) throw new IllegalArgumentException("rebellionLoyalty must be 1-99");
        if (rebellionSharePercent < 1 || rebellionSharePercent > 100) throw new IllegalArgumentException("rebellionSharePercent must be 1-100");
        if (challengeAfterDays < 1 || challengeAfterDays > 30) throw new IllegalArgumentException("challengeAfterDays must be 1-30");
        if (fineExpiryDays < 0 || fineExpiryDays > 365) throw new IllegalArgumentException("fineExpiryDays must be 0-365");
    }
}
