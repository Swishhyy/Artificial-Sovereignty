package com.swishhyy.artificialsovereignty.governance;

/**
 * A kingdom's observed player reputation, criminal records, treaties and civic affairs. Fields added
 * later keep their initial values when older saves load.
 */
public final class CivicRecords {
    public PlayerLedger reputation = new PlayerLedger();
    public Justice justice = new Justice();
    public TreatyBook treaties = new TreatyBook();
    public Bounties bounties = new Bounties();
    public TrialDocket trials = new TrialDocket();
    public Citizenship citizenship = new Citizenship();
    public Appointments appointments = new Appointments();
    public Politics politics = new Politics();
    public TaxRoll taxes = new TaxRoll();
    /** Last day the civic sweep ran; -1 before the first. */
    public long civicDay = -1;

    /** UUID of a player known by criminal record or reputation; null when this kingdom never observed them. */
    public String resolvePlayer(String subject) {
        String uuid = justice.resolve(subject);
        return uuid != null ? uuid : reputation.resolve(subject);
    }

    /** Last known name of an observed player. */
    public String playerName(String uuid) {
        var record = justice.get(uuid);
        if (record != null) return record.name;
        var observed = reputation.get(uuid);
        return observed == null ? uuid : observed.name;
    }
}
