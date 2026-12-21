package com.swishhyy.artificialsovereignty.world.observation;

import com.swishhyy.artificialsovereignty.config.DecreeFiles;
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
        register("realm vitals", 900, RealmVitals::render);
        register("standing decree", DecreeFiles.MAX_CHARS + 120, context -> context.kingdom().decree == null ? null
            : "The administrator's binding order, in force until cleared; keep your plan working toward it: " + context.kingdom().decree);
        register("server rules", 200, context -> com.swishhyy.artificialsovereignty.farming.FarmingSettings.active().allowHunting() ? null
            : "hunting is off: the hunt action always fails here. Get wool by shearing and food by farming, fishing or trade.");
        register("your last rejected decision", 400, context -> context.kingdom().providerUsage == null ? null
            : context.kingdom().providerUsage.lastRejection);
        register("your plan", 1400, context -> context.kingdom().plan == null
            ? com.swishhyy.artificialsovereignty.planning.Plan.EXAMPLES : context.kingdom().plan.render());
        register("lessons learned", 2200, context -> context.kingdom().lessons == null || context.kingdom().lessons.isEmpty()
            ? null : "- " + String.join("\n- ", context.kingdom().lessons));
        register("defend on sight", 300, context -> context.kingdom().defendAgainst == null || context.kingdom().defendAgainst.isEmpty()
            ? null : String.join(", ", new java.util.TreeSet<>(context.kingdom().defendAgainst)));
        register("jobs", JobsSection.MAX_CHARACTERS, context -> JobsSection.render(context.kingdom().templates, context.kingdom().workers));
        register("recipes you remember", 700, context -> context.kingdom().recipeBook == null ? null
            : context.kingdom().recipeBook.render(700));
        register("your standings", com.swishhyy.artificialsovereignty.memory.Standings.MAX_RENDER,
            context -> context.kingdom().standings == null ? null : context.kingdom().standings.render());
        register("starter library (optional; adopt by name)", 2200, context -> {
            // Full summaries only while the kingdom has few jobs of its own; after that the names are enough.
            var library = com.swishhyy.artificialsovereignty.library.StarterLibrary.active();
            if (context.kingdom().templates.size() < 4) return library.catalog();
            return library.jobs().isEmpty() && library.buildings().isEmpty() ? null
                : "jobs " + library.jobs().keySet() + ", buildings " + library.buildings().keySet() + "; query library:NAME for details";
        });
        register("reputation", 1500, context -> context.kingdom().civic().reputation.summary(6, 2));
        register("justice", 1200, context -> context.kingdom().civic().justice.summary(context.day(), 8, 2));
        register("treaties", 2000, context -> context.kingdom().civic().treaties.summary(6));
        register("geography", 1500, context -> GeographyMemory.of(context.kingdom()).render(context.day()));
        register("founding", com.swishhyy.artificialsovereignty.world.settlement.FoundingSection.MAX_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.settlement.FoundingSection::render);
        register("recruitment", com.swishhyy.artificialsovereignty.world.settlement.FoundingSection.MAX_RECRUITMENT_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.settlement.FoundingSection::recruitment);
        register("harm and deaths", 600, context -> context.kingdom().survival == null ? null
            : context.kingdom().survival.render(context.day()));
        register("threats", 200, com.swishhyy.artificialsovereignty.world.navigation.ThreatSurvey::renderAroundKing);
        register("food", 600, FoodSection::render);
        register("tasks and departments", com.swishhyy.artificialsovereignty.world.management.ManagementObservation.MAX_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.management.ManagementObservation::render);
        register("military", com.swishhyy.artificialsovereignty.world.military.MilitaryObservation.MAX_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.military.MilitaryObservation::render);
        register("succession", com.swishhyy.artificialsovereignty.world.succession.SuccessionObservation.MAX_CHARACTERS,
            context -> com.swishhyy.artificialsovereignty.world.succession.SuccessionObservation.render(context));
        register("construction", com.swishhyy.artificialsovereignty.world.construction.ConstructionObservation.MAX_PROJECT_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.construction.ConstructionObservation::projects);
        register("blueprint materials", com.swishhyy.artificialsovereignty.world.construction.ConstructionObservation.MAX_MATERIAL_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.construction.ConstructionObservation::blueprintMaterials);
        register("settlement plan", com.swishhyy.artificialsovereignty.world.construction.ConstructionObservation.MAX_SETTLEMENT_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.construction.ConstructionObservation::settlement);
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
        register("extraction sites", com.swishhyy.artificialsovereignty.world.mining.MiningObservation.MAX_SITE_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.mining.MiningObservation::sites);
        register("tools in hand", com.swishhyy.artificialsovereignty.world.mining.MiningObservation.MAX_TOOL_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.mining.MiningObservation::tools);
        register("logistics", com.swishhyy.artificialsovereignty.world.logistics.LogisticsObservation.MAX_LOGISTICS_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.logistics.LogisticsObservation::logistics);
        register("recipes for shortages", com.swishhyy.artificialsovereignty.world.logistics.LogisticsObservation.MAX_PRODUCTION_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.logistics.LogisticsObservation::production);
        register("economy", com.swishhyy.artificialsovereignty.world.logistics.LogisticsObservation.MAX_ECONOMY_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.logistics.LogisticsObservation::economy);
        register("trade", com.swishhyy.artificialsovereignty.world.logistics.LogisticsObservation.MAX_TRADE_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.logistics.LogisticsObservation::trade);
        register("deals", com.swishhyy.artificialsovereignty.world.logistics.LogisticsObservation.MAX_DEAL_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.logistics.LogisticsObservation::deals);
        register("farm production", com.swishhyy.artificialsovereignty.world.farming.FarmProductionSection.MAX_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.farming.FarmProductionSection::render);
        register("fields", 1200, context -> context.kingdom().farming == null ? null : context.kingdom().farming().renderFields(context.day()));
        register("livestock", 600, context -> context.kingdom().farming == null ? null : context.kingdom().farming().renderHerds());
        register("injured", com.swishhyy.artificialsovereignty.world.housing.InjurySection.MAX_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.housing.InjurySection::render);
        register("alarm", 200, context -> context.kingdom().housing().renderAlarm(context.server().overworld().getGameTime()));
        register("known facts", com.swishhyy.artificialsovereignty.world.knowledge.KnowledgeObservation.MAX_KNOWN_FACTS,
            com.swishhyy.artificialsovereignty.world.knowledge.KnowledgeObservation::knownFacts);
        register("relevant knowledge", com.swishhyy.artificialsovereignty.world.knowledge.KnowledgeObservation.MAX_RELEVANT,
            com.swishhyy.artificialsovereignty.world.knowledge.KnowledgeObservation::relevant);
        register("equipment", com.swishhyy.artificialsovereignty.world.knowledge.KnowledgeObservation.MAX_EQUIPMENT,
            com.swishhyy.artificialsovereignty.world.knowledge.KnowledgeObservation::equipment);
        register("offline work (estimates are not goods)", 900, context -> context.kingdom().simulation == null ? null
            : context.kingdom().simulation.render());
        register("civic affairs", com.swishhyy.artificialsovereignty.world.governance.CivicObservation.MAX_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.governance.CivicObservation::render);
        register("player petitions and agreements", 1500, context -> context.kingdom().relations == null ? null
            : context.kingdom().relations().players().render(context.day()));
        register("foreign affairs", 1800, context -> context.kingdom().relations == null ? null
            : context.kingdom().relations().foreign().render(context.kingId(), context.day(),
                king -> context.kingdoms().get(king) == null ? null : context.kingdoms().get(king).relations().foreign()));
        register("reconnaissance", 1000, context -> context.kingdom().relations == null ? null
            : context.kingdom().relations().foreign().reconnaissance(context.day()));
        register("citizens abroad", com.swishhyy.artificialsovereignty.world.dimensions.ExpeditionObservation.MAX_CHARACTERS,
            com.swishhyy.artificialsovereignty.world.dimensions.ExpeditionObservation::render);
        register("citizen names", 600, com.swishhyy.artificialsovereignty.world.identity.CitizenNamesObservation::render);
        register("ender eye bearings", 600, context -> context.kingdom().eyeBearings == null ? null
            : context.kingdom().eyeBearings.render(context.day()));
    }

    private ObservationSections() {}

    private static void register(String label, int maxCharacters, Function<ObservationContext, String> renderer) {
        if (SECTIONS.stream().anyMatch(section -> section.label().equals(label)))
            throw new IllegalStateException("Duplicate observation section " + label);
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

    /**
     * Rendered as "; label: text" pairs; empty sections are omitted. Together they stay within
     * {@code budget} characters: lowest-priority sections are trimmed or left out first and named.
     */
    public static String render(ObservationContext context, int budget) {
        List<ObservationBudget.Rendered> rendered = new ArrayList<>();
        for (Section section : SECTIONS) {
            String value = section.renderer().apply(context);
            if (value == null || value.isBlank()) continue;
            if (value.length() > section.maxCharacters()) value = value.substring(0, section.maxCharacters());
            rendered.add(new ObservationBudget.Rendered(section.label(), value, ObservationPriority.of(section.label())));
        }
        return ObservationBudget.fit(rendered, budget);
    }

    /**
     * One section by label (case-insensitive), truncated to its own limit, for a "section:LABEL"
     * knowledge query. Empty for an unknown label; a section that fails to render says so.
     */
    public static java.util.Optional<String> section(ObservationContext context, String label) {
        for (Section section : SECTIONS) {
            if (!section.label().equalsIgnoreCase(label.strip())) continue;
            String value;
            try {
                value = section.renderer().apply(context);
            } catch (RuntimeException failure) {
                com.swishhyy.artificialsovereignty.ArtificialSovereignty.LOGGER.warn("Could not render section {} for a query", section.label(), failure);
                return java.util.Optional.of("unavailable right now");
            }
            if (value == null || value.isBlank()) return java.util.Optional.of("nothing to report");
            return java.util.Optional.of(value.length() > section.maxCharacters() ? value.substring(0, section.maxCharacters()) : value);
        }
        return java.util.Optional.empty();
    }

    /** Every section label, in order. */
    public static List<String> labels() {
        return SECTIONS.stream().map(Section::label).toList();
    }
}
