package com.swishhyy.artificialsovereignty.identity;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;

/** Access-ordered map that evicts the least recently used entry past its capacity, telling the owner so it can free resources. */
public final class BoundedLru<K, V> extends LinkedHashMap<K, V> {
    private final int capacity;
    private final BiConsumer<K, V> onEvict;

    public BoundedLru(int capacity, BiConsumer<K, V> onEvict) {
        super(16, 0.75f, true);
        if (capacity < 1) throw new IllegalArgumentException("capacity must be positive");
        this.capacity = capacity;
        this.onEvict = onEvict;
    }

    @Override protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
        if (size() <= capacity) return false;
        onEvict.accept(eldest.getKey(), eldest.getValue());
        return true;
    }

    /** Removes every entry, reporting each as evicted. */
    @Override public void clear() {
        forEach(onEvict);
        super.clear();
    }
}
