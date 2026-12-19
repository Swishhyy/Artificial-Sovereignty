package com.swishhyy.artificialsovereignty.world.players;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.npc.villager.Villager;

/** What player and diplomacy features may read and record in the game; supplied by the game, server thread only. */
public interface KingdomHost {
    ModConfiguration configuration();

    /** Every kingdom, including collapsed ones; read-only. */
    Map<String, KingdomState> kingdoms();

    /** The loaded villager, or null when it is not loaded (which never means it died). */
    Villager villager(MinecraftServer server, String uuid);

    void event(MinecraftServer server, String kingId, String category, String summary);

    /** Queues a save of the world's kingdom state. */
    void save();

    /** The kingdom if it is enabled in the configuration and not collapsed, else null. */
    default KingdomState standing(String id) {
        KingdomState state = kingdoms().get(id);
        boolean enabled = configuration().kings().stream().anyMatch(king -> king.enabled() && king.id().equals(id));
        return state == null || state.collapsed || !enabled ? null : state;
    }

    default Villager king(MinecraftServer server, KingdomState state) {
        return villager(server, state.kingUuid);
    }

    /** Brings the King's next strategic review forward so it can respond to what just happened. */
    default void nudge(MinecraftServer server, KingdomState state) {
        state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + 40);
    }
}
