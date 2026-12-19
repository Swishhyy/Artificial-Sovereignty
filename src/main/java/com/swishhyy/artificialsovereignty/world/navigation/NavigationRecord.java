package com.swishhyy.artificialsovereignty.world.navigation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Per-citizen navigation state: temporary blocks and the vehicle it placed (saved), and its pursuit (not saved). */
public final class NavigationRecord {
    /** Most temporary bridge/scaffold blocks remembered per citizen; older ones become permanent terrain. */
    static final int MAX_TEMPORARY_BLOCKS = 128;

    /** Packed positions of bridge and scaffold blocks this citizen placed and may take down again. */
    public List<Long> temporaryBlocks = new ArrayList<>();
    /** UUID of the boat or minecart this citizen placed from its inventory, which it may pick up again. */
    public String placedVehicle;
    /** Entity being pursued, acquired on sight when pursue starts. */
    public transient UUID pursuit;

    void rememberTemporary(long packed) {
        if (temporaryBlocks.size() >= MAX_TEMPORARY_BLOCKS) temporaryBlocks.remove(0);
        temporaryBlocks.add(packed);
    }

    static NavigationRecord of(com.swishhyy.artificialsovereignty.world.CitizenState citizen) {
        if (citizen.navigation == null) citizen.navigation = new NavigationRecord();
        if (citizen.navigation.temporaryBlocks == null) citizen.navigation.temporaryBlocks = new ArrayList<>();
        return citizen.navigation;
    }
}
