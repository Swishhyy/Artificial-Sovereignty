package com.swishhyy.artificialsovereignty.world.succession;

import java.util.List;

/** Persistent per-kingdom succession data: heir, royal family, rival claimants and interregnum progress. */
public final class SuccessionRecord {
    /** Citizen UUID the King designated; ignored when that citizen is no longer in the kingdom. */
    public String heir;
    /** Kingdom-pass ticks spent waiting for the preferred successor to load; counted only while the server runs. */
    public long waitedTicks;
    /** Mode that chose the current King; null before the first configurable succession. */
    public String lastMode;
    /** Citizens the King named royal family, in order of precedence (dynasty mode); null in older saves. */
    public List<String> family;
    /** Citizens holding a rival claim to the current King's crown (succession.json instability); null when none. */
    public List<String> claimants;
    /** How this realm began when it did not start with a spawned King (secession, civil war, re-founding); null otherwise. */
    public String origin;
}
