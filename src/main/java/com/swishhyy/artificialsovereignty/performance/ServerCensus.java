package com.swishhyy.artificialsovereignty.performance;

/**
 * Measured inputs to the performance report and hardware recommendation, gathered on the server thread.
 *
 * @param systemLoad one-minute system load average, or a negative value where the platform does not provide it
 * @param memory rendered {@link MemoryCensus}
 */
public record ServerCensus(int pendingRequests, int inFlightRequests, int maxConcurrentRequests, int kingdoms, int citizens,
                           long heapUsed, long heapMax, int processors, double systemLoad, String memory) {}
