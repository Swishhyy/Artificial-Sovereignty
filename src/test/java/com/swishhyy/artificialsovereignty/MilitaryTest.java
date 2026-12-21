package com.swishhyy.artificialsovereignty;

import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.behavior.PrimitiveCatalog;
import com.swishhyy.artificialsovereignty.llm.DecisionFields;
import com.swishhyy.artificialsovereignty.military.FriendlyFire;
import com.swishhyy.artificialsovereignty.military.Military;
import com.swishhyy.artificialsovereignty.military.MilitaryOrders;
import com.swishhyy.artificialsovereignty.military.PatrolRoute;
import com.swishhyy.artificialsovereignty.military.Squad;
import com.swishhyy.artificialsovereignty.military.WeaponTiming;
import com.swishhyy.artificialsovereignty.navigation.Point;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.WorldStateStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class MilitaryTest {
    private static final String A = "00000000-0000-0000-0000-00000000000a";
    private static final String B = "00000000-0000-0000-0000-00000000000b";

    private static MilitaryOrders orders(String json) {
        return MilitaryOrders.parse(JsonParser.parseString(json));
    }

    private static void rejects(String json, String fragment) {
        var error = assertThrows(IllegalArgumentException.class, () -> orders(json));
        assertTrue(error.getMessage().contains(fragment), error.getMessage());
    }

    @Test void cooldownFollowsVanillaAttackSpeed() {
        assertEquals(13, WeaponTiming.cooldownTicks(1.6), "sword: 4.0 - 2.4");
        assertEquals(25, WeaponTiming.cooldownTicks(0.8), "wooden/stone axe");
        assertEquals(5, WeaponTiming.cooldownTicks(WeaponTiming.BASE_ATTACK_SPEED), "bare hands");
        assertEquals(100, WeaponTiming.cooldownTicks(0), "no speed is the slowest supported, not instant");
        assertEquals(1, WeaponTiming.cooldownTicks(1000));
        assertTrue(WeaponTiming.ready(0, -1, 13), "never struck");
        assertFalse(WeaponTiming.ready(112, 100, 13));
        assertTrue(WeaponTiming.ready(113, 100, 13));
    }

    @Test void routesParseAndBoundLegsIncludingTheClosingOne() {
        assertEquals(List.of(new Point(0, 0), new Point(10, -5), new Point(-3, 20)), PatrolRoute.parse(" 0,0; 10,-5 ;-3,20"));
        assertThrows(IllegalArgumentException.class, () -> PatrolRoute.parse("0,0"));
        assertThrows(IllegalArgumentException.class, () -> PatrolRoute.parse("0,0;1"));
        assertThrows(IllegalArgumentException.class, () -> PatrolRoute.parse("0,0;a,1"));
        assertThrows(IllegalArgumentException.class, () -> PatrolRoute.parse("0,0;;1,1"));
        assertThrows(IllegalArgumentException.class, () -> PatrolRoute.parse("0,0;40000000,0"));
        var longLeg = assertThrows(IllegalArgumentException.class, () -> PatrolRoute.parse("0,0;60,0;60,60"));
        assertTrue(longLeg.getMessage().contains("60,60 -> 0,0"), "closing leg is checked: " + longLeg.getMessage());
        assertThrows(IllegalArgumentException.class, () -> PatrolRoute.parse("0,0;1,1;".repeat(9)));
        assertEquals(List.of("gate", "well"), PatrolRoute.placeNames("gate, well"));
        assertThrows(IllegalArgumentException.class, () -> PatrolRoute.placeNames("gate,,well"));
    }

    @Test void squadsAndWarOrdersValidateStrictly() {
        var parsed = orders("{\"squads\":{\"north\":{\"members\":[\"" + A + "\",\"" + B + "\"],\"leader\":\"" + A
            + "\",\"rally\":{\"x\":5,\"y\":64,\"z\":-7}}},\"war\":{\"declare\":[\"king_b\"],\"peace\":[\"king_c\"]}}");
        Squad north = parsed.squads().get("north");
        assertEquals(List.of(A, B), north.members());
        assertEquals(A, north.leader());
        assertEquals(new Squad.Rally(5, 64, -7, null), north.rally());
        assertEquals(List.of("king_b"), parsed.declare());
        assertEquals(List.of("king_c"), parsed.peace());
        assertNull(orders("{\"war\":{}}").squads(), "squads untouched when absent");
        assertTrue(orders("{\"squads\":{}}").squads().isEmpty(), "{} disbands all");

        rejects("{\"squads\":{\"a\":{\"members\":[\"" + A + "\"]},\"b\":{\"members\":[\"" + A + "\"]}}}", "more than one squad");
        rejects("{\"squads\":{\"a\":{\"members\":[\"" + A + "\"],\"leader\":\"" + B + "\"}}}", "leader must be one of its members");
        rejects("{\"squads\":{\"a\":{\"members\":[\"not-a-uuid\"]}}}", "invalid entry");
        rejects("{\"squads\":{\"a\":{\"members\":[]}}}", "at least one");
        rejects("{\"squads\":{\"Bad Name\":{\"members\":[\"" + A + "\"]}}}", "Invalid squad name");
        rejects("{\"squads\":{\"a\":{\"members\":[\"" + A + "\"],\"rally\":{\"x\":0,\"y\":999,\"z\":0}}}}", "rally.y");
        rejects("{\"squads\":{\"a\":{\"members\":[\"" + A + "\"],\"rank\":1}}}", "unknown key rank");
        rejects("{\"war\":{\"declare\":[\"king_b\"],\"peace\":[\"king_b\"]}}", "both declare");
        rejects("{\"war\":{\"declare\":[\"a\",\"b\",\"c\",\"d\",\"e\"]}}", "at most 4");
        rejects("{\"army\":{}}", "unknown key army");
        StringBuilder many = new StringBuilder("{\"squads\":{");
        for (int i = 0; i <= MilitaryOrders.MAX_SQUADS; i++) many.append(i == 0 ? "" : ",").append("\"s").append(i).append("\":{\"members\":[\"00000000-0000-0000-0000-00000000010").append(i).append("\"]}");
        rejects(many.append("}}").toString(), "at most " + MilitaryOrders.MAX_SQUADS);
    }

    @Test void friendlyFireOnlyAllowsDeclaredHostility() {
        assertTrue(FriendlyFire.mayStrikeCitizen(false, true, false, "hostile"));
        assertFalse(FriendlyFire.mayStrikeCitizen(true, true, false, "hostile"), "own kingdom");
        assertFalse(FriendlyFire.mayStrikeCitizen(false, false, false, "hostile"), "server forbids war");
        assertFalse(FriendlyFire.mayStrikeCitizen(false, true, true, "hostile"), "protected area");
        for (String stance : new String[] {"allied", "peaceful", "neutral", null})
            assertFalse(FriendlyFire.mayStrikeCitizen(false, true, false, stance), String.valueOf(stance));
        assertTrue(FriendlyFire.mayStrikePlayer(true, false, false, "hostile"));
        assertFalse(FriendlyFire.mayStrikePlayer(true, true, false, "hostile"), "creative or spectator");
        assertFalse(FriendlyFire.mayStrikePlayer(false, false, false, "hostile"), "server forbids player hostility");
        assertFalse(FriendlyFire.mayStrikePlayer(true, false, true, "hostile"), "protected area");
        assertFalse(FriendlyFire.mayStrikePlayer(true, false, false, "neutral"));
    }

    @Test void combatRecordsAreBoundedAndSquadsFindMembers() {
        var military = new Military();
        for (int i = 0; i < 20; i++) military.recordCombat(i, "x".repeat(300));
        assertEquals(Military.MAX_COMBAT_RECORDS, military.combat.size());
        assertTrue(military.combat.getLast().startsWith("day 19: "));
        assertTrue(military.combat.getLast().length() <= 160);
        military.squads.put("north", new Squad(List.of(A), A, null));
        assertEquals("north", military.squadOf(A));
        assertNull(military.squadOf(B));
    }

    @Test void catalogAndDecisionSchemaListMilitary() {
        for (String name : List.of("attack", "shoot", "guard", "patrol", "rally", "follow_leader"))
            assertTrue(PrimitiveCatalog.contains(name), name);
        assertNotNull(DecisionFields.get("military"));
        assertDoesNotThrow(() -> DecisionFields.get("military").validate(JsonParser.parseString("{\"squads\":{}}")));
    }

    @Test void oldSavesLoadWithoutMilitaryAndNewOnesRoundTrip(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("artificial-sovereignty.json");
        Files.writeString(file, "{\"formatVersion\":2,\"kingdoms\":{\"king_1\":{\"objective\":\"old\"}}}");
        KingdomState old = WorldStateStore.load(file, 0).kingdoms().get("king_1");
        assertNull(old.military);
        assertTrue(old.military().squads.isEmpty());

        var state = new KingdomState();
        state.military().squads.put("north", new Squad(List.of(A, B), B, new Squad.Rally(1, 70, 2, "minecraft:overworld")));
        state.military().wars.put("king_b", 4L);
        state.military().recordCombat(4, "0000000a defeated Zombie with iron_sword");
        Map<String, KingdomState> kingdoms = new HashMap<>();
        kingdoms.put("king_1", state);
        WorldStateStore.save(file, kingdoms, 1_000);
        Military loaded = WorldStateStore.load(file, 2_000).kingdoms().get("king_1").military;
        assertEquals(state.military().squads, loaded.squads);
        assertEquals(4L, loaded.wars.get("king_b"));
        assertEquals(state.military().combat, loaded.combat);
    }

    @Test void bareHandsAndSelfDefenseCadenceMatch() {
        assertEquals(5, WeaponTiming.cooldownTicks(WeaponTiming.BASE_ATTACK_SPEED));
        assertEquals(5, com.swishhyy.artificialsovereignty.world.military.SelfDefense.COMBAT_TICK_INTERVAL);
    }
}
