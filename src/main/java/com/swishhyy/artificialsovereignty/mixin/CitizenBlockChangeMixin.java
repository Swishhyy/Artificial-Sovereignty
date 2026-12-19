package com.swishhyy.artificialsovereignty.mixin;

import com.swishhyy.artificialsovereignty.performance.WorkBudget;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Counts block changes made during a citizen step for the per-tick block-change budget. */
@Mixin(Level.class)
public abstract class CitizenBlockChangeMixin {
    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("RETURN"))
    private void sovereignty$countChange(BlockPos pos, BlockState state, int flags, int recursionLeft,
                                         CallbackInfoReturnable<Boolean> callback) {
        if (callback.getReturnValueZ()) WorkBudget.CITIZEN_WORK.recordPlacement();
    }
}
