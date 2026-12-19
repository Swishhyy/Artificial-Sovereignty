package com.swishhyy.artificialsovereignty;

import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.behavior.PrimitiveCatalog;
import com.swishhyy.artificialsovereignty.identity.AppearanceRole;
import com.swishhyy.artificialsovereignty.identity.ArmorColors;
import com.swishhyy.artificialsovereignty.identity.BannerDesign;
import com.swishhyy.artificialsovereignty.identity.CitizenNamesField;
import com.swishhyy.artificialsovereignty.identity.KingdomIdentity;
import com.swishhyy.artificialsovereignty.identity.NameTags;
import com.swishhyy.artificialsovereignty.identity.Outfit;
import com.swishhyy.artificialsovereignty.identity.SettlementLabels;
import com.swishhyy.artificialsovereignty.navigation.Place;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.WorldStateStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class IdentityWave3Test {
    private static final String FULL = """
        {"name":"Ashen Vale","colors":{"primary":"#aa3311","secondary":"#ffd700"},
         "settlementNames":{"home":"Old Hearth"},
         "banner":{"base":"white","layers":[{"pattern":"stripe_center","color":"red"},{"pattern":"border","color":"black"}]},
         "districts":{"market":{"name":"Market Ward","x":100,"z":-50,"radius":20}}}""";
    private static final String UUID_A = "01234567-89ab-cdef-0123-456789abcdef";

    private static KingdomIdentity parse(String json) {
        return KingdomIdentity.parse(JsonParser.parseString(json));
    }

    private static void rejects(String json, String fragment) {
        var error = assertThrows(IllegalArgumentException.class, () -> parse(json));
        assertTrue(error.getMessage().contains(fragment), error.getMessage());
    }

    private static String withBanner(String banner) {
        return "{\"name\":\"V\",\"colors\":{\"primary\":\"#000000\",\"secondary\":\"#ffffff\"},\"banner\":" + banner + "}";
    }

    @Test void bannerAndDistrictsParseAndShowInTheSummary() {
        KingdomIdentity identity = parse(FULL);
        assertEquals("white", identity.banner.base());
        assertEquals(new BannerDesign.Layer("stripe_center", "red"), identity.banner.layers().getFirst());
        assertEquals("Market Ward", identity.districts.get("market").name());
        String summary = identity.summary();
        assertTrue(summary.contains("banner white banner with red stripe_center, black border"), summary);
        assertTrue(summary.contains("market=Market Ward@100,-50r20"), summary);
    }

    @Test void invalidBannersAndDistrictsAreRejectedWithTheReason() {
        rejects(withBanner("{\"base\":\"chartreuse\"}"), "dye color");
        rejects(withBanner("{\"base\":\"white\",\"layers\":[{\"pattern\":\"dragon\",\"color\":\"red\"}]}"), "Unknown banner pattern dragon");
        rejects(withBanner("{\"base\":\"white\",\"layers\":[{\"pattern\":\"border\",\"color\":\"red\",\"x\":1}]}"), "unknown key x");
        String seven = "{\"pattern\":\"border\",\"color\":\"red\"},".repeat(7);
        rejects(withBanner("{\"base\":\"white\",\"layers\":[" + seven.substring(0, seven.length() - 1) + "]}"), "at most 6");
        rejects(FULL.replace("\"radius\":20", "\"radius\":500"), "radius must be a whole number 4-128");
        rejects(FULL.replace("\"x\":100", "\"x\":1.5"), "x must be a whole number");
        rejects(FULL.replace("\"Market Ward\"", "\"Market\\u0000Ward\""), "control");
    }

    @Test void designsTrackHowFarARealBannerIsWoven() {
        BannerDesign design = parse(FULL).banner;
        var stripe = new BannerDesign.Layer("stripe_center", "red");
        var border = new BannerDesign.Layer("border", "black");
        assertTrue(design.startedBy("white", List.of()));
        assertEquals(stripe, design.next(List.of()));
        assertEquals(border, design.next(List.of(stripe)));
        assertNull(design.next(List.of(stripe, border)));
        assertTrue(design.finishedBy("white", List.of(stripe, border)));
        assertFalse(design.startedBy("blue", List.of()), "wrong base color");
        assertFalse(design.startedBy("white", List.of(border)), "layers out of order cannot be finished");
        assertFalse(design.finishedBy("white", List.of(stripe)));
    }

    @Test void districtsWinOverSettlementsAndSettlementsNeedANearbyNamedPlace() {
        KingdomIdentity identity = parse(FULL);
        Map<String, Place> places = Map.of("home", new Place(0, 64, 0, "minecraft:overworld", null, 1));
        assertEquals("Ashen Vale - Market Ward", SettlementLabels.label("king_a", identity, places, "minecraft:overworld", 110, -60));
        assertEquals("Ashen Vale - Old Hearth", SettlementLabels.label("king_a", identity, places, "minecraft:overworld", 30, 30));
        assertEquals("Ashen Vale", SettlementLabels.label("king_a", identity, places, "minecraft:overworld", 60, 0));
        assertEquals("Ashen Vale", SettlementLabels.label("king_a", identity, places, "minecraft:the_nether", 0, 0));
        assertEquals("king_a", SettlementLabels.label("king_a", null, places, "minecraft:overworld", 0, 0));
    }

    @Test void outfitsComeFromTitleWordsAndTradesAreNotOffices() {
        assertEquals(Outfit.FARMER, Outfit.of("Wheat Farmer"));
        assertEquals(Outfit.SMITH, Outfit.of("Blacksmith"));
        assertEquals(Outfit.MINER, Outfit.of("Deep Miner"));
        assertEquals(Outfit.WOODCUTTER, Outfit.of("Lumberjack"));
        assertEquals(Outfit.PLAIN, Outfit.of("Treasurer"));
        assertEquals(Outfit.PLAIN, Outfit.of(null));
        assertEquals(AppearanceRole.COMMONER, AppearanceRole.of(false, "Farmer"));
        assertEquals(AppearanceRole.OFFICER, AppearanceRole.of(false, "Head Farmer"));
        assertEquals(AppearanceRole.OFFICER, AppearanceRole.of(false, "Treasurer"));
        assertEquals(AppearanceRole.SOLDIER, AppearanceRole.of(false, "Mine Guard"));
        assertNull(Outfit.byOrdinal(Outfit.values().length));
        assertEquals(Outfit.PLAIN, Outfit.byOrdinal(0));
    }

    @Test void armorColorsComeFromRecognisableArmorOnly() {
        assertEquals(0xffc9ccd1, ArmorColors.of("iron_chestplate", 0));
        assertEquals(0xff123456, ArmorColors.of("leather_boots", 0x123456));
        assertEquals(0xffffffff, ArmorColors.of("leather_helmet", 0xffffff), "white leather is still visible");
        assertEquals(ArmorColors.NONE, ArmorColors.of("iron_sword", 0));
        assertEquals(ArmorColors.NONE, ArmorColors.of("carved_pumpkin", 0));
        assertEquals(ArmorColors.NONE, ArmorColors.of("", 0));
    }

    @Test void citizenNamesAreBoundedPrintableAndClearable() {
        var names = CitizenNamesField.parse(JsonParser.parseString("{\"" + UUID_A + "\":\" Aldric \",\"other\":\"\"}"));
        assertEquals("Aldric", names.get(UUID_A));
        assertTrue(names.containsKey("other"));
        assertNull(names.get("other"));
        assertThrows(IllegalArgumentException.class, () -> CitizenNamesField.parse(JsonParser.parseString("{\"a\":\"" + "x".repeat(25) + "\"}")));
        assertThrows(IllegalArgumentException.class, () -> CitizenNamesField.parse(JsonParser.parseString("{\"a\":\"\\u00a7cRed\"}")));
        assertThrows(IllegalArgumentException.class, () -> CitizenNamesField.parse(JsonParser.parseString("[]")));
        assertEquals("AS Smith Aldric [Ashen Vale]", NameTags.citizen("king_a", parse(FULL), "Smith", UUID_A, "Aldric"));
        assertEquals("AS Smith " + com.swishhyy.artificialsovereignty.identity.PersonalNames.generated(UUID_A) + " [king_a]",
            NameTags.citizen("king_a", null, "Smith", UUID_A, null));
    }

    @Test void bannerPrimitivesAreCatalogued() {
        assertTrue(PrimitiveCatalog.contains("loom_banner"));
        assertTrue(PrimitiveCatalog.contains("place_banner"));
    }

    @Test void bannerDistrictsAndNamesSurviveSaveAndOlderSavesLoad(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("state.json");
        var state = new KingdomState();
        state.identity = parse(FULL);
        var citizen = new CitizenState();
        citizen.uuid = UUID_A;
        citizen.givenName = "Aldric";
        state.workers.add(citizen);
        WorldStateStore.save(file, Map.of("king_a", state, "old", new KingdomState()), 0);
        var loaded = WorldStateStore.load(file, 0).kingdoms();
        var identity = loaded.get("king_a").identity;
        assertEquals(state.identity.summary(), identity.summary());
        assertEquals(parse(FULL).banner, identity.banner);
        assertEquals("Ashen Vale - Market Ward", SettlementLabels.label("king_a", identity, Map.of(), "minecraft:overworld", 100, -50));
        assertEquals("Aldric", loaded.get("king_a").workers.getFirst().givenName);
        assertNull(loaded.get("old").identity);
    }
}
