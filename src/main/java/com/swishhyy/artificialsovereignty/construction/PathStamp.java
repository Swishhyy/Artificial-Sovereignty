package com.swishhyy.artificialsovereignty.construction;

import com.swishhyy.artificialsovereignty.behavior.Blueprint;
import com.swishhyy.artificialsovereignty.behavior.Blueprint.Placement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Line projects such as roads, walls and bridges: a cross-section design stamped at every block of a
 * path through absolute waypoints. Height is interpolated between waypoints. The cross-section's
 * relative -z points along the direction of travel (rotation follows each segment's main axis), so a
 * design laid out along x is the width of the road. Placements are relative to the first waypoint.
 * The first stamp at a position wins, so corners do not flip between segments. Minecraft-free.
 */
public final class PathStamp {
    public static final int MIN_WAYPOINTS = 2;
    public static final int MAX_WAYPOINTS = 16;
    public static final int MAX_CELLS = 512;

    private PathStamp() {}

    public static Blueprint stamp(Blueprint section, List<int[]> waypoints) {
        if (waypoints.size() < MIN_WAYPOINTS || waypoints.size() > MAX_WAYPOINTS)
            throw new IllegalArgumentException("path needs " + MIN_WAYPOINTS + "-" + MAX_WAYPOINTS + " waypoints [x,y,z]");
        int[] origin = waypoints.getFirst();
        Map<String, Placement> placed = new LinkedHashMap<>();
        for (Cell cell : cells(waypoints)) {
            Orientation turn = new Orientation(cell.rotation(), "none");
            for (Placement block : section.blocksOrEmpty()) {
                int[] offset = turn.offset(block.x(), block.z());
                int x = cell.x() + offset[0] - origin[0], y = cell.y() + block.y() - origin[1], z = cell.z() + offset[1] - origin[2];
                String facing = block.facing() == null && cell.rotation() == 0 ? null : turn.facing(block.facing() == null ? "north" : block.facing());
                placed.putIfAbsent(x + "," + y + "," + z, new Placement(x, y, z, block.item(), facing));
                if (placed.size() > BlueprintExpansion.MAX_BLOCKS)
                    throw new IllegalArgumentException("path project expands to more than " + BlueprintExpansion.MAX_BLOCKS + " blocks");
            }
        }
        return new Blueprint(section.id(), List.copyOf(placed.values()));
    }

    /** One block of the path's centre line and the rotation of the segment it belongs to. */
    public record Cell(int x, int y, int z, int rotation) {}

    /** Centre-line cells between consecutive waypoints, without repeating shared waypoints. */
    public static List<Cell> cells(List<int[]> waypoints) {
        List<Cell> cells = new ArrayList<>();
        for (int index = 1; index < waypoints.size(); index++) {
            int[] from = waypoints.get(index - 1), to = waypoints.get(index);
            int dx = to[0] - from[0], dz = to[2] - from[2];
            int steps = Math.max(Math.abs(dx), Math.abs(dz));
            if (steps == 0) throw new IllegalArgumentException("path waypoints " + index + " and " + (index - 1) + " share a column");
            int rotation = Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? 90 : 270) : (dz > 0 ? 180 : 0);
            for (int step = index == 1 ? 0 : 1; step <= steps; step++) {
                cells.add(new Cell(from[0] + Math.round((float) dx * step / steps), from[1] + Math.round((float) (to[1] - from[1]) * step / steps),
                    from[2] + Math.round((float) dz * step / steps), rotation));
                if (cells.size() > MAX_CELLS) throw new IllegalArgumentException("path is longer than " + MAX_CELLS + " blocks");
            }
        }
        return cells;
    }
}
