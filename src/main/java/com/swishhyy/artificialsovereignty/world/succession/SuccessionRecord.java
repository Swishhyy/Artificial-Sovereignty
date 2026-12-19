package com.swishhyy.artificialsovereignty.world.succession;

/** Persistent per-kingdom succession data: the designated heir and the progress of a running interregnum. */
public final class SuccessionRecord {
    /** Citizen UUID the King designated; ignored when that citizen is no longer in the kingdom. */
    public String heir;
    /** Kingdom-pass ticks spent waiting for the preferred successor to load; counted only while the server runs. */
    public long waitedTicks;
    /** Mode that chose the current King; null before the first configurable succession. */
    public String lastMode;
}
