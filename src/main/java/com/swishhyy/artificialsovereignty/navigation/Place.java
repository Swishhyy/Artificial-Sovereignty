package com.swishhyy.artificialsovereignty.navigation;

/** A position the King named; never removed automatically. */
public record Place(int x, int y, int z, String dimension, String note, long day) {}
