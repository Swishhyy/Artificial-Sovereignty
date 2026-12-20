package com.swishhyy.artificialsovereignty.world.observation;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.server.MinecraftServer;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import java.util.Map;

/** Read-only inputs for building one King's strategic observation on the server thread. */
public record ObservationContext(MinecraftServer server, ModConfiguration config, ModConfiguration.King settings,
                                 KingdomState kingdom, Citizen king, Map<String, KingdomState> kingdoms) {
    public String kingId() {
        return settings.id();
    }

    public long day() {
        return server.overworld().getGameTime() / 24000L;
    }
}
