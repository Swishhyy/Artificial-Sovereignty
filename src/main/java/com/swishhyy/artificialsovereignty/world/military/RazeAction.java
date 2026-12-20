package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.military.WarfareSettings;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import java.util.Map;

/**
 * "raze": break one block inside the claim of a King we declared war on, at survival speed with the held
 * tool; the block's real drops go to the actor. Needs warfare.json allowWarDestruction. Containers and
 * other block entities are never broken (use plunder to empty them).
 */
public final class RazeAction implements WorldAction {
    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        if (!WarfareSettings.active().allowWarDestruction()) throw new IllegalArgumentException("the server does not allow destruction in war");
        BlockPos pos = GatheringSupport.position(context, arguments);
        String enemy = WarZone.enemyClaim(context, pos);
        if (!GatheringSupport.loaded(context.level(), pos)) return Outcome.FAILURE;
        BlockState state = context.level().getBlockState(pos);
        if (state.isAir() || state.getDestroySpeed(context.level(), pos) < 0 || context.level().getBlockEntity(pos) != null)
            throw new IllegalArgumentException(pos.toShortString() + " holds nothing raze can break");
        Outcome approach = GatheringSupport.approach(context, pos, GatheringSupport.REACH);
        if (approach != Outcome.SUCCESS) return approach;
        if (context.actionTicks() < GatheringSupport.breakAttempts(context, state, pos)) return Outcome.RUNNING;
        if (!GatheringSupport.breakAndCollect(context, pos)) return Outcome.FAILURE;
        WarZone.record(context, enemy, "razed " + BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath() + " at " + pos.toShortString() + " in " + enemy + "'s claim");
        return Outcome.SUCCESS;
    }
}
