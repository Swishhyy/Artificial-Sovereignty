package com.swishhyy.artificialsovereignty.mixin;

import com.swishhyy.artificialsovereignty.performance.WorkBudget;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Counts block positions iterated by box scans during a citizen step for the per-tick scan budget. */
@Mixin(BlockPos.class)
public abstract class CitizenBlockScanMixin {
    @Inject(method = "betweenClosed(IIIIII)Ljava/lang/Iterable;", at = @At("HEAD"))
    private static void sovereignty$countScan(int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
                                              CallbackInfoReturnable<Iterable<BlockPos>> callback) {
        if (WorkBudget.CITIZEN_WORK.counting())
            WorkBudget.CITIZEN_WORK.recordScan((long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1));
    }
}
