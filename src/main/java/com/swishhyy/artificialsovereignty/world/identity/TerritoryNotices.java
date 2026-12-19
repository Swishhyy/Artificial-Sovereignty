package com.swishhyy.artificialsovereignty.world.identity;

import com.swishhyy.artificialsovereignty.identity.SettlementLabels;
import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Shows a player the realm, district or settlement name above the hotbar when they walk into a different one
 * inside a kingdom's claim. Server thread only; remembers one label per online player.
 */
final class TerritoryNotices {
    private final Map<UUID, String> shown = new HashMap<>();

    void tick(MinecraftServer server, Map<String, KingdomState> kingdoms) {
        Map<UUID, String> next = new HashMap<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            String label = label((ServerLevel) player.level(), player, kingdoms);
            if (label == null) continue;
            next.put(player.getUUID(), label);
            if (!label.equals(shown.get(player.getUUID()))) player.sendOverlayMessage(Component.literal(label));
        }
        shown.clear();
        shown.putAll(next);
    }

    void clear() {
        shown.clear();
    }

    private static String label(ServerLevel level, ServerPlayer player, Map<String, KingdomState> kingdoms) {
        String owner = SovereigntyGame.claimOwnerAt(level, player.blockPosition());
        KingdomState kingdom = owner == null ? null : kingdoms.get(owner);
        if (kingdom == null) return null;
        return SettlementLabels.label(owner, kingdom.identity, GeographyMemory.of(kingdom).places(),
            level.dimension().identifier().toString(), player.getBlockX(), player.getBlockZ());
    }
}
