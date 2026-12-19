package com.swishhyy.artificialsovereignty.world.construction;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.construction.ConstructionProject;
import com.swishhyy.artificialsovereignty.construction.ConstructionSettings;
import com.swishhyy.artificialsovereignty.construction.Scaffolding;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Builds and later removes a project's bounded temporary scaffold ramp (see {@link Scaffolding}). */
final class ScaffoldWork {
    /** How far down a ramp's start column is searched for standable ground. */
    private static final int MAX_DROP = 16;
    private static final int REACH_CELLS = (int) Math.ceil(GatheringSupport.REACH);

    private ScaffoldWork() {}

    /** Whether some standable cell (two open cells on a solid block) lies within reach of the position. */
    static boolean reachable(ActionContext context, BlockPos pos) {
        if (GatheringSupport.near(context, pos, GatheringSupport.REACH)) return true;
        ServerLevel level = context.level();
        for (BlockPos cell : BlockPos.betweenClosed(pos.offset(-REACH_CELLS, -REACH_CELLS, -REACH_CELLS), pos.offset(REACH_CELLS, REACH_CELLS, REACH_CELLS))) {
            if (cell.distToCenterSqr(pos.getX() + .5, pos.getY() + .5 - .5, pos.getZ() + .5) > GatheringSupport.REACH * GatheringSupport.REACH) continue;
            if (standable(level, cell)) return true;
        }
        return false;
    }

    /** Places the next ramp block towards an unreachable position; RUNNING while working, FAILURE with a report. */
    static Outcome extend(ActionContext context, ConstructionProject project, BlockPos target, String scaffoldItem) {
        int limit = ConstructionSettings.active().maxScaffoldBlocks();
        if (scaffoldItem == null || limit == 0)
            return fail(context, "Position " + target.toShortString() + " of project " + project.id + " is out of reach"
                + (limit == 0 ? " and the server disables scaffolding." : "; give build_project scaffold=<full block item> to build a temporary ramp."));
        BlockItem item = Sites.singleBlockItem(scaffoldItem);
        if (item == null || item.getBlock() instanceof FallingBlock
            || !item.getBlock().defaultBlockState().isCollisionShapeFullBlock(context.level(), target))
            return fail(context, "scaffold=" + scaffoldItem + " must be a full, non-falling block such as dirt or cobblestone.");
        List<int[]> ramp = Scaffolding.ramp(target.getX(), target.getY(), target.getZ(), cells(context, project), limit);
        if (ramp.isEmpty())
            return fail(context, "No room for a scaffold ramp of at most " + limit + " blocks to reach " + target.toShortString() + ".");
        long needed = ramp.stream().filter(cell -> !project.temporary().contains(BlockPos.asLong(cell[0], cell[1], cell[2]))).count();
        if (project.temporary().size() + needed > limit)
            return fail(context, "Project " + project.id + " would need " + (project.temporary().size() + needed)
                + " scaffold blocks; the server allows " + limit + ".");
        for (int[] cell : ramp) {
            BlockPos pos = new BlockPos(cell[0], cell[1], cell[2]);
            if (project.temporary().contains(pos.asLong())) continue;
            if (PhysicalInventory.count(context.actor().getInventory(), item) < 1)
                return fail(context, "Not carrying " + scaffoldItem + " for scaffolding.");
            Outcome placed = BlockPlacer.place(context, pos, item, null);
            if (placed == Outcome.SUCCESS) {
                project.temporary().add(pos.asLong());
                context.citizen().actionTicks = 0;
                return Outcome.RUNNING;
            }
            return placed;
        }
        return Outcome.RUNNING;
    }

    /** Mines the project's scaffold blocks, highest first; SUCCESS once none is left standing. */
    static Outcome dismantle(ActionContext context, ConstructionProject project) {
        if (project.temporary == null || project.temporary.isEmpty()) return Outcome.SUCCESS;
        ServerLevel level = context.level();
        project.temporary.sort(Comparator.comparingInt((Long cell) -> BlockPos.of(cell).getY()).reversed());
        while (!project.temporary.isEmpty()) {
            BlockPos pos = BlockPos.of(project.temporary.getFirst());
            if (GatheringSupport.loaded(level, pos) && BlockPlacer.replaceable(level, pos)) {
                project.temporary.removeFirst();
                continue;
            }
            Outcome mined = SiteMining.step(context, pos);
            if (mined == Outcome.SUCCESS) project.temporary.removeFirst();
            return mined == Outcome.FAILURE ? Outcome.FAILURE : Outcome.RUNNING;
        }
        return Outcome.SUCCESS;
    }

    private static Scaffolding.Cells cells(ActionContext context, ConstructionProject project) {
        ServerLevel level = context.level();
        Set<Long> design = new HashSet<>();
        project.targets().forEach(target -> design.add(ProjectSurvey.pos(target).asLong()));
        return new Scaffolding.Cells() {
            @Override public boolean free(int x, int y, int z) {
                BlockPos pos = new BlockPos(x, y, z);
                return GatheringSupport.loaded(level, pos) && context.mayEdit().test(pos) && BlockPlacer.replaceable(level, pos)
                    && !design.contains(pos.asLong());
            }

            @Override public boolean scaffold(int x, int y, int z) {
                return project.temporary().contains(BlockPos.asLong(x, y, z)) && !BlockPlacer.replaceable(level, new BlockPos(x, y, z));
            }

            @Override public int standY(int x, int z, int fromY) {
                for (int y = fromY; y > fromY - MAX_DROP; y--)
                    if (standable(level, new BlockPos(x, y, z))) return y;
                return Integer.MIN_VALUE;
            }
        };
    }

    private static boolean standable(ServerLevel level, BlockPos feet) {
        if (!GatheringSupport.loaded(level, feet.below()) || !GatheringSupport.loaded(level, feet.above())) return false;
        BlockState ground = level.getBlockState(feet.below());
        return ground.isFaceSturdy(level, feet.below(), net.minecraft.core.Direction.UP)
            && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
            && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty();
    }

    private static Outcome fail(ActionContext context, String reason) {
        context.report().accept(reason);
        return Outcome.FAILURE;
    }
}
