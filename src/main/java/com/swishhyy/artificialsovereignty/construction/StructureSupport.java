package com.swishhyy.artificialsovereignty.construction;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Static support check made when a project is ordered, before any block is placed. A position is
 * grounded when it sits on the structure's lowest layer (prepare_site can fill under it) or on solid
 * ground that exists now. Every other position must touch a grounded one through a chain of face
 * neighbours. Gravity blocks (sand, gravel, concrete powder) additionally need a design block or
 * grounded support directly below. Minecraft-free: the world is supplied as predicates.
 */
public final class StructureSupport {
    private static final int[][] NEIGHBOURS = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    private StructureSupport() {}

    public record Block(int x, int y, int z, boolean gravity) {
        long key() {
            return StructureSupport.key(x, y, z);
        }
    }

    /** Positions that could never stand: floating islands and gravity blocks over air. Empty when the design is sound. */
    public static List<Block> unsupported(List<Block> blocks, Predicate<Block> solidGroundBelow) {
        if (blocks.isEmpty()) return List.of();
        int lowest = blocks.stream().mapToInt(Block::y).min().orElseThrow();
        Set<Long> design = new HashSet<>();
        for (Block block : blocks) design.add(block.key());
        Set<Long> supported = new HashSet<>();
        Deque<Block> queue = new ArrayDeque<>();
        java.util.Map<Long, Block> byKey = new java.util.HashMap<>();
        for (Block block : blocks) {
            byKey.put(block.key(), block);
            if (block.y() == lowest || solidGroundBelow.test(block)) {
                supported.add(block.key());
                queue.add(block);
            }
        }
        while (!queue.isEmpty()) {
            Block block = queue.poll();
            for (int[] step : NEIGHBOURS) {
                long next = key(block.x() + step[0], block.y() + step[1], block.z() + step[2]);
                if (design.contains(next) && supported.add(next)) queue.add(byKey.get(next));
            }
        }
        List<Block> problems = new ArrayList<>();
        for (Block block : blocks) {
            boolean restsOnSomething = block.y() == lowest || design.contains(key(block.x(), block.y() - 1, block.z()))
                || solidGroundBelow.test(block);
            if (!supported.contains(block.key()) || (block.gravity() && !restsOnSomething)) problems.add(block);
        }
        return problems;
    }

    static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }
}
