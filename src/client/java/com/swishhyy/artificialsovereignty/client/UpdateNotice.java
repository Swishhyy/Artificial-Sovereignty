package com.swishhyy.artificialsovereignty.client;

import com.swishhyy.artificialsovereignty.update.UpdateService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;

/**
 * Tells the local player, once per game session, that this install's opt-in updater found a newer release.
 * It reads the updater state in this JVM, so it describes this client's own mod jar, not a remote server's.
 */
final class UpdateNotice {
    private static boolean shown;

    private UpdateNotice() {}

    static void show(Minecraft client) {
        if (shown || client.player == null) return;
        UpdateService.get().flatMap(UpdateService::notice).ifPresent(notice -> {
            shown = true;
            SystemToast.add(client.gui.toastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                Component.literal("Artificial Sovereignty update"), Component.literal("A newer release is available."));
            client.player.sendSystemMessage(Component.literal(notice));
        });
    }
}
