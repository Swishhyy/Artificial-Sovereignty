package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.world.CitizenState;
import net.minecraft.core.BlockPos;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Per-citizen navigation state. Saved: temporary blocks it placed and the vehicle it placed, so it can
 * take them down after a restart. Not saved: progress of the running bridge, minecart ride and pursuit.
 */
public final class NavigationRecord {
    /** Most temporary bridge/scaffold blocks remembered per citizen; older ones become ordinary terrain. */
    static final int MAX_TEMPORARY_BLOCKS = 128;

    /** One bridge or scaffold block: packed position and the block ID placed there. */
    public static final class TemporaryBlock {
        public long pos;
        public String block;

        TemporaryBlock() {}

        TemporaryBlock(long pos, String block) {
            this.pos = pos;
            this.block = block;
        }
    }

    public List<TemporaryBlock> temporaryBlocks = new ArrayList<>();
    /** Dimension of every remembered temporary block; building in another dimension forgets the old ones. */
    public String temporaryDimension;
    /** UUID of the boat or minecart this citizen placed from its inventory, which it may pick up again. */
    public String placedVehicle;
    public transient UUID pursuit;
    public transient BlockPos bridgeTarget;
    public transient int bridgeSteps;
    public transient int cartStillSteps;
    public transient boolean cartMoved;

    static NavigationRecord of(CitizenState citizen) {
        if (citizen.navigation == null) citizen.navigation = new NavigationRecord();
        if (citizen.navigation.temporaryBlocks == null) citizen.navigation.temporaryBlocks = new ArrayList<>();
        return citizen.navigation;
    }

    void rememberTemporary(String dimension, BlockPos pos, String block) {
        if (!dimension.equals(temporaryDimension)) {
            temporaryBlocks.clear();
            temporaryDimension = dimension;
        }
        if (temporaryBlocks.size() >= MAX_TEMPORARY_BLOCKS) temporaryBlocks.remove(0);
        temporaryBlocks.add(new TemporaryBlock(pos.asLong(), block));
    }
}
