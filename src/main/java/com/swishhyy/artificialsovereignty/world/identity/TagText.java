package com.swishhyy.artificialsovereignty.world.identity;

import com.swishhyy.artificialsovereignty.identity.KingdomIdentity;
import com.swishhyy.artificialsovereignty.identity.NameTags;
import com.swishhyy.artificialsovereignty.identity.Palette;
import net.minecraft.network.chat.Component;

/** Name tags as chat components: a flag mark in the kingdom's primary colour, then the plain tag text. */
public final class TagText {
    private TagText() {}

    public static Component king(String kingId, KingdomIdentity identity, int generation, String personalName) {
        return of(kingId, identity, NameTags.king(kingId, identity, generation, personalName));
    }

    public static Component citizen(String kingId, KingdomIdentity identity, String title, String uuid, String givenName) {
        return of(kingId, identity, NameTags.citizen(kingId, identity, title, uuid, givenName));
    }

    /** The kingdom's primary colour, or its default until the King chooses one. */
    public static int primary(String kingId, KingdomIdentity identity) {
        int chosen = identity == null ? Palette.NO_COLOR : identity.primaryRgb();
        return chosen == Palette.NO_COLOR ? Palette.factionDefault(kingId, 0) : chosen;
    }

    public static int secondary(String kingId, KingdomIdentity identity) {
        int chosen = identity == null ? Palette.NO_COLOR : identity.secondaryRgb();
        return chosen == Palette.NO_COLOR ? Palette.factionDefault(kingId, 1) : chosen;
    }

    private static Component of(String kingId, KingdomIdentity identity, String tag) {
        return Component.literal(NameTags.MARK).withColor(primary(kingId, identity)).append(Component.literal(tag));
    }
}
