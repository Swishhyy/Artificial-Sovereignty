package com.swishhyy.artificialsovereignty.world.observation;

import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import com.swishhyy.artificialsovereignty.world.farming.FoodSection;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Additional labelled sections of a King's observation. Each section must only report what the
 * kingdom has legitimately observed or owns, and is truncated to its character budget.
 */
public final class ObservationSections {
    private record Section(String label, int maxCharacters, Function<ObservationContext, String> renderer) {}

    private static final List<Section> SECTIONS = new ArrayList<>();

    static {
        register("your last rejected decision", 400, context -> context.kingdom().providerUsage == null ? null
            : context.kingdom().providerUsage.lastRejection);
        register("reputation", 1500, context -> context.kingdom().civic().reputation.summary(6, 2));
        register("justice", 1200, context -> context.kingdom().civic().justice.summary(context.day(), 8, 2));
        register("treaties", 2000, context -> context.kingdom().civic().treaties.summary(6));
        register("geography", 1500, context -> GeographyMemory.of(context.kingdom()).render(context.day()));
        register("food", 600, FoodSection::render);
        register("tasks and departments", com.swishhyy.artificialsovereignty.world.management.ManagementObservation.MAX_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.management.ManagementObservation::render);
        register("military", com.swishhyy.artificialsovereignty.world.military.MilitaryObservation.MAX_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.military.MilitaryObservation::render);
        register("succession", com.swishhyy.artificialsovereignty.world.succession.SuccessionObservation.MAX_CHARACTERS,
            context -> com.swishhyy.artificialsovereignty.world.succession.SuccessionObservation.render(context.kingdom()));
        register("construction", com.swishhyy.artificialsovereignty.world.construction.ConstructionObservation.MAX_PROJECT_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.construction.ConstructionObservation::projects);
        register("blueprint materials", com.swishhyy.artificialsovereignty.world.construction.ConstructionObservation.MAX_MATERIAL_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.construction.ConstructionObservation::blueprintMaterials);
        register("storage", com.swishhyy.artificialsovereignty.world.construction.ConstructionObservation.MAX_STORAGE_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.construction.ConstructionObservation::storage);
        register("housing", 1200, context -> context.kingdom().housing().render(context.kingdom().workers));
        register("citizen condition", 900, context -> context.kingdom().housing().conditions);
        register("recalled events", com.swishhyy.artificialsovereignty.memory.KingdomMemory.MAX_RECALL_NOTE,
            context -> context.kingdom().eventMemory().recallNote());
        register("your identity", 1200, context -> context.kingdom().identity == null ? null : context.kingdom().identity.summary());
        register("your open contracts", 1200, context -> context.kingdom().contracts == null ? null
            : context.kingdom().contracts.summary(context.day()));
        register("portals", 800, context -> context.kingdom().portals().render(context.day()));
    }

    private ObservationSections() {}

    private static void register(String label, int maxCharacters, Function<ObservationContext, String> renderer) {
        SECTIONS.add(new Section(label, maxCharacters, renderer));
    }

    /**
     * The same non-empty, truncated sections by label, in order, for the operator panel. The panel may
     * ask while the King is unloaded, so a section that fails is reported as unavailable, not thrown.
     */
    public static java.util.Map<String, String> labelled(ObservationContext context) {
        var sections = new java.util.LinkedHashMap<String, String>();
        for (Section section : SECTIONS) {
            String value;
            try {
                value = section.renderer().apply(context);
            } catch (RuntimeException failure) {
                com.swishhyy.artificialsovereignty.ArtificialSovereignty.LOGGER.warn("Panel could not render section {}", section.label(), failure);
                value = "unavailable: " + failure.getClass().getSimpleName();
            }
            if (value == null || value.isBlank()) continue;
            sections.put(section.label(), value.length() > section.maxCharacters() ? value.substring(0, section.maxCharacters()) : value);
        }
        return sections;
    }

    /** Rendered as "; label: text" pairs; empty sections are omitted. */
    public static String render(ObservationContext context) {
        StringBuilder text = new StringBuilder();
        for (Section section : SECTIONS) {
            String value = section.renderer().apply(context);
            if (value == null || value.isBlank()) continue;
            if (value.length() > section.maxCharacters()) value = value.substring(0, section.maxCharacters());
            text.append("; ").append(section.label()).append(": ").append(value);
        }
        return text.toString();
    }
}
