package com.swishhyy.artificialsovereignty;

import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.identity.AppearanceRole;
import com.swishhyy.artificialsovereignty.identity.BoundedLru;
import com.swishhyy.artificialsovereignty.identity.KingdomIdentity;
import com.swishhyy.artificialsovereignty.identity.NameTags;
import com.swishhyy.artificialsovereignty.identity.Palette;
import com.swishhyy.artificialsovereignty.llm.KingDecision;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.WorldStateStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class IdentityAppearanceTest {
    private static final String VALID = """
        {"name":"Ashen Vale","colors":{"primary":"#AA3311","secondary":"#ffd700"},"emblem":"oak and anvil",
         "settlementNames":{"home":"Old Hearth"},"citizenNaming":"trade then birthplace"}""";

    private static KingdomIdentity parse(String json) {
        return KingdomIdentity.parse(JsonParser.parseString(json));
    }

    private static void rejects(String json, String fragment) {
        var error = assertThrows(IllegalArgumentException.class, () -> parse(json));
        assertTrue(error.getMessage().contains(fragment), error.getMessage());
    }

    @Test void validIdentityParsesAndNormalisesColors() {
        KingdomIdentity identity = parse(VALID);
        assertEquals("Ashen Vale", identity.name);
        assertEquals("#aa3311", identity.primary);
        assertEquals(0xaa3311, identity.primaryRgb());
        assertEquals(0xffd700, identity.secondaryRgb());
        assertEquals("Old Hearth", identity.settlementNames.get("home"));
        assertTrue(identity.summary().contains("Ashen Vale"));
        identity.primary = "red";
        assertEquals(Palette.NO_COLOR, identity.primaryRgb(), "a hand-edited bad color falls back instead of failing");
    }

    @Test void identityIsAcceptedAsADecisionField() {
        assertDoesNotThrow(() -> KingDecision.parse("{\"identity\":" + VALID + "}"));
        assertDoesNotThrow(() -> KingDecision.parse("{\"identity\":{\"name\":\"x\"}}"), "a rename keeps the current colours");
        var kept = KingDecision.parse("{\"identity\":{\"name\":\"x\",\"colors\":\"red\"}}");
        assertFalse(kept.getAsJsonObject("identity").has("colors"), "unreadable colours are dropped, the rename is kept");
    }

    @Test void invalidIdentitiesAreRejectedWithReasons() {
        rejects("[]", "must be an object");
        assertNull(KingdomIdentity.parse(JsonParser.parseString("{\"colors\":{\"primary\":\"#000000\",\"secondary\":\"#ffffff\"}}")).name,
            "a missing name keeps the current one, applied by IdentityHandler");
        rejects("{\"name\":\"" + "x".repeat(KingdomIdentity.MAX_NAME + 1) + "\",\"colors\":{\"primary\":\"#000000\",\"secondary\":\"#ffffff\"}}", "1-48");
        rejects("{\"name\":\"A\",\"colors\":{\"primary\":\"red\",\"secondary\":\"#ffffff\"}}", "#RRGGBB");
        rejects("{\"name\":\"A\",\"colors\":{\"primary\":\"#000000\"}}", "secondary");
        rejects("{\"name\":\"A\",\"colors\":{\"primary\":\"#000000\",\"secondary\":\"#ffffff\",\"tertiary\":\"#ffffff\"}}", "unknown key");
        rejects("{\"name\":\"A\",\"colors\":{\"primary\":\"#000000\",\"secondary\":\"#ffffff\"},\"motto\":\"x\"}", "unknown key motto");
        rejects("{\"name\":\"§cRed\",\"colors\":{\"primary\":\"#000000\",\"secondary\":\"#ffffff\"}}", "formatting");
        rejects("{\"name\":\"A\\nB\",\"colors\":{\"primary\":\"#000000\",\"secondary\":\"#ffffff\"}}", "control");
        rejects("{\"name\":\"A\",\"colors\":{\"primary\":\"#000000\",\"secondary\":\"#ffffff\"},\"settlementNames\":{\"Bad Id\":\"x\"}}", "must match");
        StringBuilder many = new StringBuilder("{");
        for (int i = 0; i <= KingdomIdentity.MAX_SETTLEMENTS; i++) many.append(i == 0 ? "" : ",").append("\"p").append(i).append("\":\"x\"");
        rejects("{\"name\":\"A\",\"colors\":{\"primary\":\"#000000\",\"secondary\":\"#ffffff\"},\"settlementNames\":" + many + "}}", "at most");
    }

    @Test void identitySurvivesSaveAndOldSavesLoadWithout(@TempDir Path directory) throws Exception {
        KingdomState state = new KingdomState();
        state.identity = parse(VALID);
        Path file = directory.resolve("state.json");
        WorldStateStore.save(file, Map.of("king_a", state, "king_b", new KingdomState()), 0);
        var loaded = WorldStateStore.load(file, 0).kingdoms();
        assertEquals("Ashen Vale", loaded.get("king_a").identity.name);
        assertEquals("Old Hearth", loaded.get("king_a").identity.settlementNames.get("home"));
        assertNull(loaded.get("king_b").identity);
    }

    @Test void rolesFollowTitlesAndWeapons() {
        assertEquals(AppearanceRole.ROYAL, AppearanceRole.of(true, "Citizen"));
        assertEquals(AppearanceRole.COMMONER, AppearanceRole.of(false, "Citizen"));
        assertEquals(AppearanceRole.COMMONER, AppearanceRole.of(false, " "));
        assertEquals(AppearanceRole.OFFICER, AppearanceRole.of(false, "Treasurer"));
        assertEquals(AppearanceRole.SOLDIER, AppearanceRole.of(false, "Squad Leader"));
        assertEquals(AppearanceRole.SOLDIER, AppearanceRole.of(false, "Gate Guard"));
        assertEquals(AppearanceRole.SOLDIER, AppearanceRole.COMMONER.armed(true));
        assertEquals(AppearanceRole.SOLDIER, AppearanceRole.OFFICER.armed(true));
        assertEquals(AppearanceRole.OFFICER, AppearanceRole.OFFICER.armed(false));
        assertEquals(AppearanceRole.ROYAL, AppearanceRole.ROYAL.armed(true));
        assertNull(AppearanceRole.byOrdinal(-1));
        assertNull(AppearanceRole.byOrdinal(AppearanceRole.values().length));
        assertEquals(AppearanceRole.NONE, AppearanceRole.byOrdinal(0));
    }

    @Test void clothingBlendsTowardKingdomColor() {
        assertEquals(0xff123456, Palette.clothing(0x123456, Palette.NO_COLOR, 0.65));
        assertEquals(0xffff0000, Palette.clothing(0x0000ff, 0xff0000, 1));
        assertEquals(0xff800080, Palette.blend(0xff0000, 0x0000ff, 0.5), "midpoint rounds half up");
        assertEquals(0xff000000, Palette.blend(0x000000, 0xffffff, -2), "weight is clamped");
        assertEquals(0xffffffff, Palette.shade(0xfff0f0f0, 40), "channels clamp at 255");
        assertEquals(0x00000000, Palette.shade(0x00101010, -40), "alpha kept, channels clamp at 0");
        assertEquals(0x0a0b0c, Palette.parseHex("#0A0b0C"));
        assertThrows(IllegalArgumentException.class, () -> Palette.parseHex("0a0b0c"));
    }

    @Test void lruEvictsLeastRecentlyUsedWithinBound() {
        List<String> evicted = new ArrayList<>();
        BoundedLru<String, Integer> cache = new BoundedLru<>(2, (key, value) -> evicted.add(key));
        cache.put("a", 1);
        cache.put("b", 2);
        cache.get("a");
        cache.put("c", 3);
        assertEquals(List.of("b"), evicted);
        assertEquals(2, cache.size());
        assertTrue(cache.containsKey("a") && cache.containsKey("c"));
        cache.clear();
        assertTrue(evicted.containsAll(List.of("a", "c")));
        assertTrue(cache.isEmpty());
        assertThrows(IllegalArgumentException.class, () -> new BoundedLru<String, Integer>(0, (k, v) -> {}));
    }

    @Test void nameTagsUseIdentityNameAndReadPlainly() {
        assertEquals("King Edmund", NameTags.king("king_a", null, 2, "Edmund"), "unnamed realm: never the config id");
        assertEquals("Fallen King Edmund", NameTags.fallenKing("Edmund"), "collapsed realm");
        assertEquals("Iron Pact", com.swishhyy.artificialsovereignty.identity.RealmNames.of(null, "Iron Pact"), "the government's name counts as the realm's");
        assertEquals(com.swishhyy.artificialsovereignty.identity.RealmNames.UNNAMED, com.swishhyy.artificialsovereignty.identity.RealmNames.orUnnamed(null, ""));
        KingdomIdentity identity = parse(VALID);
        assertEquals("King Edmund of Ashen Vale", NameTags.king("king_a", identity, 2, "Edmund"));
        assertEquals("King Ashen Vale", NameTags.king("king_a", identity, 1, "Ashen Vale"), "no repeated realm when it is his name");
        assertTrue(NameTags.isKing(NameTags.MARK + NameTags.king("king_a", null, 1, "Edmund")));
        assertTrue(NameTags.isKing(NameTags.MARK + NameTags.king("king_a", identity, 1, "Edmund")));
        assertNotEquals(com.swishhyy.artificialsovereignty.identity.Palette.factionDefault("king_1", 0),
            com.swishhyy.artificialsovereignty.identity.Palette.factionDefault("king_2", 0), "default faction colours differ");
        String uuid = "01234567-89ab-cdef-0123-456789abcdef";
        String generated = com.swishhyy.artificialsovereignty.identity.PersonalNames.generated(uuid);
        assertEquals(generated + " of Ashen Vale", NameTags.citizen("king_a", identity, "Smith", uuid, null), "no title in the tag");
        assertEquals(generated + " of Ashen Vale", NameTags.citizen("king_a", identity, "Citizen", uuid, null));
        assertFalse(NameTags.citizen("king_a", null, "Citizen", uuid, null).contains("01234567"), "tags show names, not UUIDs");
    }
}
