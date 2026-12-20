package com.swishhyy.artificialsovereignty.llm;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import java.util.HashMap;
import java.util.Map;

/** In-flight request counts per provider endpoint (provider type plus endpoint, or the CLI executable). */
public final class ProviderConcurrency {
    private final Map<String, Integer> active = new HashMap<>();

    public static String key(ModConfiguration.King king) {
        String target = king.provider().equals("cli")
            ? (king.cliCommand().isEmpty() ? "" : king.cliCommand().getFirst()) : king.endpoint();
        return king.provider() + "@" + target;
    }

    public synchronized boolean hasCapacity(String key, int limit) {
        return active.getOrDefault(key, 0) < limit;
    }

    public synchronized boolean tryAcquire(String key, int limit) {
        int current = active.getOrDefault(key, 0);
        if (current >= limit) return false;
        active.put(key, current + 1);
        return true;
    }

    public synchronized void release(String key) {
        active.computeIfPresent(key, (ignored, count) -> count <= 1 ? null : count - 1);
    }

    public synchronized int active(String key) { return active.getOrDefault(key, 0); }
}
