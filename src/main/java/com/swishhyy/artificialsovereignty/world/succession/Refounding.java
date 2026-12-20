package com.swishhyy.artificialsovereignty.world.succession;

import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.server.MinecraftServer;

/** succession.json refoundCollapsed: survivors of a collapsed kingdom start a new realm in the same slot. */
public final class Refounding {
    private Refounding() {}

    /** Called each kingdom pass for a collapsed kingdom; does nothing unless enabled and citizens survive. */
    public static void refound(MinecraftServer server, Realm realm, String kingId, KingdomState state, SuccessionSettings settings) {
        if (!settings.refoundCollapsed() || !Realignment.refound(state)) return;
        realm.event(server, kingId, "succession", "The surviving citizens of a fallen realm gather to crown one of their own ("
            + state.workers.size() + " citizen(s)).");
        realm.save();
    }
}
