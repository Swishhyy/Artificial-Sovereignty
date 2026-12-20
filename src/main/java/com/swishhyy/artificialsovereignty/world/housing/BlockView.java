package com.swishhyy.artificialsovereignty.world.housing;

import com.swishhyy.artificialsovereignty.world.gathering.Cell;

/** Read-only world facts bed validation needs, without Minecraft types so the rules stay unit-testable. */
public interface BlockView {
    /** One half of a bed: which half, the horizontal direction from foot to head, and whether someone sleeps in it. */
    record Bed(boolean head, int facingX, int facingZ, boolean occupied) {}

    boolean loaded(Cell cell);

    /** Empty space a villager can stand or breathe in. */
    boolean air(Cell cell);

    /** A block that supports standing on it. */
    boolean solid(Cell cell);

    /** Lava, fire, cactus, magma and similar blocks that hurt sleepers next to them. */
    boolean hazard(Cell cell);

    /** The bed half at the cell, or null when the cell holds no bed. */
    Bed bed(Cell cell);

    int blockLight(Cell cell);

    boolean skyVisible(Cell cell);

    /** Space a villager can walk through: air, or a door or fence gate it could open. */
    default boolean passable(Cell cell) {
        return air(cell);
    }
}
