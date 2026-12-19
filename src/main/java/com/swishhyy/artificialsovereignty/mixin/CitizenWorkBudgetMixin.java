package com.swishhyy.artificialsovereignty.mixin;

import com.swishhyy.artificialsovereignty.performance.WorkBudget;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.Path;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.Set;

/** Counts path searches (and their time) made during a citizen step for the per-tick pathfinding budget. */
@Mixin(PathNavigation.class)
public abstract class CitizenWorkBudgetMixin {
    @Unique
    private long sovereignty$pathStarted;

    @Inject(method = "createPath(Ljava/util/Set;IZIF)Lnet/minecraft/world/level/pathfinder/Path;", at = @At("HEAD"))
    private void sovereignty$startPath(Set<BlockPos> targets, int regionOffset, boolean offsetUpward, int accuracy,
                                       float maxDistance, CallbackInfoReturnable<Path> callback) {
        if (WorkBudget.CITIZEN_WORK.counting()) sovereignty$pathStarted = System.nanoTime();
    }

    @Inject(method = "createPath(Ljava/util/Set;IZIF)Lnet/minecraft/world/level/pathfinder/Path;", at = @At("RETURN"))
    private void sovereignty$finishPath(Set<BlockPos> targets, int regionOffset, boolean offsetUpward, int accuracy,
                                        float maxDistance, CallbackInfoReturnable<Path> callback) {
        if (WorkBudget.CITIZEN_WORK.counting()) WorkBudget.CITIZEN_WORK.recordPathfind(System.nanoTime() - sovereignty$pathStarted);
    }
}
