package com.swishhyy.artificialsovereignty.world.action;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Everything a primitive may touch while running one step for one citizen, on the server thread.
 * Permission checks are supplied by the game so primitives cannot bypass claims or hostility rules.
 */
public record ActionContext(MinecraftServer server, ModConfiguration.King settings, KingdomState kingdom,
                            CitizenState citizen, Citizen actor, Citizen king,
                            Predicate<BlockPos> mayEdit, Predicate<LivingEntity> mayAttack,
                            Consumer<String> report, Predicate<BlockPos> mayPass) {
    /** Without a wider right of way, getting past obstacles is allowed only where editing is. */
    public ActionContext(MinecraftServer server, ModConfiguration.King settings, KingdomState kingdom, CitizenState citizen, Citizen actor,
                         Citizen king, Predicate<BlockPos> mayEdit, Predicate<LivingEntity> mayAttack, Consumer<String> report) {
        this(server, settings, kingdom, citizen, actor, king, mayEdit, mayAttack, report, mayEdit);
    }

    /** This context for working a way past an obstacle: it may also dig, bridge and pillar on unclaimed land. */
    public ActionContext passing() {
        return new ActionContext(server, settings, kingdom, citizen, actor, king, mayPass, mayAttack, report, mayPass);
    }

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
