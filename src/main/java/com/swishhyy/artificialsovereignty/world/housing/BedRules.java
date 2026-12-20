package com.swishhyy.artificialsovereignty.world.housing;

import com.swishhyy.artificialsovereignty.world.gathering.Cell;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Evaluates one bed against {@link BedRequirements} through a {@link BlockView}. Dimension, ownership
 * and reachability need the kingdom and pathfinding, so callers check those separately.
 */
public final class BedRules {
    /** Beds are searched in this box around the King (recruitment) or a homeless citizen (rehousing). */
    public static final int SEARCH_RADIUS = 12;
    public static final int SEARCH_HEIGHT = 5;
    /** Interior air is counted only this far from the bed, which bounds the flood fill. */
    static final int INTERIOR_RADIUS = 8;
    /** Cells an entrance search may visit, which bounds it well below the full interior box. */
    static final int MAX_ENTRANCE_CELLS = 2048;
    private static final List<Cell> NEIGHBOURS = List.of(new Cell(1, 0, 0), new Cell(-1, 0, 0),
        new Cell(0, 1, 0), new Cell(0, -1, 0), new Cell(0, 0, 1), new Cell(0, 0, -1));

    private BedRules() {}

    /** The head half of a foot half, or null when the cell is not a bed foot. */
    public static Cell head(BlockView view, Cell foot) {
        BlockView.Bed bed = view.loaded(foot) ? view.bed(foot) : null;
        return bed == null || bed.head() ? null : foot.offset(bed.facingX(), 0, bed.facingZ());
    }

    /** The first problem with the bed whose foot is at {@code foot}, or null if it is valid. */
    public static BedProblem evaluate(BlockView view, Cell foot, BedRequirements requirements, boolean checkOccupancy) {
        if (!view.loaded(foot)) return BedProblem.UNLOADED;
        BlockView.Bed footBed = view.bed(foot);
        if (footBed == null || footBed.head()) return BedProblem.MISSING;
        Cell head = foot.offset(footBed.facingX(), 0, footBed.facingZ());
        if (!view.loaded(head)) return BedProblem.UNLOADED;
        BlockView.Bed headBed = view.bed(head);
        if (headBed == null || !headBed.head() || headBed.facingX() != footBed.facingX()
            || headBed.facingZ() != footBed.facingZ()) return BedProblem.BROKEN_HALVES;
        if (view.blockLight(foot) < requirements.minimumLight()) return BedProblem.TOO_DARK;
        List<Cell> halves = List.of(foot, head);
        if (requirements.safety()) {
            BedProblem unsafe = safety(view, halves, checkOccupancy && (footBed.occupied() || headBed.occupied()), requirements.hazardRadius());
            if (unsafe != null) return unsafe;
        }
        if (requirements.roofHeight() > 0)
            for (Cell half : halves) if (!roofed(view, half, requirements.roofHeight())) return BedProblem.NO_ROOF;
        if (requirements.enclosure())
            for (Cell half : halves) if (view.skyVisible(half.offset(0, 1, 0))) return BedProblem.EXPOSED;
        if (requirements.minInteriorAir() > 0 && interiorAir(view, halves, requirements.minInteriorAir()) < requirements.minInteriorAir())
            return BedProblem.CRAMPED;
        if (requirements.entrance() && !reachesOutside(view, halves)) return BedProblem.NO_ENTRANCE;
        return null;
    }

    private static BedProblem safety(BlockView view, List<Cell> halves, boolean occupied, int hazardRadius) {
        for (Cell half : halves) {
            Cell below = half.offset(0, -1, 0);
            Cell above = half.offset(0, 1, 0);
            if (!view.loaded(below) || !view.loaded(above)) return BedProblem.UNLOADED;
            if (!view.solid(below)) return BedProblem.NO_SUPPORT;
            if (!view.air(above)) return BedProblem.OBSTRUCTED;
        }
        if (occupied) return BedProblem.OCCUPIED;
        for (Cell half : halves)
            for (int dx = -hazardRadius; dx <= hazardRadius; dx++)
                for (int dy = -hazardRadius; dy <= hazardRadius; dy++)
                    for (int dz = -hazardRadius; dz <= hazardRadius; dz++) {
                        Cell probe = half.offset(dx, dy, dz);
                        if (!view.loaded(probe)) return BedProblem.UNLOADED;
                        if (view.hazard(probe)) return BedProblem.HAZARD;
                    }
        return null;
    }

    private static boolean roofed(BlockView view, Cell half, int height) {
        for (int dy = 1; dy <= height; dy++) {
            Cell probe = half.offset(0, dy, 0);
            if (view.loaded(probe) && view.solid(probe)) return true;
        }
        return false;
    }

    /**
     * Whether walkable space (air, doors, fence gates) above the bed connects to a cell that sees the sky
     * or to the edge of the searched box. Unloaded cells count as closed, so an unloaded exit is not assumed.
     */
    static boolean reachesOutside(BlockView view, List<Cell> halves) {
        Set<Cell> seen = new HashSet<>();
        ArrayDeque<Cell> open = new ArrayDeque<>();
        for (Cell half : halves) {
            Cell start = half.offset(0, 1, 0);
            if (view.loaded(start) && view.passable(start) && seen.add(start)) open.add(start);
        }
        Cell origin = halves.getFirst();
        while (!open.isEmpty() && seen.size() < MAX_ENTRANCE_CELLS) {
            Cell cell = open.removeFirst();
            if (view.skyVisible(cell) || Math.abs(cell.x() - origin.x()) == INTERIOR_RADIUS
                || Math.abs(cell.z() - origin.z()) == INTERIOR_RADIUS) return true;
            for (Cell step : NEIGHBOURS) {
                Cell next = cell.offset(step.x(), step.y(), step.z());
                if (Math.abs(next.y() - origin.y()) > INTERIOR_RADIUS || seen.contains(next) || !view.loaded(next) || !view.passable(next)) continue;
                seen.add(next);
                open.add(next);
            }
        }
        return false;
    }

    /** Connected air cells starting above the bed, counted up to {@code limit}. */
    static int interiorAir(BlockView view, List<Cell> halves, int limit) {
        Set<Cell> seen = new HashSet<>();
        ArrayDeque<Cell> open = new ArrayDeque<>();
        for (Cell half : halves) {
            Cell start = half.offset(0, 1, 0);
            if (view.loaded(start) && view.air(start) && seen.add(start)) open.add(start);
        }
        Cell origin = halves.getFirst();
        while (!open.isEmpty() && seen.size() < limit) {
            Cell cell = open.removeFirst();
            for (Cell step : NEIGHBOURS) {
                Cell next = cell.offset(step.x(), step.y(), step.z());
                if (Math.abs(next.x() - origin.x()) > INTERIOR_RADIUS || Math.abs(next.y() - origin.y()) > INTERIOR_RADIUS
                    || Math.abs(next.z() - origin.z()) > INTERIOR_RADIUS) continue;
                if (seen.contains(next) || !view.loaded(next) || !view.air(next)) continue;
                seen.add(next);
                open.add(next);
            }
        }
        return Math.min(seen.size(), limit);
    }
}
