package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.behavior.ConditionCatalog;
import com.swishhyy.artificialsovereignty.world.action.ConditionRegistry;
import com.swishhyy.artificialsovereignty.world.behavior.ConditionChecks;
import com.swishhyy.artificialsovereignty.world.mining.MiningConditions;
import org.junit.jupiter.api.Test;
import java.util.HashSet;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

/** A condition the world can evaluate but the publish-time catalog rejects would be unusable by Kings. */
class ConditionCoverageTest {
    @Test void everyRuntimeConditionCanBePublished() {
        Set<String> runtime = new HashSet<>(ConditionRegistry.names());
        runtime.addAll(MiningConditions.names());
        runtime.addAll(ConditionChecks.names());
        runtime.removeAll(ConditionCatalog.names());
        assertTrue(runtime.isEmpty(), "conditions evaluated in the world but missing from ConditionCatalog: " + runtime);
    }

    /** Loading the registry runs its duplicate and catalog checks, so two clusters cannot claim one primitive name. */
    @Test void actionRegistryLoadsWithoutDuplicates() {
        assertNotNull(com.swishhyy.artificialsovereignty.world.action.ActionRegistry.get("travel"));
        assertFalse(com.swishhyy.artificialsovereignty.llm.DecisionFields.reference().isBlank());
        assertNotNull(com.swishhyy.artificialsovereignty.world.decision.DecisionHandlers.class.getName());
        assertDoesNotThrow(() -> Class.forName("com.swishhyy.artificialsovereignty.world.decision.DecisionHandlers"));
        assertDoesNotThrow(() -> Class.forName("com.swishhyy.artificialsovereignty.world.observation.ObservationSections"));
    }
}
