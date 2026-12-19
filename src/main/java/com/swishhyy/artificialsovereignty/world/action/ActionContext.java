package com.swishhyy.artificialsovereignty.world.action;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Everything a primitive may touch while running one step for one citizen, on the server thread.
 * Permission checks are supplied by the game so primitives cannot bypass claims or hostility rules.
 */
public record ActionContext(MinecraftServer server, ModConfiguration.King settings, KingdomState kingdom,
                            CitizenState citizen, Villager actor, Villager king,
                            Predicate<BlockPos> mayEdit, Predicate<LivingEntity> mayAttack,
                            Consumer<String> report) {
    public ServerLevel level() {
        return (ServerLevel) actor.level();
    }

    public String kingId() {
        return settings.id();
    }

    /** Ticks spent in the current action state; primitives use it to pace multi-tick work. */
    public int actionTicks() {
        return citizen.actionTicks;
    }
}
