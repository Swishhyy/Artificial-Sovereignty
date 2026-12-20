package com.swishhyy.artificialsovereignty.world;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.arguments.StringArgument;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.Permissions;
import static com.swishhyy.artificialsovereignty.world.SovereigntyGame.safe;

/** Player-facing command registration. Operator mutations are permission-checked here. */
final class SovereigntyCommands {
    private SovereigntyCommands() {}

    static void register(SovereigntyGame game) {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) ->
            dispatcher.register(Commands.literal("sovereignty")
                .then(Commands.literal("status").executes(ctx -> {
                    // Shows providers, claim coordinates and objectives; players use /kingdom instead.
                    if (!ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) return 0;
                    ctx.getSource().sendSuccess(() -> Component.literal(game.status()), false);
                    return 1;
                }))
                .then(Commands.literal("perf").executes(ctx -> {
                    if (!ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) return 0;
                    ctx.getSource().sendSuccess(() -> Component.literal(game.performanceReport(ctx.getSource().getServer())), false);
                    return 1;
                }))
                .then(Commands.literal("reload").executes(ctx -> {
                    if (!ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) return 0;
                    try { game.reloadConfiguration(); }
                    catch (RuntimeException e) {
                        com.swishhyy.artificialsovereignty.ArtificialSovereignty.LOGGER.error("Configuration reload failed", e);
                        ctx.getSource().sendFailure(Component.literal("Invalid configuration; previous settings kept. "
                            + safe(ConfigurationLayers.describe(e), 400)));
                        return 0;
                    }
                    if (ctx.getSource().getPlayer() != null) game.ensureKingsNearPlayer(ctx.getSource().getPlayer());
                    ctx.getSource().sendSuccess(() -> Component.literal("Artificial Sovereignty configuration reloaded."), false);
                    return 1;
                }))
                .then(Commands.literal("panel").executes(ctx -> {
                    if (!ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER) || ctx.getSource().getPlayer() == null) return 0;
                    return game.panel(ctx.getSource().getServer(), ctx.getSource().getPlayer());
                }))
                .then(Commands.literal("addking").then(Commands.argument("king", StringArgument.word()).executes(ctx -> {
                    if (!ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) return 0;
                    try {
                        var next = game.configuration().addKing(StringArgumentType.getString(ctx, "king"));
                        game.updateConfiguration(next);
                        ctx.getSource().sendSuccess(() -> Component.literal("New disabled King created. Configure and enable it in the panel."), false);
                        if (ctx.getSource().getPlayer() != null) game.panel(ctx.getSource().getServer(), ctx.getSource().getPlayer());
                        return 1;
                    } catch (Exception e) { ctx.getSource().sendFailure(Component.literal("Cannot add King: " + safe(e.getMessage(), 150))); return 0; }
                })))
                .then(Commands.literal("limit").then(Commands.argument("field", StringArgument.word())
                    .then(Commands.argument("value", StringArgument.word()).executes(ctx -> {
                        if (!ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) return 0;
                        try {
                            var next = game.configuration().editLimits(StringArgumentType.getString(ctx, "field"), StringArgumentType.getString(ctx, "value"));
                            game.updateConfiguration(next);
                            ctx.getSource().sendSuccess(() -> Component.literal("Limits saved."), false);
                            return 1;
                        } catch (Exception e) { ctx.getSource().sendFailure(Component.literal("Invalid limit: " + safe(e.getMessage(), 150))); return 0; }
                    }))))
                .then(Commands.literal("setting")
                    .then(Commands.argument("scope", StringArgument.word())
                    .then(Commands.argument("field", StringArgument.word())
                    .then(Commands.argument("value", StringArgument.word()).executes(ctx -> {
                        if (!ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) return 0;
                        try {
                            AdminCommands.editSetting(game, StringArgumentType.getString(ctx, "scope"),
                                StringArgumentType.getString(ctx, "field"), StringArgumentType.getString(ctx, "value"));
                            ctx.getSource().sendSuccess(() -> Component.literal("Settings saved."), false);
                            if (ctx.getSource().getPlayer() != null) game.panel(ctx.getSource().getServer(), ctx.getSource().getPlayer());
                            return 1;
                        } catch (Exception e) {
                            ctx.getSource().sendFailure(Component.literal("Invalid setting: " + safe(e.getMessage() == null
                                ? com.swishhyy.artificialsovereignty.config.SettingsFile.reason(e) : e.getMessage(), 240)));
                            return 0;
                        }
                    })))))
                .then(Commands.literal("configure")
                    .then(Commands.argument("king", StringArgument.word())
                    .then(Commands.argument("field", StringArgument.word())
                    .then(Commands.argument("value", StringArgument.greedyString()).executes(ctx -> {
                        if (!ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) return 0;
                        try {
                            var next = game.configuration().editKing(StringArgumentType.getString(ctx, "king"),
                                StringArgumentType.getString(ctx, "field"), StringArgumentType.getString(ctx, "value"));
                            game.updateConfiguration(next);
                            ctx.getSource().sendSuccess(() -> Component.literal("King configuration saved."), false);
                            if (ctx.getSource().getPlayer() != null) game.panel(ctx.getSource().getServer(), ctx.getSource().getPlayer());
                            return 1;
                        } catch (Exception e) {
                            ctx.getSource().sendFailure(Component.literal("Invalid configuration: " + safe(e.getMessage(), 160)));
                            return 0;
                        }
                    })))))
                .then(Commands.literal("laws").then(Commands.argument("king", StringArgument.word()).executes(ctx -> {
                    var kingdom = game.kingdom(StringArgumentType.getString(ctx, "king"));
                    if (kingdom == null) return 0;
                    ctx.getSource().sendSuccess(() -> Component.literal(game.laws(kingdom)), false);
                    return 1;
                })))
                .then(Commands.literal("debug").executes(ctx -> {
                    if (!ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) return 0;
                    try {
                        var file = game.writeDebugReport(ctx.getSource().getServer());
                        ctx.getSource().sendSuccess(() -> Component.literal("Debug report written to " + file.toAbsolutePath().normalize()), false);
                        return 1;
                    } catch (java.io.IOException | RuntimeException e) {
                        ctx.getSource().sendFailure(Component.literal("Cannot write debug report: " + safe(e.getMessage(), 150)));
                        return 0;
                    }
                }))
                .then(Commands.literal("inspect").then(Commands.argument("king", StringArgument.word()).executes(ctx -> {
                    if (!ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) return 0;
                    String id = StringArgumentType.getString(ctx, "king");
                    var kingdom = game.kingdom(id);
                    if (kingdom == null) return 0;
                    ctx.getSource().sendSuccess(() -> Component.literal(game.inspect(ctx.getSource().getServer(), id, kingdom)), false);
                    return 1;
                })))
                .then(Commands.literal("provider").then(Commands.argument("king", StringArgument.word())
                    .then(Commands.literal("health").executes(ctx ->
                        ProviderCommands.health(game, ctx.getSource(), StringArgumentType.getString(ctx, "king"))))
                    .then(Commands.literal("test").executes(ctx ->
                        ProviderCommands.test(game, ctx.getSource(), StringArgumentType.getString(ctx, "king"))))
                    .then(Commands.literal("models").executes(ctx ->
                        ProviderCommands.models(game, ctx.getSource(), StringArgumentType.getString(ctx, "king"))))))
                .then(Commands.literal("spawn").executes(ctx -> {
                    if (!ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)
                            || ctx.getSource().getPlayer() == null) return 0;
                    game.ensureKingsNearPlayer(ctx.getSource().getPlayer());
                    ctx.getSource().sendSuccess(() -> Component.literal(game.status()), false);
                    return 1;
                }))
                .then(Commands.literal("review").executes(ctx -> {
                    if (!ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) return 0;
                    for (var king : game.configuration().kings()) {
                        if (king.enabled()) game.request(ctx.getSource().getServer(), king.id(),
                            "Administrator requested a strategic review.", ctx.getSource().getPlayer());
                    }
                    ctx.getSource().sendSuccess(() -> Component.literal("Requested review for enabled Kings."), false);
                    return 1;
                }))
                .then(Commands.literal("recruit").executes(ctx -> {
                    if (!ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) return 0;
                    int recruited = 0;
                    for (var king : game.configuration().kings()) {
                        if (king.enabled() && game.recruit(ctx.getSource().getServer(), king.id())) recruited++;
                    }
                    int result = recruited;
                    ctx.getSource().sendSuccess(() -> Component.literal("Recruited " + result
                        + " villagers. Requires a safe unclaimed bed (light >=5) and actual bread."), false);
                    return 1;
                }))
            ));
        KingdomCommand.register(game);
        AdminCommands.register(game);
        UpdateCommand.register();
    }

}
