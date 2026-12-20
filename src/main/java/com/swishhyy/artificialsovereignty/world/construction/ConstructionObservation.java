package com.swishhyy.artificialsovereignty.world.construction;

import com.swishhyy.artificialsovereignty.construction.ConstructionProject;
import com.swishhyy.artificialsovereignty.construction.ConstructionSettings;
import com.swishhyy.artificialsovereignty.construction.Materials;
import com.swishhyy.artificialsovereignty.world.observation.ObservationContext;

/** Observation sections for the kingdom's own designs, projects and storage. */
public final class ConstructionObservation {
    public static final int MAX_PROJECT_CHARACTERS = 1500;
    public static final int MAX_MATERIAL_CHARACTERS = 1200;
    public static final int MAX_STORAGE_CHARACTERS = 1200;
    public static final int MAX_SETTLEMENT_CHARACTERS = 1200;

    private ConstructionObservation() {}

    /** Re-surveys sites that are fully loaded; others report their last survey and its day. */
    public static String projects(ObservationContext context) {
        var construction = context.kingdom().construction;
        if (construction == null || construction.projects.isEmpty()) return "";
        for (ConstructionProject project : construction.projects.values()) {
            var level = Sites.level(context.server(), project.dimension);
            if (level != null && ProjectSurvey.survey(level, project, context.day())) ProjectSurvey.analyzeGround(level, project);
        }
        return construction.summary();
    }

    /** Outposts, zones and the server's outpost limits. */
    public static String settlement(ObservationContext context) {
        var construction = context.kingdom().construction;
        var limits = ConstructionSettings.active();
        String plan = construction == null ? "" : construction.settlementSummary();
        if (plan.isEmpty() && limits.maxOutposts() == 0) return "";
        return plan + "server limits: " + limits.maxOutposts() + " outposts, radius up to " + limits.maxOutpostRadius()
            + ", within " + limits.maxOutpostDistance() + " blocks of your centre";
    }

    public static String blueprintMaterials(ObservationContext context) {
        return Materials.summary(context.kingdom().blueprints);
    }

    public static String storage(ObservationContext context) {
        var construction = context.kingdom().construction;
        return construction == null ? "" : construction.storage().summary(context.day());
    }
}
