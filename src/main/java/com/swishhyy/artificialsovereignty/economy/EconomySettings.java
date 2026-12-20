package com.swishhyy.artificialsovereignty.economy;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;

/**
 * Server-owned economy switches in config/artificial-sovereignty/economy.json. Missing values keep
 * the defaults, so older or partial files keep loading.
 *
 * @param allowCurrencies  Kings may declare a named currency backed by an item
 * @param allowDeals       Kings may propose, accept and deliver deals (trade contracts, tribute) with each other
 * @param wageBackpayDays  most days of unpaid wages a citizen can collect at once
 * @param dealProposalDays days an unanswered deal proposal stays open
 */
public record EconomySettings(Boolean allowCurrencies, Boolean allowDeals, Integer wageBackpayDays, Integer dealProposalDays)
    implements SettingsFile.Validated {
    public static final String FILE_NAME = "gameplay/economy.json";
    static final int MAX_DAYS = 30;

    // shortcut: one process-wide value set by the game on load/reload, like PlayerSettings; handlers and actions have no game access.
    private static volatile EconomySettings active = defaults();

    public EconomySettings {
        if (allowCurrencies == null) allowCurrencies = true;
        if (allowDeals == null) allowDeals = true;
        if (wageBackpayDays == null) wageBackpayDays = 7;
        if (dealProposalDays == null) dealProposalDays = 5;
    }

    public static EconomySettings defaults() {
        return new EconomySettings(null, null, null, null);
    }

    public static EconomySettings load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, EconomySettings.class, EconomySettings::defaults);
    }

    public static EconomySettings active() {
        return active;
    }

    public static void activate(EconomySettings settings) {
        settings.validate();
        active = settings;
    }

    @Override
    public void validate() {
        if (wageBackpayDays < 1 || wageBackpayDays > MAX_DAYS) throw new IllegalArgumentException("wageBackpayDays must be 1-" + MAX_DAYS);
        if (dealProposalDays < 1 || dealProposalDays > MAX_DAYS) throw new IllegalArgumentException("dealProposalDays must be 1-" + MAX_DAYS);
    }
}
