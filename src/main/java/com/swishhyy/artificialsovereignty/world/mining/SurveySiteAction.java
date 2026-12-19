package com.swishhyy.artificialsovereignty.world.mining;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.navigation.FeatureKind;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import java.util.Map;

/**
 * survey_site: counts the site's resource blocks the surveyor can see (an exposed face) around it,
 * records the count on the site and marks it depleted when none are visible.
 */
public final class SurveySiteAction implements WorldAction {
    static final int SURVEY_RADIUS = 8;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        String name = args.get("site");
        if (name == null) throw new IllegalArgumentException("survey_site needs site=<name>");
        ExtractionSites.Site site = ExtractionSites.of(context.kingdom()).get(name);
        if (site == null) throw new IllegalArgumentException("Unknown site " + name);
        if (site.status == ExtractionSites.Status.ABANDONED) throw new IllegalArgumentException("Site " + name + " is abandoned");
        ShaftAction.near(context, name, site);
        ServerLevel level = context.level();
        BlockPos origin = context.actor().blockPosition();
        int visible = 0;
        for (BlockPos probe : BlockPos.betweenClosed(origin.offset(-SURVEY_RADIUS, -SURVEY_RADIUS, -SURVEY_RADIUS),
                origin.offset(SURVEY_RADIUS, SURVEY_RADIUS, SURVEY_RADIUS))) {
            if (!GatheringSupport.loaded(level, probe)) continue;
            String id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(probe).getBlock()).toString();
            if (site.matches(id, FeatureKind.classify(id) == FeatureKind.ORE) && exposed(level, probe)) visible++;
        }
        ExtractionSites.recordSurvey(site, visible, GatheringSupport.day(level));
        context.report().accept("Survey of site " + name + ": " + visible + " exposed " + (site.resource == null ? "ore" : site.resource)
            + " blocks visible; site is " + site.status.label() + ".");
        return Outcome.SUCCESS;
    }

    private static boolean exposed(ServerLevel level, BlockPos pos) {
        for (Direction direction : Direction.values()) {
            BlockPos side = pos.relative(direction);
            if (level.hasChunkAt(side) && level.getBlockState(side).isAir()) return true;
        }
        return false;
    }
}
