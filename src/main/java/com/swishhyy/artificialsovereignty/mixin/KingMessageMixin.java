package com.swishhyy.artificialsovereignty.mixin;

import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ParseBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets players /msg, /tell or /w a King by id or name, as if the King were a player. Player names always win. */
@Mixin(Commands.class)
public abstract class KingMessageMixin {
    @Inject(method = "performCommand", at = @At("HEAD"), cancellable = true)
    private static void sovereignty$messageKing(CommandSourceStack source, ParseBox.Result parse, String command, CallbackInfo callback) {
        if (SovereigntyGame.whisperToKing(source, command)) callback.cancel();
    }
}
