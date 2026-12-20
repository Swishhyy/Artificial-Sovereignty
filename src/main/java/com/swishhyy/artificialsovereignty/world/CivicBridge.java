package com.swishhyy.artificialsovereignty.world;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.world.governance.CivicWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import java.util.Map;

/** The game's view for civic mechanics; each call goes straight to the running game. */
record CivicBridge(SovereigntyGame game) implements CivicWorld {
    @Override public ModConfiguration config() {
        return game.configuration();
    }

    @Override public Map<String, KingdomState> kingdoms() {
        return game.kingdoms();
    }

    @Override public Citizen villager(MinecraftServer server, String uuid) {
        return game.villagerEntity(server, uuid);
    }

    @Override public boolean inClaim(KingdomState state, ServerLevel level, BlockPos pos) {
        return game.inClaim(state, level, pos);
    }

    @Override public void event(MinecraftServer server, String kingId, String category, String summary) {
        game.appendEvent(server, kingId, category, summary);
    }

    @Override public void save() {
        game.save();
    }
}
