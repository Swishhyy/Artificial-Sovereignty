package com.swishhyy.artificialsovereignty.world.construction;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.construction.ConstructionProject;
import com.swishhyy.artificialsovereignty.construction.ConstructionProject.Target;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import java.util.Comparator;
import java.util.Map;

/**
 * demolish_project: takes down a project the King ordered demolished, highest block first, with real
 * drops for the held tool. Only positions holding the design's block are broken. Blocks site work may
 * not break (containers, unbreakable or protected blocks) are left standing and reported. Once nothing
 * breakable is left it removes the project's scaffolding and then the project itself.
 */
public final class DemolishProjectAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        ConstructionProject project = Sites.project(context, args);
        if (project == null) return Outcome.FAILURE;
        if (!project.demolishing)
            return fail(context, "Project " + project.id + " is not ordered demolished; the King orders it with projects.demolish.");
        ServerLevel level = context.level();
        boolean unloaded = false;
        int kept = 0;
        Target highest = null;
        for (Target target : project.targets()) {
            BlockPos pos = ProjectSurvey.pos(target);
            if (!GatheringSupport.loaded(level, pos)) unloaded = true;
            else if (!ProjectSurvey.isPlaced(level, target)) continue;
            else if (!SiteMining.mineable(context, pos)) kept++;
            else if (highest == null || Comparator.comparingInt(Target::y).thenComparingInt(Target::index).compare(target, highest) > 0)
                highest = target;
        }
        if (highest != null) {
            Outcome mined = SiteMining.step(context, ProjectSurvey.pos(highest));
            return mined == Outcome.FAILURE ? mined : Outcome.RUNNING;
        }
        if (unloaded) return fail(context, "Part of project " + project.id + " is unloaded; demolition waits until it is loaded.");
        Outcome scaffold = ScaffoldWork.dismantle(context, project);
        if (scaffold != Outcome.SUCCESS) return scaffold;
        context.kingdom().construction.projects.remove(project.id);
        context.report().accept("Project " + project.id + " is demolished and removed"
            + (kept == 0 ? "." : "; " + kept + " blocks site work may not break (containers or protected blocks) were left standing."));
        return Outcome.SUCCESS;
    }

    private static Outcome fail(ActionContext context, String reason) {
        context.report().accept(reason);
        return Outcome.FAILURE;
    }
}
