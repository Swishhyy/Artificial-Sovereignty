package com.swishhyy.artificialsovereignty.world.identity;

import com.swishhyy.artificialsovereignty.identity.KingdomIdentity;
import com.swishhyy.artificialsovereignty.identity.NameTags;
import com.swishhyy.artificialsovereignty.identity.Palette;
import net.minecraft.network.chat.Component;

/** Name tags as chat components: a flag mark in the kingdom's primary colour, then the plain tag text. */
public final class TagText {
    private TagText() {}

    public static Component king(String kingId, com.swishhyy.artificialsovereignty.world.KingdomState state, int generation, String personalName) {
        String tag = state.collapsed ? NameTags.fallenKing(personalName) : NameTags.king(realm(kingId, state), personalName);
        return of(kingId, state.identity, tag);
    }

    public static Component citizen(String kingId, com.swishhyy.artificialsovereignty.world.KingdomState state, String title, String uuid, String givenName) {
        String tag = state.collapsed ? NameTags.exiled(uuid, givenName) : NameTags.citizen(realm(kingId, state), uuid, givenName);
        return of(kingId, state.identity, tag);
    }

    /** The kingdom's chosen name (or its government's), or null when it has none yet. */
    public static String realm(String kingId, com.swishhyy.artificialsovereignty.world.KingdomState state) {
        return com.swishhyy.artificialsovereignty.identity.RealmNames.of(state.identity, state.government.name);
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
