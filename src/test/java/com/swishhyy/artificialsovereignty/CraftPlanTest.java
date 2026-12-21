package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.economy.CraftPlan;
import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class CraftPlanTest {
    /** Runs the steps on plain counts, failing if any input is not there. */
    private static Map<String, Integer> run(CraftPlan.Result plan, Map<String, Integer> carried) {
        Map<String, Integer> have = new HashMap<>(carried);
        for (CraftPlan.Step step : plan.steps()) {
            step.inputs().forEach((item, count) -> assertTrue(have.merge(item, -count, Integer::sum) >= 0, "short of " + item));
            have.merge(step.output(), step.count(), Integer::sum);
        }
        return have;
    }

    @Test void aPickaxeComesFromBirchLogsAlone() {
        var carried = Map.of("birch_log", 2);
        var plan = CraftPlan.of("wooden_pickaxe", carried);
        assertTrue(plan.missing().isEmpty(), plan.missing().toString());
        var left = run(plan, carried);
        assertEquals(1, left.get("wooden_pickaxe"));
        assertEquals(3, left.get("birch_planks"));
        assertEquals(2, left.get("stick"));
    }

    @Test void plankKindsMixAndCarriedSticksAreUsed() {
        var carried = Map.of("birch_planks", 1, "oak_planks", 2, "stick", 2);
        var plan = CraftPlan.of("wooden_pickaxe", carried);
        assertEquals(1, plan.steps().size());
        assertEquals(1, run(plan, carried).get("wooden_pickaxe"));
    }

    @Test void everythingMissingIsNamedInFull() {
        assertEquals(Map.of("planks", 5), CraftPlan.of("wooden_pickaxe", Map.of()).missing());
        assertEquals(Map.of("planks", 1), CraftPlan.of("wooden_pickaxe", Map.of("oak_log", 1)).missing());
        assertEquals(Map.of("cobblestone", 2, "planks", 2), CraftPlan.of("stone_pickaxe", Map.of("cobblestone", 1)).missing());
        assertEquals(Map.of("birch_log", 1), CraftPlan.of("birch_planks", Map.of("oak_log", 9)).missing());
    }
}
