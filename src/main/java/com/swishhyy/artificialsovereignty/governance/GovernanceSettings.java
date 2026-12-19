package com.swishhyy.artificialsovereignty.governance;

import com.swishhyy.artificialsovereignty.config.SettingsFile;

/**
 * Server-owned governance settings in governance.json. Forced fines are off by default: a fine is
 * then only a demand the player may choose to pay.
 */
public record GovernanceSettings(boolean allowForcedFines) implements SettingsFile.Validated {
    public static final String FILE = "governance.json";

    public static GovernanceSettings defaults() {
        return new GovernanceSettings(false);
    }

    @Override public void validate() {
        // Every boolean value is valid.
    }
}
