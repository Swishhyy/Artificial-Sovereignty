package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.behavior.ConditionCatalog;
import com.swishhyy.artificialsovereignty.behavior.PrimitiveCatalog;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.knowledge.KnowledgeNotes;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import com.swishhyy.artificialsovereignty.llm.DecisionFields;
import com.swishhyy.artificialsovereignty.llm.KingPrompt;
import com.swishhyy.artificialsovereignty.llm.KingReference;
import com.swishhyy.artificialsovereignty.llm.ProviderSettings;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.observation.JobsSection;
import com.swishhyy.artificialsovereignty.world.observation.ObservationBudget;
import com.swishhyy.artificialsovereignty.world.observation.ObservationBudget.Priority;
import com.swishhyy.artificialsovereignty.world.observation.ObservationBudget.Rendered;
import com.swishhyy.artificialsovereignty.world.observation.ObservationSections;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

/** The King's system prompt must fit small local models, and nothing it no longer spells out may become unreachable. */
class KingPromptBudgetTest {
    /** A 16k-token local context must hold the system prompt with room left for the observation and reply. */
    private static final int SYSTEM_PROMPT_BUDGET = 16_000;

    @Test void systemPromptStaysWithinBudget() {
        String prompt = KingPrompt.system(ModConfiguration.defaults());
        assertTrue(prompt.length() < SYSTEM_PROMPT_BUDGET, "system prompt is " + prompt.length() + " characters");
        assertFalse(prompt.contains("%s"));
    }

    @Test void everyPrimitiveFieldAndConditionIsIndexed() {
        String prompt = KingPrompt.system(ModConfiguration.defaults());
        for (String primitive : PrimitiveCatalog.names()) assertTrue(prompt.contains("\n- " + primitive + ": "), primitive);
        for (DecisionField field : DecisionFields.all()) assertTrue(prompt.contains("\n- \"" + field.name() + "\": "), field.name());
        String conditions = prompt.lines().filter(line -> line.startsWith("Conditions for check_condition")).findFirst().orElseThrow();
        List<String> listed = List.of(conditions.substring(conditions.indexOf(": ") + 2, conditions.length() - 1).split(", "));
        assertTrue(listed.containsAll(ConditionCatalog.names()), conditions);
    }

    @Test void fullDetailIsOneQueryAway() {
        String fellTree = KingReference.answer("primitive:fell_tree").orElseThrow();
        assertTrue(fellTree.contains("clear_leaves=true"), fellTree);
        assertTrue(KingReference.answer("Primitive: find_block").orElseThrow().contains("Checked when published: needs block"));
        // Knowledge terms arrive lower-cased; field names are camelCase.
        assertTrue(KingReference.answer("field:citizennames").orElseThrow().startsWith("field:citizenNames: \"citizenNames\":"));
        assertTrue(KingReference.answer("condition:inventory").orElseThrow().contains("\"condition\":\"inventory\""));
        assertTrue(KingReference.answer("primitive:teleport").orElseThrow().contains("unknown primitive"));
        assertTrue(KingReference.answer("condition:levitating").orElseThrow().contains("allowed: inventory"));
        assertTrue(KingReference.answer("recipe:bread").isEmpty());
        for (DecisionField field : DecisionFields.all())
            assertTrue(KingReference.answer("field:" + field.name()).orElseThrow().length() <= KnowledgeNotes.MAX_CHARACTERS / 2, field.name());
    }

    @Test void indexKeepsTheGistOfEachEntry() {
        String index = KingReference.primitiveIndex();
        assertTrue(index.contains("- pursue: name (e.g. Zombie or a player), range"), index);
        assertTrue(KingReference.fieldIndex().contains("- \"military\": squads, platoons"));
        assertTrue(KingReference.fieldIndex().contains("- \"tasks\": list of {id, description"), KingReference.fieldIndex());
    }

    @Test void observationKeepsEverythingWithinBudget() {
        var sections = List.of(new Rendered("food", "f".repeat(100), Priority.ESSENTIAL),
            new Rendered("geography", "g".repeat(100), Priority.NORMAL));
        assertEquals("; food: " + "f".repeat(100) + "; geography: " + "g".repeat(100), ObservationBudget.fit(sections, 10_000));
    }

    @Test void observationDropsLowestPriorityFirstAndSaysSo() {
        var sections = List.of(new Rendered("food", "f".repeat(1000), Priority.ESSENTIAL),
            new Rendered("known facts", "k".repeat(1000), Priority.LOW),
            new Rendered("geography", "g".repeat(1000), Priority.NORMAL),
            new Rendered("portals", "p".repeat(50), Priority.LOW));
        String fitted = ObservationBudget.fit(sections, 2_300);
        assertTrue(fitted.length() <= 2_300, fitted.length() + "");
        assertTrue(fitted.contains("f".repeat(1000)));
        assertTrue(fitted.contains("g".repeat(1000)));
        assertFalse(fitted.contains("; known facts: "));
        assertFalse(fitted.contains("; portals: "));
        assertTrue(fitted.contains("left out portals, known facts. Read one in full with knowledge \"section:LABEL\""), fitted);
    }

    @Test void observationTrimsWhenShorteningIsEnough() {
        var sections = List.of(new Rendered("food", "f".repeat(1000), Priority.ESSENTIAL),
            new Rendered("geography", "g".repeat(1000), Priority.LOW));
        String fitted = ObservationBudget.fit(sections, 1_900);
        assertTrue(fitted.length() <= 1_900);
        assertTrue(fitted.contains("; geography: ggg"));
        assertTrue(fitted.contains("[trimmed]"));
        assertTrue(fitted.contains("trimmed geography."), fitted);
    }

    @Test void everyPrioritisedLabelIsARealSection() {
        List<String> labels = ObservationSections.labels();
        assertTrue(labels.contains("jobs"));
        for (String label : com.swishhyy.artificialsovereignty.world.observation.ObservationPriority.labels())
            assertTrue(labels.contains(label), "prioritised label is not a section: " + label);
        assertEquals(labels.size(), labels.stream().distinct().count());
    }

    @Test void jobsListHoldersAndStatesSeparateFromBlueprints() {
        var states = Map.of("a", new BehaviorMachine.State("observe", Map.of(), "STOP", "STOP"));
        var templates = Map.of("farmer", machine("farmer", states), "scout", machine("scout", states));
        CitizenState stopped = new CitizenState();
        stopped.template = "farmer";
        stopped.completed = true;
        CitizenState waiting = new CitizenState();
        waiting.template = "farmer";
        CitizenState idle = new CitizenState();
        assertEquals("farmer (1 states): 2 citizens {not started=1, stopped=1}; scout (1 states): nobody assigned; without a job: 1",
            JobsSection.render(templates, List.of(stopped, waiting, idle)));
    }

    private static BehaviorMachine machine(String id, Map<String, BehaviorMachine.State> states) {
        return new BehaviorMachine(id, "a", states, null, null, null, null);
    }

    @Test void overflowingKnowledgeNamesTheUnansweredQueries() {
        var notes = new KnowledgeNotes();
        notes.add("field:civics", "c".repeat(3000));
        notes.add("field:military", "m".repeat(3000));
        String rendered = notes.render();
        assertTrue(rendered.length() <= KnowledgeNotes.MAX_CHARACTERS);
        assertTrue(rendered.endsWith("Not answered for length (ask again next review): field:military"), rendered);
    }

    @Test void anAnswerLongerThanTheBudgetIsClippedNotDeferredForever() {
        var notes = new KnowledgeNotes();
        notes.add("template:castle_builder", "t".repeat(6000));
        String rendered = notes.render();
        assertTrue(rendered.length() <= KnowledgeNotes.MAX_CHARACTERS);
        assertTrue(rendered.contains("[cut for length]"), rendered.substring(rendered.length() - 40));
        assertFalse(rendered.contains("Not answered"));
    }

    @Test void craftShortcutsStayKnown() {
        String prompt = KingPrompt.system(ModConfiguration.defaults());
        assertTrue(prompt.contains("craft item= accepts these basic recipes"));
        for (String item : com.swishhyy.artificialsovereignty.economy.SurvivalRecipes.RECIPES.keySet()) assertTrue(prompt.contains(item), item);
        assertTrue(KingReference.answer("primitive:craft").orElseThrow().contains("bread: 3 wheat → 1 at table"));
    }

    @Test void namedMapFieldsShowTheirShapeNotExampleNames() {
        String fields = KingReference.fieldIndex();
        assertTrue(fields.contains("- \"places\": name → {x, y, z, dimension, note}"), fields);
        assertTrue(fields.contains("- \"routes\": name → [list]"), fields);
        assertTrue(fields.contains("- \"citizenNames\": name → text"), fields);
        assertTrue(fields.contains("- \"departments\": name → {members, officers"), fields);
        assertTrue(fields.contains("- \"emergency\": active, reason"), fields);
        // Examples that are not strict JSON still show their keys.
        assertTrue(fields.contains("- \"succession\": heir, family"), fields);
        assertTrue(fields.contains("- \"civics\": verdicts, bounties"), fields);
    }

    @Test void observationBudgetIsAProviderSetting() {
        assertEquals(ProviderSettings.DEFAULT_OBSERVATION_SECTION_CHARACTERS, ProviderSettings.defaults().maxObservationSectionCharacters());
        var tooSmall = new ProviderSettings(null, null, null, null, null, null, null, null, null, null, null, null, null, 100);
        assertThrows(IllegalArgumentException.class, tooSmall::validate);
    }
}
