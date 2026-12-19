package com.swishhyy.artificialsovereignty;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.diplomacy.ForeignAffairs;
import com.swishhyy.artificialsovereignty.diplomacy.StanceChanges;
import com.swishhyy.artificialsovereignty.diplomacy.StanceOrder;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.governance.GovernmentPlan;
import com.swishhyy.artificialsovereignty.identity.KingdomIdentity;
import com.swishhyy.artificialsovereignty.identity.PersonalNames;
import com.swishhyy.artificialsovereignty.llm.KingDecision;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class IdentityDiplomacyWave3bTest {
    private static final String UUID_A = "01234567-89ab-cdef-0123-456789abcdef";

    @Test void defaultPersonalNamesAreStableReadableAndVaried() {
        assertEquals(PersonalNames.generated(UUID_A), PersonalNames.generated(UUID_A));
        assertTrue(PersonalNames.generated(UUID_A).matches("[A-Z][a-z]+"));
        assertEquals("Aldric", PersonalNames.of(UUID_A, "Aldric"));
        assertEquals(PersonalNames.generated(UUID_A), PersonalNames.of(UUID_A, " "));
        assertFalse(PersonalNames.generated(null).isEmpty());
        assertFalse(PersonalNames.generated("not-a-uuid").isEmpty());
        Set<String> names = new HashSet<>();
        java.util.Random random = new java.util.Random(7);
        for (int i = 0; i < 100; i++) names.add(PersonalNames.generated(new UUID(random.nextLong(), random.nextLong()).toString()));
        assertTrue(names.size() >= 90, "a hundred citizens get nearly all distinct names, got " + names.size());
    }

    @Test void customsAreBoundedAndOldIdentitiesStillLoad() {
        KingdomIdentity identity = KingdomIdentity.parse(JsonParser.parseString("""
            {"name":"Ashen Vale","colors":{"primary":"#aa3311","secondary":"#ffd700"},
             "customs":["Bread is shared at dusk","The King never carries a sword"]}"""));
        assertEquals(List.of("Bread is shared at dusk", "The King never carries a sword"), identity.customs);
        assertTrue(identity.summary().contains("Bread is shared at dusk"));
        String tooMany = "[" + String.join(",", java.util.Collections.nCopies(KingdomIdentity.MAX_CUSTOMS + 1, "\"x\"")) + "]";
        assertThrows(IllegalArgumentException.class, () -> KingdomIdentity.parse(JsonParser.parseString(
            "{\"name\":\"A\",\"colors\":{\"primary\":\"#000000\",\"secondary\":\"#ffffff\"},\"customs\":" + tooMany + "}")));
        assertThrows(IllegalArgumentException.class, () -> KingdomIdentity.parse(JsonParser.parseString(
            "{\"name\":\"A\",\"colors\":{\"primary\":\"#000000\",\"secondary\":\"#ffffff\"},\"customs\":[\"" + "x".repeat(KingdomIdentity.MAX_CUSTOM + 1) + "\"]}")));
        KingdomIdentity saved = new Gson().fromJson("{\"name\":\"Old\",\"primary\":\"#000000\",\"secondary\":\"#ffffff\",\"customs\":null}", KingdomIdentity.class);
        assertDoesNotThrow(saved::summary);
    }

    @Test void stanceOrdersTakeABareStanceOrAStanceWithReason() {
        assertEquals(new StanceOrder("hostile", null), StanceOrder.parse(JsonParser.parseString("\"hostile\""), "f"));
        assertEquals(new StanceOrder("wary", "took our wheat"),
            StanceOrder.parse(JsonParser.parseString("{\"stance\":\"wary\",\"reason\":\"took our wheat\"}"), "f"));
        assertTrue(Government.STANCES.contains("wary"));
        assertThrows(IllegalArgumentException.class, () -> StanceOrder.parse(JsonParser.parseString("\"friendly\""), "f"));
        assertThrows(IllegalArgumentException.class, () -> StanceOrder.parse(JsonParser.parseString("{\"stance\":\"wary\",\"score\":3}"), "f"));
        assertThrows(IllegalArgumentException.class, () -> StanceOrder.parse(JsonParser.parseString("{\"reason\":\"no stance\"}"), "f"));
        assertThrows(IllegalArgumentException.class, () -> StanceOrder.parse(JsonParser.parseString(
            "{\"stance\":\"wary\",\"reason\":\"" + "x".repeat(StanceOrder.MAX_REASON + 1) + "\"}"), "f"));
    }

    @Test void decisionsAcceptReasonedStancesAndApplyOnlyTheStance() {
        String raw = "{\"government\":{\"relationships\":{\"king:b\":{\"stance\":\"hostile\",\"reason\":\"killed our farmer\"},\"player:Steve\":\"wary\"}}}";
        JsonObject response = KingDecision.parse(raw);
        Government government = GovernmentPlan.preview(new Government(), response, 64, 3);
        assertEquals("hostile", government.relationships.get("king:b"));
        assertEquals("wary", government.relationships.get("player:Steve"));
        assertFalse(government.hostileToPlayer("Steve", "uuid"), "wary is not hostility");
        assertThrows(IllegalArgumentException.class, () -> KingDecision.parse(
            "{\"government\":{\"relationships\":{\"king:b\":{\"stance\":\"furious\"}}}}"));
    }

    @Test void stanceChangesAreJournaledWithTheKingsReasonOnly() {
        Map<String, String> before = new LinkedHashMap<>(Map.of("king:b", "neutral", "king:c", "allied"));
        Map<String, String> after = new LinkedHashMap<>(before);
        after.put("king:b", "hostile");
        after.put("player:new", "neutral");
        after.put("player:Steve", "wary");
        JsonObject decision = JsonParser.parseString("{\"government\":{\"relationships\":{\"king:b\":{\"stance\":\"hostile\",\"reason\":\"attacked our farm\"},"
            + "\"player:new\":\"neutral\",\"player:Steve\":\"wary\"}}}").getAsJsonObject();
        ForeignAffairs foreign = new ForeignAffairs();
        List<String> journal = new ArrayList<>();
        StanceChanges.record(before, after, decision, 9, foreign, (category, text) -> journal.add(category + ": " + text));
        assertEquals(List.of("stance: king:b neutral -> hostile (attacked our farm)", "stance: player:Steve neutral -> wary"), journal);
        assertEquals(2, foreign.stances.size());
        assertTrue(foreign.stances.getFirst().startsWith("day 9: "));
        String rendered = foreign.render("a", 9, unused -> null);
        assertTrue(rendered.contains("your stance changes:") && rendered.contains("attacked our farm"));
    }

    @Test void attacksBetweenKingdomsAreRenderedAndOldSavesWithoutHistoriesStillRender() {
        ForeignAffairs foreign = new ForeignAffairs();
        foreign.incident(4, "citizens of b attacked ours near 10,20");
        assertTrue(foreign.render("a", 5, unused -> null).contains("attacks between kingdoms: [day 4: citizens of b attacked ours near 10,20]"));
        for (int i = 0; i < ForeignAffairs.MAX_LOG + 5; i++) foreign.incident(5, "attack " + i);
        assertEquals(ForeignAffairs.MAX_LOG, foreign.incidents.size());
        ForeignAffairs old = new Gson().fromJson("{\"sanctions\":[]}", ForeignAffairs.class);
        old.stances = null;
        old.incidents = null;
        assertDoesNotThrow(() -> old.render("a", 1, unused -> null));
        old.stance(1, "king:b neutral -> wary");
        assertEquals(1, old.stances.size());
    }
}
