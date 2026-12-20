package com.swishhyy.artificialsovereignty.performance;

import com.google.gson.JsonElement;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Remembers each kingdom's last serialized form and which kingdoms changed since, so a periodic save
 * re-serializes only changed kingdoms. Every {@code fullEvery}-th save and every explicit full save
 * re-serializes everything, bounding how long an unmarked change can wait. Server thread only; the
 * returned trees are never mutated afterwards, so they may be written from another thread.
 */
public final class DirtyKingdoms {
    private final Map<String, JsonElement> cached = new HashMap<>();
    private final Set<String> dirty = new HashSet<>();
    private final int fullEvery;
    private boolean allDirty = true;
    private int sinceFull;
    private int lastReserialized;

    public DirtyKingdoms(int fullEvery) {
        this.fullEvery = Math.max(1, fullEvery);
    }

    public void mark(String id) {
        dirty.add(id);
    }

    public void markAll() {
        allDirty = true;
    }

    public boolean anyDirty() {
        return allDirty || !dirty.isEmpty();
    }

    /** Serialized trees of all kingdoms, re-serializing only those that changed (or all, on a full save). */
    public <T> Map<String, JsonElement> snapshot(Map<String, T> kingdoms, Function<T, JsonElement> serializer) {
        boolean full = allDirty || ++sinceFull >= fullEvery;
        if (full) sinceFull = 0;
        cached.keySet().retainAll(kingdoms.keySet());
        lastReserialized = 0;
        Map<String, JsonElement> trees = new LinkedHashMap<>();
        for (var entry : kingdoms.entrySet()) {
            JsonElement tree = cached.get(entry.getKey());
            if (full || tree == null || dirty.contains(entry.getKey())) {
                tree = serializer.apply(entry.getValue());
                cached.put(entry.getKey(), tree);
                lastReserialized++;
            }
            trees.put(entry.getKey(), tree);
        }
        dirty.clear();
        allDirty = false;
        return trees;
    }

    /** Trees as of the last snapshot, for size diagnostics without serializing again. */
    public Iterable<JsonElement> cachedTrees() {
        return java.util.List.copyOf(cached.values());
    }

    /** Kingdoms re-serialized by the last snapshot. */
    public int lastReserialized() { return lastReserialized; }

    public void clear() {
        cached.clear();
        dirty.clear();
        allDirty = true;
        sinceFull = 0;
    }
}
