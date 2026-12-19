package com.swishhyy.artificialsovereignty.world.governance;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import java.util.Map;

/** What civic mechanics may read and record in the game, supplied by the game on the server thread. */
public interface CivicWorld {
    ModConfiguration config();

    Map<String, KingdomState> kingdoms();

    /** Loaded villager, or null when unloaded (never evidence of death). */
    Villager villager(MinecraftServer server, String uuid);

    boolean inClaim(KingdomState state, ServerLevel level, BlockPos pos);

    void event(MinecraftServer server, String kingId, String category, String summary);

    void save();

    /** Whether this King is configured and enabled. */
    default boolean active(String kingId) {
        return config().kings().stream().anyMatch(king -> king.enabled() && king.id().equals(kingId));
    }

    default Villager king(MinecraftServer server, KingdomState state) {
        return villager(server, state.kingUuid);
    }

    static long day(MinecraftServer server) {
        return server.overworld().getGameTime() / 24000L;
    }
}
