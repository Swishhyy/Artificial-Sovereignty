package com.swishhyy.artificialsovereignty.world.succession;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import java.io.IOException;
import java.util.Map;

/**
 * The narrow slice of the running game that war and succession code needs beyond a single action or
 * decision: the entity index, administrator rules and the ability to seat a kingdom in a reserved King slot.
 * Server thread only.
 */
public interface Realm {
    ModConfiguration config();

    /** Read-only view of every kingdom. */
    Map<String, KingdomState> kingdoms();

    /** King id of the kingdom this King or citizen UUID belongs to, or null. */
    String kingdomOf(String uuid);

    /** The loaded villager, or null when not loaded (never evidence of death). */
    Citizen loaded(MinecraftServer server, String uuid);

    /** True when world edits are off or the position is in an administrator protected area. */
    boolean editRefused(ServerLevel level, BlockPos pos);

    /** True when the position is in an administrator protected area, where no war act is allowed. */
    boolean isProtected(ServerLevel level, BlockPos pos);

    /** The current succession.json rules. */
    SuccessionSettings succession();

    /**
     * Enables the administrator-configured King slot {@code kingId} in config.json. Call before moving any
     * citizen, so a failed write changes nothing. The caller must have checked the slot is vacant.
     */
    void enable(String kingId) throws IOException;

    /** Seats {@code state} under the enabled slot {@code kingId} and re-indexes entities. */
    void seat(String kingId, KingdomState state);

    /** Rebuilds the UUID-to-kingdom index after citizens moved between kingdoms. */
    void reindex();

    void event(MinecraftServer server, String kingId, String category, String summary);

    void save();

    /** Switches the King's configured model (one the administrator listed) and saves config.json. */
    void setModel(String kingId, String model) throws IOException;
}
