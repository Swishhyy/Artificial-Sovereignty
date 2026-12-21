package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.world.observation.RealmVitalsAccess;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class RealmVitalsTest {
    @Test void namesTheWeakestStat() {
        // 5 citizens + King, all loaded and healthy, well fed and housed, but nobody has armour.
        String text = RealmVitalsAccess.render(5, 6, 1f, 0f, 6, 5, 60, 6, 0, 0);
        assertTrue(text.contains("armour 0"), text);
        assertTrue(text.contains("Weakest: armour"), text);
        assertTrue(text.contains("food 100"), text);
    }

    @Test void deathsDragSafetyDown() {
        String text = RealmVitalsAccess.render(2, 3, 1f, 15f, 3, 2, 100, 3, 1, 3);
        assertTrue(text.contains("safety 0"), text);
        assertTrue(text.contains("Weakest: safety"), text);
    }

    @Test void healthyRealmIsToldToGrow() {
        String text = RealmVitalsAccess.render(1, 2, 1f, 15f, 2, 1, 100, 2, 0, 0);
        assertTrue(text.contains("All vitals are healthy"), text);
    }

    @Test void unloadedMembersAreNotCountedAsEmpty() {
        String text = RealmVitalsAccess.render(4, 0, 0f, 0f, 0, 4, 0, 5, 0, 0);
        assertTrue(!text.contains("armour") && !text.contains("weapons"), text);
        assertTrue(text.contains("Only loaded members counted"), text);
    }

    @Test void hungryMembersDragFoodScoreDown() {
        String text = RealmVitalsAccess.render(2, 3, 1f, 15f, 3, 2, 100, 3, 0, 0, 2);
        assertTrue(text.contains("2 hungry"), text);
        assertTrue(text.contains("Weakest: food"), text);
    }

    @Test void realmVitalsSurvivesTightObservationBudget() {
        assertTrue(com.swishhyy.artificialsovereignty.world.observation.ObservationPriority.of("realm vitals")
            == com.swishhyy.artificialsovereignty.world.observation.ObservationBudget.Priority.ESSENTIAL);
    }
}
