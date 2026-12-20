package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.identity.BannerDesign;
import com.swishhyy.artificialsovereignty.identity.KingdomBanner;
import com.swishhyy.artificialsovereignty.identity.KingdomIdentity;
import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class KingdomBannerTest {
    @Test
    void bannerFollowsTheKingdomColoursUntilTheKingDesignsItsOwn() {
        var identity = new KingdomIdentity();
        identity.primary = "#B02E26";
        identity.secondary = "#FED83D";
        BannerDesign drawn = KingdomBanner.of("north", identity);
        assertEquals("red", drawn.base());
        assertTrue(drawn.layers().stream().allMatch(layer -> layer.color().equals("yellow")));

        identity.secondary = "#B02E26";
        assertEquals("white", KingdomBanner.of("north", identity).layers().getFirst().color(), "same colour twice still shows a mark");

        identity.banner = new BannerDesign("blue", List.of(new BannerDesign.Layer("cross", "white")));
        assertSame(identity.banner, KingdomBanner.of("north", identity));
        assertEquals("red", KingdomBanner.fromColors("north", identity).base());

        assertNotNull(KingdomBanner.of("south", null).base(), "kingdoms without an identity use their default colours");
    }
}
