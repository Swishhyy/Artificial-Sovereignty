package com.swishhyy.artificialsovereignty.world.gathering;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** Finds the connected logs of one tree and the order to fell them. Minecraft-free. */
public final class TreeScan {
    private TreeScan() {}

    /**
     * Breadth-first search over the 26 neighbours of each log, starting at the base and limited to
     * {@code maxLogs} logs within {@code maxSpread} blocks horizontally and {@code 0..maxHeight}
     * above the base. Returns the logs in felling order: farthest first, base last, so the logs
     * still standing always remain connected to the base.
     */
    public static List<Cell> fellingOrder(Cell base, Predicate<Cell> isLog, int maxLogs, int maxSpread, int maxHeight) {
        if (maxLogs < 1 || maxSpread < 0 || maxHeight < 0) throw new IllegalArgumentException("Invalid tree bounds");
        if (!isLog.test(base)) return List.of();
        List<Cell> found = new ArrayList<>();
        Set<Cell> seen = new HashSet<>();
        ArrayDeque<Cell> queue = new ArrayDeque<>();
        queue.add(base);
        seen.add(base);
        while (!queue.isEmpty() && found.size() < maxLogs) {
            Cell log = queue.poll();
            found.add(log);
            for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                Cell next = log.offset(dx, dy, dz);
                if (Math.abs(next.x() - base.x()) > maxSpread || Math.abs(next.z() - base.z()) > maxSpread
                    || next.y() < base.y() || next.y() - base.y() > maxHeight || !seen.add(next)) continue;
                if (isLog.test(next)) queue.add(next);
            }
        }
        Collections.reverse(found);
        return found;
    }

    /**
     * Foliage connected to the given logs through foliage, breadth-first over the six faces, at most
     * {@code maxDepth} steps from a log and at most {@code max} cells, nearest first.
     */
    public static List<Cell> foliage(List<Cell> logs, Predicate<Cell> isFoliage, int maxDepth, int max) {
        if (maxDepth < 1 || max < 1) throw new IllegalArgumentException("Invalid foliage bounds");
        List<Cell> found = new ArrayList<>();
        Set<Cell> seen = new HashSet<>(logs);
        ArrayDeque<Cell> frontier = new ArrayDeque<>(logs);
        for (int depth = 1; depth <= maxDepth && !frontier.isEmpty(); depth++) {
            ArrayDeque<Cell> next = new ArrayDeque<>();
            for (Cell from : frontier) {
                for (Cell side : faces(from)) {
                    if (!seen.add(side) || !isFoliage.test(side)) continue;
                    found.add(side);
                    if (found.size() >= max) return found;
                    next.add(side);
                }
            }
            frontier = next;
        }
        return found;
    }

    private static List<Cell> faces(Cell cell) {
        return List.of(cell.offset(1, 0, 0), cell.offset(-1, 0, 0), cell.offset(0, 1, 0),
            cell.offset(0, -1, 0), cell.offset(0, 0, 1), cell.offset(0, 0, -1));
    }

    /** True if any log has foliage on one of its six faces; guards against felling log buildings. */
    public static boolean touchesFoliage(List<Cell> logs, Predicate<Cell> isFoliage) {
        for (Cell log : logs) {
            if (isFoliage.test(log.offset(1, 0, 0)) || isFoliage.test(log.offset(-1, 0, 0))
                || isFoliage.test(log.offset(0, 1, 0)) || isFoliage.test(log.offset(0, -1, 0))
                || isFoliage.test(log.offset(0, 0, 1)) || isFoliage.test(log.offset(0, 0, -1))) return true;
        }
        return false;
    }
}
