package com.swishhyy.artificialsovereignty.world.mining;

import com.swishhyy.artificialsovereignty.world.gathering.Cell;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Plans the blocks a tunnel, staircase or branch mine removes, in digging order, with the cell the
 * miner stands in for each. Minecraft-free so the shapes are unit-testable.
 */
public final class ShaftPlanner {
    public static final int MAX_TUNNEL = 64;
    public static final int MAX_STAIRCASE = 48;
    public static final int MAX_BRANCH = 32;
    public static final int MIN_SPACING = 2;
    public static final int MAX_SPACING = 8;
    public static final int MAX_DIGS = 4096;
    /** A staircase step needs feet, head and the headroom to step down into it. */
    static final int STAIR_CLEARANCE = 3;

    /**
     * One block to remove. {@code floor} marks the lowest cell of a slice, which the miner will
     * later walk on, so what lies beneath it matters.
     */
    public record Dig(Cell cell, Cell stand, boolean floor) {}

    private ShaftPlanner() {}

    /** Horizontal step {dx, dz} for north/south/east/west. */
    public static int[] step(String direction) {
        return switch (direction.toLowerCase(Locale.ROOT)) {
            case "north" -> new int[] {0, -1};
            case "south" -> new int[] {0, 1};
            case "east" -> new int[] {1, 0};
            case "west" -> new int[] {-1, 0};
            default -> throw new IllegalArgumentException("direction must be north, south, east or west");
        };
    }

    /** A straight level tunnel {@code height} blocks tall starting in front of the miner's feet. */
    public static List<Dig> tunnel(Cell feet, int[] step, int length, int height) {
        bounded("length", length, 1, MAX_TUNNEL);
        bounded("height", height, 2, 3);
        List<Dig> digs = new ArrayList<>();
        for (int i = 1; i <= length; i++) {
            Cell base = feet.offset(step[0] * i, 0, step[1] * i);
            Cell stand = feet.offset(step[0] * (i - 1), 0, step[1] * (i - 1));
            for (int h = height - 1; h >= 0; h--) digs.add(new Dig(base.offset(0, h, 0), stand, h == 0));
        }
        return digs;
    }

    /** Stairs going one block down per block forward, top cell first so headroom is always clear. */
    public static List<Dig> staircase(Cell feet, int[] step, int depth) {
        bounded("depth", depth, 1, MAX_STAIRCASE);
        List<Dig> digs = new ArrayList<>();
        for (int i = 1; i <= depth; i++) {
            Cell base = feet.offset(step[0] * i, -i, step[1] * i);
            Cell stand = feet.offset(step[0] * (i - 1), -(i - 1), step[1] * (i - 1));
            for (int h = STAIR_CLEARANCE - 1; h >= 0; h--) digs.add(new Dig(base.offset(0, h, 0), stand, h == 0));
        }
        return digs;
    }

    /**
     * A main tunnel with side branches to both sides every {@code spacing} blocks, each branch dug
     * completely before the main tunnel continues.
     */
    public static List<Dig> branchMine(Cell feet, int[] step, int length, int spacing, int branchLength, int height) {
        bounded("spacing", spacing, MIN_SPACING, MAX_SPACING);
        bounded("branch", branchLength, 1, MAX_BRANCH);
        List<Dig> main = tunnel(feet, step, length, height);
        int[] left = {step[1], -step[0]};
        int[] right = {-step[1], step[0]};
        List<Dig> digs = new ArrayList<>();
        for (int i = 1; i <= length; i++) {
            digs.addAll(main.subList((i - 1) * height, i * height));
            if (i % spacing != 0) continue;
            Cell junction = feet.offset(step[0] * i, 0, step[1] * i);
            digs.addAll(tunnel(junction, left, branchLength, height));
            digs.addAll(tunnel(junction, right, branchLength, height));
        }
        if (digs.size() > MAX_DIGS) throw new IllegalArgumentException("Branch mine too large: at most " + MAX_DIGS + " blocks");
        return digs;
    }

    private static void bounded(String name, int value, int min, int max) {
        if (value < min || value > max) throw new IllegalArgumentException(name + " must be " + min + "-" + max);
    }
}
