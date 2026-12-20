package com.swishhyy.artificialsovereignty.world;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.swishhyy.artificialsovereignty.update.UpdateService;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.Permissions;
import static com.swishhyy.artificialsovereignty.world.SovereigntyGame.safe;

/**
 * "/sovereignty update check|status|download|apply" for administrators. Work runs on the updater thread;
 * the reply hops back to the server thread. Every result is also logged, which is where a dedicated
 * server console sees it.
 */
final class UpdateCommand {
    private static final int MAX_REPLY = 1200;
    private static final String UNAVAILABLE = "Updater unavailable: this build's version is not a semantic version.";

    private UpdateCommand() {}

    static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) ->
            dispatcher.register(Commands.literal("sovereignty").then(Commands.literal("update")
                .requires(net.minecraft.commands.Commands.hasPermission(new net.minecraft.server.permissions.PermissionCheck.Require(Permissions.COMMANDS_ADMIN)))
                .then(Commands.literal("status").executes(ctx -> {
                    reply(ctx.getSource(), UpdateService.get().map(UpdateService::status).orElse(UNAVAILABLE));
                    return 1;
                }))
                .then(step("check", UpdateService::check))
                .then(step("download", UpdateService::download))
                .then(step("apply", UpdateService::apply)))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> step(String name, Function<UpdateService, CompletableFuture<String>> work) {
        return Commands.literal(name).executes(ctx -> {
            CommandSourceStack source = ctx.getSource();
            var service = UpdateService.get();
            if (service.isEmpty()) { reply(source, UNAVAILABLE); return 0; }
            source.sendSuccess(() -> Component.literal("Update " + name + " started..."), false);
            work.apply(service.get()).thenAccept(message -> source.getServer().execute(() -> reply(source, message)));
            return 1;
        });
    }

    private static void reply(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(safe(text, MAX_REPLY)), false);
    }
}
