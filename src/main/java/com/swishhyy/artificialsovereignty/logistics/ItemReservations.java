package com.swishhyy.artificialsovereignty.logistics;

import java.util.ArrayList;
import java.util.List;

/**
 * Items in a storage that a hauler or builder has claimed but not yet taken, so two workers never
 * walk to the same chest for the same items. Holds expire so a lost worker frees its claim. Ticks are
 * world game time, which survives restarts, so holds are saved and a hauler mid-walk keeps its claim.
 */
public final class ItemReservations {
    public static final long LEASE_TICKS = 2400;

    private record Hold(String storage, String item, String holder, int count, long expires) {}

    private final List<Hold> holds = new ArrayList<>();

    public int reservedByOthers(String storage, String item, String holder, long tick) {
        holds.removeIf(hold -> hold.expires() <= tick);
        return holds.stream().filter(hold -> hold.storage().equals(storage) && hold.item().equals(item)
            && !hold.holder().equals(holder)).mapToInt(Hold::count).sum();
    }

    /**
     * Claims {@code count} of {@code available} items for the holder, replacing its earlier claim on the
     * same storage and item. Fails, leaving earlier claims intact, when others already hold too many.
     */
    public boolean reserve(String storage, String item, String holder, int count, int available, long tick) {
        if (available - reservedByOthers(storage, item, holder, tick) < count) return false;
        holds.removeIf(hold -> hold.holder().equals(holder) && hold.storage().equals(storage) && hold.item().equals(item));
        holds.add(new Hold(storage, item, holder, count, tick + LEASE_TICKS));
        return true;
    }

    public void release(String holder) {
        holds.removeIf(hold -> hold.holder().equals(holder));
    }

    /** Drops claims of holders that are no longer citizens (died, or removed at load); returns how many. */
    public int retainHolders(java.util.Set<String> holders) {
        int before = holds.size();
        holds.removeIf(hold -> !holders.contains(hold.holder()));
        return before - holds.size();
    }
}
