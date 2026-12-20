package com.swishhyy.artificialsovereignty.mixin;

import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Prevent vanilla profession/POI behavior from fighting the sovereign's state machine. */
@Mixin(Villager.class)
public abstract class ControlledVillagerMixin {
    @Inject(method = "customServerAiStep", at = @At("HEAD"), cancellable = true)
    private void sovereignty$replaceBrainTick(ServerLevel level, CallbackInfo callback) {
        if (!SovereigntyGame.isControlled((Villager) (Object) this)) return;
        com.swishhyy.artificialsovereignty.world.survival.SurvivalReflex.tick(level, (Villager) (Object) this);
        com.swishhyy.artificialsovereignty.world.navigation.CitizenMotion.tick(level, (Villager) (Object) this);
        callback.cancel();
    }
}
