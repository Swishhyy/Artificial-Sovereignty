package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.library.StarterLibrary;
import com.swishhyy.artificialsovereignty.llm.KingDecision;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Shape slips real models made in live sessions are read the way they were meant, with a note. */
class DecisionShapeTest {
    @BeforeAll
    static void library() {
        StarterLibrary.install(Path.of("src/main/resources"));
    }

    @Test
    void commonSlipsAreReadNotRejected() {
        var decision = KingDecision.parse("""
            {"adopt":["farmer","small_house"],"recruit":3,
             "identity":{"name":"Hearthmere","colors":["blue","yellow"]}}""");
        assertTrue(decision.getAsJsonObject("adopt").has("farmer"));
        assertTrue(decision.getAsJsonObject("adopt").has("small_house"));
        assertEquals(1, decision.get("recruit").getAsInt());
        assertTrue(decision.has(KingDecision.IGNORED), decision.toString());
    }

    @Test
    void dyeNamedColoursBecomeHex() {
        var decision = KingDecision.parse("""
            {"identity":{"name":"Hearthmere","colors":{"primary":"blue","secondary":"light blue"}}}""");
        var colors = decision.getAsJsonObject("identity").getAsJsonObject("colors");
        assertEquals("#3C44AA", colors.get("primary").getAsString());
        assertEquals("#3AB3DA", colors.get("secondary").getAsString());
    }

    @Test
    void projectSlipsAreTidied() {
        var decision = KingDecision.parse("""
            {"projects":{"create":{"id":"grain_field","blueprint":"farm_plot","x":1,"y":64,"z":2,
             "requires":["wheat_seeds"],"purpose":"Food: wheat, for bread & upkeep (main supply)"}}}""");
        var create = decision.getAsJsonObject("projects").getAsJsonArray("create").get(0).getAsJsonObject();
        assertFalse(create.has("requires"));
        assertEquals("Food wheat for bread upkeep main", create.get("purpose").getAsString());
        var single = KingDecision.parse("""
            {"projects":{"revise":{"id":"hall","blueprint":"small_house"},"cancel":"old_hut"}}""").getAsJsonObject("projects");
        assertEquals("hall", single.getAsJsonArray("revise").get(0).getAsJsonObject().get("id").getAsString());
        assertEquals("old_hut", single.getAsJsonArray("cancel").get(0).getAsString());
    }

    @Test
    void unreadableColoursAreDroppedNotTheDecision() {
        var decision = KingDecision.parse("""
            {"objective":"grow","identity":{"name":"Hearthmere","colors":{"primary":"#B02E26","secondary":"gold"}}}""");
        assertEquals("Hearthmere", decision.getAsJsonObject("identity").get("name").getAsString());
        assertFalse(decision.getAsJsonObject("identity").has("colors"));
    }

    @Test
    void longQueryListsAndCapitalNamesAreTrimmed() {
        var decision = KingDecision.parse("""
            {"knowledge":["a:1","a:2","a:3","a:4","a:5","a:6","a:7","a:8","a:9","a:10"],
             "adopt":{"small_house":true}}""");
        assertEquals(8, decision.getAsJsonArray("knowledge").size());
        assertTrue(decision.getAsJsonObject("adopt").get("small_house").isJsonObject());
    }

    @Test
    void libraryNamesUnderTemplatesAdoptMoveToAdopt() {
        var decision = KingDecision.parse("""
            {"templates":{"adopt":["field_maker"]}}""");
        assertFalse(decision.has("templates"));
        assertTrue(decision.getAsJsonObject("adopt").has("field_maker"));
    }

    @Test
    void quotedWholeNumbersAreAccepted() {
        assertDoesNotThrow(() -> KingDecision.parse("""
            {"government":{"radius":"32"}}"""));
        assertThrows(IllegalArgumentException.class, () -> KingDecision.parse("""
            {"government":{"radius":"32 blocks"}}"""));
    }

    @Test
    void lawNamesWithSpacesBecomeIds() {
        var decision = KingDecision.parse("""
            {"government":{"laws":{"Shared Stores":"Take only what you need."}}}""");
        assertTrue(decision.getAsJsonObject("government").getAsJsonObject("laws").has("shared_stores"));
    }
}
