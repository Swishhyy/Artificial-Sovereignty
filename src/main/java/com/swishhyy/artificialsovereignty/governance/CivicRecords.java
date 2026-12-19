package com.swishhyy.artificialsovereignty.governance;

/** A kingdom's observed player reputation, criminal records and treaties. */
public final class CivicRecords {
    public PlayerLedger reputation = new PlayerLedger();
    public Justice justice = new Justice();
    public TreatyBook treaties = new TreatyBook();
}
