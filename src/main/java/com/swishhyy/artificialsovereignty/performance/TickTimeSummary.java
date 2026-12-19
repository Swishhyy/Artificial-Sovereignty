package com.swishhyy.artificialsovereignty.performance;

import java.util.Arrays;

/** Average, 95th percentile and peak of tick durations in milliseconds. Zero samples (unfilled slots) are ignored. */
public record TickTimeSummary(int samples, double averageMs, double p95Ms, double peakMs) {
    private static final double NANOS_PER_MILLI = 1_000_000.0;
    private static final double PERCENTILE = 0.95;

    public static TickTimeSummary of(long[] nanos) {
        long[] filled = Arrays.stream(nanos).filter(sample -> sample > 0).sorted().toArray();
        if (filled.length == 0) return new TickTimeSummary(0, 0, 0, 0);
        double average = Arrays.stream(filled).average().orElse(0) / NANOS_PER_MILLI;
        int p95Index = (int) Math.ceil(PERCENTILE * filled.length) - 1;
        return new TickTimeSummary(filled.length, average, filled[p95Index] / NANOS_PER_MILLI,
            filled[filled.length - 1] / NANOS_PER_MILLI);
    }
}
