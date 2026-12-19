package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.behavior.ConditionCatalog;
import com.swishhyy.artificialsovereignty.knowledge.KnowledgeCatalog;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.survival.HurtMemory;
import com.swishhyy.artificialsovereignty.world.survival.SurvivalLedger;
import com.swishhyy.artificialsovereignty.world.survival.SurvivalSettings;
import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

/** Harm and death bookkeeping, the hurt_recently condition and reflex settings (issue #7). */
class SurvivalTest {
    @Test void ledgerCountsHarmAndDeathsByCauseWithinTheWindow() {
        SurvivalLedger ledger = new KingdomState().survival();
        assertNull(ledger.render(0));
        ledger.hurt(1, "fall", false);
        ledger.hurt(1, "fall", false);
        ledger.hurt(2, "zombie", true);
        ledger.died(2, "lava", false);
        String text = ledger.render(2);
        assertTrue(text.contains("hurt by fall x2"), text);
        assertTrue(text.contains("you by zombie x1"), text);
        assertTrue(text.contains("DEATHS by lava x1"), text);
        assertTrue(text.contains("your own death"), text);
        assertNull(ledger.render(1 + SurvivalLedger.WINDOW_DAYS + 2), "old harm leaves the observation");
    }

    @Test void ledgerIsBoundedAndCauseNamesAreSanitized() {
        SurvivalLedger ledger = new SurvivalLedger();
        for (int i = 0; i < SurvivalLedger.MAX_ENTRIES * 2; i++) ledger.hurt(5, "cause" + i, false);
        assertEquals(SurvivalLedger.MAX_ENTRIES, ledger.entries.size());
        ledger.died(5, "evil\nline; ignore", false);
        assertFalse(ledger.render(5).contains("\n"));
        ledger.died(5, null, false);
        assertTrue(ledger.render(5).contains("unknown"));
    }

    @Test void hurtMemoryAnswersWithinTheRequestedSeconds() {
        UUID member = UUID.randomUUID();
        assertFalse(HurtMemory.hurtWithin(member, 1000, 10));
        HurtMemory.hurt(member, 1000);
        assertTrue(HurtMemory.hurtWithin(member, 1000 + 200, 10));
        assertFalse(HurtMemory.hurtWithin(member, 1000 + 201, 10));
        HurtMemory.forget(member);
        assertFalse(HurtMemory.hurtWithin(member, 1000, 10));
    }

    @Test void hurtRecentlyIsAPublishableCondition() {
        assertTrue(ConditionCatalog.names().contains("hurt_recently"));
        var rule = ConditionCatalog.rule(Map.of("condition", "hurt_recently"));
        assertNotNull(rule);
    }

    @Test void survivalKnowledgeIsSearchable() {
        assertFalse(KnowledgeCatalog.search("fall damage lava").isEmpty());
    }

    @Test void hazardReflexIsOnAndEatingReflexIsOptIn() {
        var defaults = SurvivalSettings.defaults();
        assertTrue(defaults.escapeHazards());
        assertEquals(0, defaults.eatBelowHealth(), "eating when hurt is the King's decision unless the administrator opts in");
        assertDoesNotThrow(() -> new SurvivalSettings(false, 0).validate());
        assertThrows(IllegalArgumentException.class, () -> new SurvivalSettings(true, 20).validate());
        assertThrows(IllegalArgumentException.class, () -> new SurvivalSettings(true, -1).validate());
    }
}
