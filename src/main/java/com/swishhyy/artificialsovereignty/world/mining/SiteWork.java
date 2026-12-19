package com.swishhyy.artificialsovereignty.world.mining;

import com.swishhyy.artificialsovereignty.navigation.FeatureKind;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;

/** Checks that a citizen may work a named extraction site here, and credits what it takes to the site. */
public final class SiteWork {
    private SiteWork() {}

    /** The active site, if the actor stands within its radius in its dimension; else an actionable exception. */
    public static ExtractionSites.Site check(ActionContext context, String name) {
        return near(context, name, ExtractionSites.of(context.kingdom()).workable(name));
    }

    static ExtractionSites.Site near(ActionContext context, String name, ExtractionSites.Site site) {
        BlockPos feet = context.actor().blockPosition();
        if (!site.dimension.equals(context.level().dimension().identifier().toString())
            || Math.abs(feet.getX() - site.x) > ExtractionSites.SITE_RADIUS || Math.abs(feet.getZ() - site.z) > ExtractionSites.SITE_RADIUS
            || Math.abs(feet.getY() - site.y) > ExtractionSites.SITE_RADIUS)
            throw new IllegalArgumentException("Travel within " + ExtractionSites.SITE_RADIUS + " blocks of site " + name + " first");
        return site;
    }

    /** Credits one removed block to the site; a site forgotten mid-action is simply not credited. */
    public static void record(ActionContext context, String name, String blockId) {
        ExtractionSites.Site site = ExtractionSites.of(context.kingdom()).get(name);
        if (site != null)
            ExtractionSites.recordMined(site, blockId, FeatureKind.classify(blockId) == FeatureKind.ORE, GatheringSupport.day(context.level()));
    }
}
