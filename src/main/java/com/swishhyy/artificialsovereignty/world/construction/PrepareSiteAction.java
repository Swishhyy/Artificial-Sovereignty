package com.swishhyy.artificialsovereignty.world.construction;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.construction.ConstructionProject;
import com.swishhyy.artificialsovereignty.construction.ConstructionProject.Target;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.BedBlock;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * prepare_site: terrain work before building. First clears the site, highest block first: design
 * positions holding another block, and other solid blocks in a footprint column between the column's
 * lowest and highest design block (beds, containers and other blocks site work may not break are left).
 * Then, when given fill blocks, fills foundation gaps from the ground up: under every column of the
 * design's lowest layer, or under every column of a path project. One block per step, real drops and
 * real items, inside the claim only.
 */
public final class PrepareSiteAction implements WorldAction {
    /** Deepest foundation hole filled under a column; deeper gaps need a redesign or a lower site. */
    static final int MAX_FILL_DEPTH = 8;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        ConstructionProject project = Sites.project(context, args);
        if (project == null) return Outcome.FAILURE;
        if (project.demolishing) return fail(context, "Project " + project.id + " is being demolished.");
        ServerLevel level = context.level();
        Map<Long, Target> design = new HashMap<>();
        Map<Long, int[]> spans = new HashMap<>();
        // Upper door halves and bed heads belong to the design too and are never cleared.
        Set<Long> keep = new HashSet<>();
        for (Target target : project.targets()) {
            BlockPos pos = ProjectSurvey.pos(target);
            design.put(pos.asLong(), target);
            keep.add(pos.asLong());
            BlockItem item = Sites.projectItem(target.item());
            BlockPos second = item == null ? null : BlockPlacer.secondHalf(BlockPlacer.oriented(item, target.facing()), pos);
            if (second != null) keep.add(second.asLong());
            spans.merge(column(target.x(), target.z()), new int[] {target.y(), target.y()},
                (a, b) -> new int[] {Math.min(a[0], b[0]), Math.max(a[1], b[1])});
        }
        boolean unloaded = false;
        BlockPos clear = null;
        for (var span : spans.entrySet()) {
            int x = (int) (span.getKey() >> 32), z = (int) (long) span.getKey();
            for (int y = span.getValue()[1]; y >= span.getValue()[0]; y--) {
                BlockPos pos = new BlockPos(x, y, z);
                if (!GatheringSupport.loaded(level, pos)) {
                    unloaded = true;
                    break;
                }
                Target target = design.get(pos.asLong());
                boolean wrong = target == null ? clearable(context, level, pos, keep)
                    : ProjectSurvey.isObstructed(level, target) && !ProjectSurvey.isPlaced(level, target);
                if (wrong && (clear == null || y > clear.getY())) clear = pos;
            }
        }
        if (clear != null) {
            if (!SiteMining.mineable(context, clear))
                return fail(context, "Design position " + clear.toShortString() + " of " + project.id + " is blocked by a block site work may not break.");
            Outcome mined = SiteMining.step(context, clear);
            return mined == Outcome.FAILURE ? mined : Outcome.RUNNING;
        }
        int lowestLayer = spans.values().stream().mapToInt(span -> span[0]).min().orElse(0);
        BlockPos fill = null;
        String tooDeep = null;
        int gaps = 0;
        for (var span : spans.entrySet()) {
            if (project.path == null && span.getValue()[0] != lowestLayer) continue;
            int x = (int) (span.getKey() >> 32), z = (int) (long) span.getKey();
            BlockPos hole = lowestHole(level, new BlockPos(x, span.getValue()[0] - 1, z), keep);
            if (hole == null) continue;
            if (hole.getY() == Integer.MIN_VALUE) {
                unloaded = true;
                continue;
            }
            gaps++;
            if (span.getValue()[0] - 1 - hole.getY() >= MAX_FILL_DEPTH) tooDeep = x + "," + z;
            else if (fill == null) fill = hole;
        }
        if (unloaded) return fail(context, "Part of the site of " + project.id + " is unloaded.");
        if (gaps == 0) return Outcome.SUCCESS;
        String fillItem = args.get("fill");
        if (fillItem == null) {
            context.report().accept("Site of " + project.id + " is clear; " + gaps + " foundation columns are left unfilled (no fill given).");
            return Outcome.SUCCESS;
        }
        if (fill == null)
            return fail(context, "Foundation of " + project.id + " at " + tooDeep + " is more than " + MAX_FILL_DEPTH
                + " blocks above the ground; move or redesign the project.");
        BlockItem item = Sites.singleBlockItem(fillItem);
        if (item == null || Sites.falls(item) || !item.getBlock().defaultBlockState().isCollisionShapeFullBlock(level, fill))
            return fail(context, "fill=" + fillItem + " must be a full, non-falling block item such as dirt or cobblestone.");
        Outcome placed = BlockPlacer.place(context, fill, item, null);
        if (placed != Outcome.SUCCESS) return placed;
        context.citizen().actionTicks = 0;
        return Outcome.RUNNING;
    }

    /** A solid non-design block that site work may break; beds stay, someone may sleep there. */
    private static boolean clearable(ActionContext context, ServerLevel level, BlockPos pos, Set<Long> keep) {
        return ProjectSurvey.solid(level, pos) && !keep.contains(pos.asLong())
            && !(level.getBlockState(pos).getBlock() instanceof BedBlock) && SiteMining.mineable(context, pos);
    }

    /**
     * The lowest open cell of the gap under a column's lowest design block (the cell resting on solid
     * ground), null when that block already has solid ground under it, a y of Integer.MIN_VALUE when
     * unloaded, and the cell MAX_FILL_DEPTH below the top when no ground was found within reach.
     */
    private static BlockPos lowestHole(ServerLevel level, BlockPos top, Set<Long> design) {
        if (!GatheringSupport.loaded(level, top)) return new BlockPos(top.getX(), Integer.MIN_VALUE, top.getZ());
        if (ProjectSurvey.solid(level, top) || design.contains(top.asLong())) return null;
        BlockPos cell = top;
        for (int depth = 0; depth < MAX_FILL_DEPTH; depth++) {
            BlockPos below = cell.below();
            if (!GatheringSupport.loaded(level, below)) return new BlockPos(top.getX(), Integer.MIN_VALUE, top.getZ());
            if (ProjectSurvey.solid(level, below)) return cell;
            cell = below;
        }
        return cell;
    }

    private static long column(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    private static Outcome fail(ActionContext context, String reason) {
        context.report().accept(reason);
        return Outcome.FAILURE;
    }
}
