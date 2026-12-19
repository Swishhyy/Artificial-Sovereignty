package com.swishhyy.artificialsovereignty.world.decision;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.server.MinecraftServer;
import java.util.Map;

/**
 * Read access a decision handler needs while preparing a change. Handlers must not mutate
 * anything in {@code prepare}; all mutation happens in the returned applier.
 */
public record DecisionContext(MinecraftServer server, ModConfiguration config, ModConfiguration.King settings,
                              KingdomState kingdom, Map<String, KingdomState> kingdoms, EventSink events) {
    @FunctionalInterface
    public interface EventSink {
        void append(String kingId, String category, String summary);
    }

    public String kingId() {
        return settings.id();
    }

    public long tick() {
        return server.getTickCount();
    }

    public long day() {
        return server.overworld().getGameTime() / 24000L;
    }
}
