package com.swishhyy.artificialsovereignty.world.construction;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.construction.ConstructionProject;
import com.swishhyy.artificialsovereignty.construction.ConstructionProject.Target;
import com.swishhyy.artificialsovereignty.construction.Materials;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import com.swishhyy.artificialsovereignty.world.logistics.StorageAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * build_project / repair_project: place the project's missing blocks one per step from real inventory,
 * lowest layer first. Each builder reserves the position it works on, so several builders share a site
 * without collisions. A builder without the needed item fetches it from the project's storage when one is
 * set. Positions out of reach get a temporary scaffold ramp when scaffold=<block> is given; the ramp is
 * mined again once the project is complete. Runs until nothing is left for this builder.
 */
public final class ProjectWorkAction implements WorldAction {
    /** Most items of one kind a builder fetches from the project's storage per trip. */
    static final int FETCH_LIMIT = 16;
    private final boolean repair;

    public ProjectWorkAction(boolean repair) {
        this.repair = repair;
    }

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        ConstructionProject project = Sites.project(context, args);
        if (project == null) return Outcome.FAILURE;
        String id = project.id;
        ServerLevel level = context.level();
        if (project.demolishing) return fail(context, "Project " + id + " is being demolished; use demolish_project.");
        if (repair && !project.complete) return fail(context, "Project " + id + " is still under construction; use build_project.");
        if (!repair && project.complete) return ScaffoldWork.dismantle(context, project);
        String holder = context.actor().getStringUUID();
        boolean surveyed = ProjectSurvey.survey(level, project, StorageAccess.day(context));
        List<Target> targets = project.targets();
        List<Target> open = new ArrayList<>();
        int forbidden = 0;
        for (Target target : targets) {
            BlockPos pos = ProjectSurvey.pos(target);
            BlockItem item = Sites.projectItem(target.item());
            // Unsupported positions wait for the blocks below or beside them instead of stalling the queue.
            if (item == null || !GatheringSupport.loaded(level, pos) || ProjectSurvey.isPlaced(level, target)
                || ProjectSurvey.isObstructed(level, target) || !BlockPlacer.canStand(level, pos, item, target.facing())) continue;
            // Positions in a protected area or another claim are skipped, not retried forever.
            if (context.mayEdit().test(pos)) open.add(target);
            else forbidden++;
        }
        if (open.isEmpty()) {
            project.reservations().release(holder);
            if (surveyed && project.placed == project.total()) return ScaffoldWork.dismantle(context, project);
            return fail(context, "Project " + id + " has no buildable position left: the rest is blocked, unsupported or unloaded"
                + (forbidden > 0 ? ", and " + forbidden + " open positions lie where the kingdom may not build (protected area or another claim)" : "")
                + ". prepare_site clears obstructions and fills foundations.");
        }
        open.sort(BuildOrder.carriedFirst(item -> PhysicalInventory.count(context.actor().getInventory(), Sites.projectItem(item)) > 0));
        int index = project.reservations().reserve(holder, open.stream().map(Target::index).toList(), context.server().overworld().getGameTime());
        // Other builders hold every open position; their leases end within LEASE_TICKS, below the runtime's step cap.
        if (index < 0) return Outcome.RUNNING;
        Target target = targets.get(index);
        BlockItem item = Sites.projectItem(target.item());
        if (PhysicalInventory.count(context.actor().getInventory(), item) < 1) return fetch(context, project, target, item);
        BlockPos pos = ProjectSurvey.pos(target);
        if (!ScaffoldWork.reachable(context, pos)) {
            Outcome scaffold = ScaffoldWork.extend(context, project, pos, args.get("scaffold"));
            if (scaffold == Outcome.FAILURE) project.reservations().release(holder);
            return scaffold;
        }
        Outcome placed = BlockPlacer.place(context, pos, item, target.facing());
        if (placed == Outcome.RUNNING) return placed;
        project.reservations().release(holder);
        if (placed == Outcome.FAILURE) return placed;
        context.citizen().actionTicks = 0;
        return Outcome.RUNNING;
    }

    /** Takes up to FETCH_LIMIT of the item from the project's storage; RUNNING while walking or after taking. */
    private static Outcome fetch(ActionContext context, ConstructionProject project, Target target, BlockItem item) {
        String key = Materials.key(target.item());
        if (project.storage == null) {
            project.reservations().release(context.actor().getStringUUID());
            return fail(context, "Builder needs " + key + " for project " + project.id + " and the project has no storage.");
        }
        int wanted = Math.max(1, Math.min(FETCH_LIMIT, project.missing.getOrDefault(key, 1)));
        Outcome taken = StorageAccess.take(context, project.storage, StorageAccess.site(context, project.storage), item, 1, wanted);
        if (taken == Outcome.FAILURE) project.reservations().release(context.actor().getStringUUID());
        return taken == Outcome.SUCCESS ? Outcome.RUNNING : taken;
    }

    private static Outcome fail(ActionContext context, String reason) {
        context.report().accept(reason);
        return Outcome.FAILURE;
    }
}
