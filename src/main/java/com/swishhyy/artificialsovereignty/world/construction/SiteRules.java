package com.swishhyy.artificialsovereignty.world.construction;

import com.swishhyy.artificialsovereignty.construction.ConstructionProject;
import com.swishhyy.artificialsovereignty.construction.ConstructionProject.Target;
import com.swishhyy.artificialsovereignty.construction.StructureSupport;
import com.swishhyy.artificialsovereignty.construction.ZoneRules;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Checks a project's site when it is ordered or redesigned: placeable items, claim, zones, other
 * projects' positions, registered storage and beds, and static structural support. Read-only; it
 * tracks the positions of projects accepted so far in the same decision.
 */
final class SiteRules {
    private final DecisionContext context;
    private final KingdomState kingdom;
    private final ServerLevel level;
    private final Map<String, Set<Long>> occupied = new HashMap<>();
    private final Map<Long, String> reserved = new HashMap<>();

    SiteRules(DecisionContext context, KingdomState kingdom) {
        this.context = context;
        this.kingdom = kingdom;
        this.level = Sites.level(context.server(), kingdom.kingDimension);
        if (kingdom.construction != null)
            kingdom.construction.storage().sites.forEach((name, site) -> {
                if (kingdom.kingDimension.equals(site.dimension)) reserved.put(BlockPos.asLong(site.x, site.y, site.z), "storage " + name);
            });
        for (CitizenState worker : kingdom.workers)
            if (worker.bed != null && (worker.bedDimension == null || worker.bedDimension.equals(kingdom.kingDimension)))
                reserved.put(Long.parseLong(worker.bed), "the bed of a citizen");
    }

    void occupy(String id, ConstructionProject project) {
        Set<Long> cells = new HashSet<>();
        for (Target target : project.targets()) {
            BlockPos pos = ProjectSurvey.pos(target);
            cells.add(pos.asLong());
            BlockItem item = Sites.projectItem(target.item());
            BlockPos second = item == null ? null : BlockPlacer.secondHalf(BlockPlacer.oriented(item, target.facing()), pos);
            if (second != null) cells.add(second.asLong());
        }
        occupied.put(id, cells);
    }

    void check(ConstructionProject project) {
        String id = project.id;
        Set<Long> design = new HashSet<>();
        for (Target target : project.targets()) design.add(ProjectSurvey.pos(target).asLong());
        List<StructureSupport.Block> blocks = new ArrayList<>();
        List<int[]> columns = new ArrayList<>();
        for (Target target : project.targets()) {
            BlockPos pos = ProjectSurvey.pos(target);
            BlockItem item = Sites.projectItem(target.item());
            if (item == null)
                throw new IllegalArgumentException("Project " + id + ": " + target.item()
                    + " is not a placeable block projects can build (tall plants and non-blocks are not; doors and beds are)");
            requireFree(id, pos);
            BlockPos second = BlockPlacer.secondHalf(BlockPlacer.oriented(item, target.facing()), pos);
            if (second != null) {
                if (design.contains(second.asLong()))
                    throw new IllegalArgumentException("Project " + id + ": the " + target.item() + " at " + pos.toShortString()
                        + " needs " + second.toShortString() + " for its other half, which the design also uses");
                requireFree(id, second);
                columns.add(new int[] {second.getX(), second.getZ()});
            }
            columns.add(new int[] {pos.getX(), pos.getZ()});
            blocks.add(new StructureSupport.Block(pos.getX(), pos.getY(), pos.getZ(), Sites.falls(item)));
        }
        ZoneRules.check(id, columns, kingdom.construction == null || kingdom.construction.zones == null ? Map.of() : kingdom.construction.zones, project.zone, project.path != null);
        List<StructureSupport.Block> unsupported = StructureSupport.unsupported(blocks, this::groundBelow);
        if (!unsupported.isEmpty()) {
            StructureSupport.Block first = unsupported.getFirst();
            throw new IllegalArgumentException("Project " + id + ": " + unsupported.size() + " blocks could never be supported, e.g. "
                + first.x() + "," + first.y() + "," + first.z() + (first.gravity() ? " (falls without a block below)" : " (not connected to the ground)"));
        }
        occupy(id, project);
    }

    private void requireFree(String id, BlockPos pos) {
        if (!Sites.inClaim(kingdom, context.config(), pos.getX(), pos.getZ()))
            throw new IllegalArgumentException("Project " + id + " reaches " + pos.getX() + "," + pos.getZ() + ", outside your claim and outposts");
        String holder = reserved.get(pos.asLong());
        // A revised or extended project may keep cells it already occupies, such as a bed placed in it that is now in use.
        if (holder != null && !occupied.getOrDefault(id, Set.of()).contains(pos.asLong())) throw new IllegalArgumentException("Project " + id + " would build over " + holder + " at " + pos.toShortString());
        for (var other : occupied.entrySet())
            if (!other.getKey().equals(id) && other.getValue().contains(pos.asLong()))
                throw new IllegalArgumentException("Project " + id + " overlaps project " + other.getKey() + " at " + pos.toShortString());
    }

    private boolean groundBelow(StructureSupport.Block block) {
        BlockPos below = new BlockPos(block.x(), block.y() - 1, block.z());
        return level != null && GatheringSupport.loaded(level, below) && ProjectSurvey.solid(level, below);
    }
}
