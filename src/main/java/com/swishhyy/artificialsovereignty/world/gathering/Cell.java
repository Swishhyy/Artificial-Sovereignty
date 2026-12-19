package com.swishhyy.artificialsovereignty.world.gathering;

/** A block coordinate without Minecraft types, so felling logic stays unit-testable. */
public record Cell(int x, int y, int z) {
    public Cell offset(int dx, int dy, int dz) {
        return new Cell(x + dx, y + dy, z + dz);
    }
}
