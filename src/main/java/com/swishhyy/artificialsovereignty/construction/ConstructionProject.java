package com.swishhyy.artificialsovereignty.construction;

import com.swishhyy.artificialsovereignty.behavior.Blueprint;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * A blueprint ordered at a fixed site. The expanded design is copied at creation, so republishing the
 * blueprint never reshapes a project; only an explicit revise or extend order does. Progress comes only
 * from surveying real blocks.
 */
public final class ConstructionProject {
    public String id;
    public Blueprint blueprint;
    public int x, y, z;
    public String dimension;
    public int rotation;
    public String mirror = "none";
    /** Optional registered storage near the site that builders fetch materials from. */
    public String storage;
    public long createdDay;
    public int placed;
    public int obstructed;
    public Map<String, Integer> missing = new TreeMap<>();
    public long surveyedDay = -1;
    /** Set the first time every block is in place; stays set so later damage is reported as repairs. */
    public boolean complete;
    /** Saved since leases use game time; null in older saves. */
    private BlockReservations reservations;
    /** The King's label for what the structure is for, and the citizen UUID or department it belongs to; optional. */
    public String purpose;
    public String owner;
    /** District or lot the project must stay inside; optional. */
    public String zone;
    /** Absolute [x,y,z] waypoints of a line project (road, wall, bridge); null for a placed building. */
    public List<int[]> path;
    /** Set by a demolish order: builders stop and demolish_project takes the structure down. */
    public boolean demolishing;
    /** Scaffold blocks (BlockPos longs) builders placed and must remove again; null when none. */
    public List<Long> temporary;
    /** Last site analysis: ground height range under the footprint and columns lacking a foundation. */
    public int groundMin, groundMax, foundationGaps;
    public boolean groundSurveyed;

    /** One absolute position of the project with the item and oriented facing it needs. */
    public record Target(int index, int x, int y, int z, String item, String facing) {}

    public ConstructionProject() {}

    public ConstructionProject(String id, Blueprint blueprint, int x, int y, int z, String dimension,
                               Orientation orientation, String storage, long day) {
        this.id = id;
        this.blueprint = blueprint;
        this.x = x;
        this.y = y;
        this.z = z;
        this.dimension = dimension;
        this.rotation = orientation.rotation();
        this.mirror = orientation.mirror();
        this.storage = storage;
        this.createdDay = day;
        this.missing.putAll(Materials.of(blueprint.blocks()));
    }

    /** Replaces the design (revise/extend); placed blocks are re-counted by the next survey. */
    public void redesign(Blueprint design) {
        blueprint = design;
        complete = false;
        reservations = null;
        missing = new TreeMap<>(Materials.of(design.blocks()));
        surveyedDay = -1;
    }

    public List<Long> temporary() {
        if (temporary == null) temporary = new ArrayList<>();
        return temporary;
    }

    /** Distinct x,z columns of the footprint with the lowest design y in each. */
    public Map<Long, Integer> footprint() {
        Map<Long, Integer> lowest = new java.util.LinkedHashMap<>();
        for (Target target : targets())
            lowest.merge(((long) target.x() << 32) | (target.z() & 0xFFFFFFFFL), target.y(), Math::min);
        return lowest;
    }

    public Orientation orientation() {
        return new Orientation(rotation, mirror);
    }

    public int total() {
        return blueprint.blocks().size();
    }

    public List<Target> targets() {
        Orientation orientation = orientation();
        List<Target> targets = new ArrayList<>();
        List<Blueprint.Placement> blocks = blueprint.blocks();
        for (int index = 0; index < blocks.size(); index++) {
            Blueprint.Placement block = blocks.get(index);
            int[] offset = orientation.offset(block.x(), block.z());
            targets.add(new Target(index, x + offset[0], y + block.y(), z + offset[1], block.item(),
                orientation.facing(block.facing() == null ? "north" : block.facing())));
        }
        return targets;
    }

    /** Records which positions hold their block and which are blocked by something else. */
    public void recordSurvey(Predicate<Target> isPlaced, Predicate<Target> isObstructed, long day) {
        int placedCount = 0;
        int obstructedCount = 0;
        Map<String, Integer> needed = new TreeMap<>();
        for (Target target : targets()) {
            if (isPlaced.test(target)) {
                placedCount++;
                continue;
            }
            needed.merge(Materials.key(target.item()), 1, Integer::sum);
            if (isObstructed.test(target)) obstructedCount++;
        }
        placed = placedCount;
        obstructed = obstructedCount;
        missing = needed;
        surveyedDay = day;
        if (placed == total()) complete = true;
    }

    public BlockReservations reservations() {
        if (reservations == null) reservations = new BlockReservations();
        return reservations;
    }

    public String summary() {
        StringBuilder text = new StringBuilder(id).append(" [").append(blueprint.id()).append(" at ")
            .append(x).append(',').append(y).append(',').append(z);
        if (rotation != 0) text.append(" rotation ").append(rotation);
        if (!mirror.equals("none")) text.append(" mirror ").append(mirror);
        if (storage != null) text.append(" storage ").append(storage);
        if (path != null) text.append(" path of ").append(path.size()).append(" waypoints");
        if (purpose != null) text.append(" purpose ").append(purpose);
        if (owner != null) text.append(" owner ").append(owner);
        if (zone != null) text.append(" zone ").append(zone);
        text.append("] ");
        if (demolishing) text.append("DEMOLISHING, ");
        if (temporary != null && !temporary.isEmpty()) text.append(temporary.size()).append(" scaffold blocks standing, ");
        if (groundSurveyed) {
            text.append("ground y ").append(groundMin).append("..").append(groundMax);
            if (foundationGaps > 0) text.append(", ").append(foundationGaps).append(" columns lack a foundation");
            text.append(", ");
        }
        if (surveyedDay < 0) return text.append("not surveyed yet (site unloaded), needs ").append(missing).toString();
        int absent = total() - placed;
        if (complete) text.append(absent == 0 ? "complete" : "complete, " + absent + " blocks need repair");
        else text.append(placed).append('/').append(total()).append(" placed");
        if (obstructed > 0) text.append(", ").append(obstructed).append(" positions blocked by other blocks");
        if (absent > 0) text.append(", needs ").append(missing);
        return text.append(" (surveyed day ").append(surveyedDay).append(')').toString();
    }
}
