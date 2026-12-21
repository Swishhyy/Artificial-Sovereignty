package com.swishhyy.artificialsovereignty.world;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.config.SettingsFile;
import com.swishhyy.artificialsovereignty.config.WorldAccessSettings;
import com.swishhyy.artificialsovereignty.world.admin.SettingsScopes;
import java.io.IOException;
import java.util.ArrayList;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.Permissions;
import static com.swishhyy.artificialsovereignty.world.SovereigntyGame.safe;

/**
 * Operator commands behind the panel's world-management controls: per-King review, protected areas,
 * dimension permissions and the settings files beyond config.json. Every command re-checks the
 * operator permission; every change is validated before it is written, and file changes take effect
 * through the normal all-or-nothing reload.
 */
final class AdminCommands {
    private static final int MESSAGE_CHARS = 200;

    private AdminCommands() {}

    static void register(SovereigntyGame game) {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) ->
            dispatcher.register(Commands.literal("sovereignty")
                .then(Commands.literal("review").then(Commands.argument("king", StringArgument.word())
                    .executes(ctx -> review(game, ctx.getSource(), StringArgumentType.getString(ctx, "king")))))
                .then(Commands.literal("decree").then(Commands.argument("king", StringArgument.word())
                    .then(Commands.argument("order", StringArgument.greedyString()).executes(ctx -> decree(game, ctx.getSource(),
                        StringArgumentType.getString(ctx, "king"), StringArgumentType.getString(ctx, "order"))))))
                .then(Commands.literal("protect")
                    .then(Commands.literal("add").then(Commands.argument("dimension", IdentifierArgument.id())
                        .then(Commands.argument("x", StringArgument.word()).then(Commands.argument("z", StringArgument.word())
                        .then(Commands.argument("radius", StringArgument.word()).executes(ctx -> addProtectedArea(game, ctx)))))))
                    .then(Commands.literal("remove").then(Commands.argument("index", StringArgument.word()).executes(ctx ->
                        configure(game, ctx.getSource(), "Protected area removed.", () -> game.configuration()
                            .removeProtectedArea(integer(StringArgumentType.getString(ctx, "index"), "index")))))))
                .then(Commands.literal("dimension")
                    .then(Commands.literal("allow").then(Commands.argument("dimension", IdentifierArgument.id())
                        .executes(ctx -> dimension(game, ctx.getSource(), IdentifierArgument.getId(ctx, "dimension").toString(), true))))
                    .then(Commands.literal("deny").then(Commands.argument("dimension", IdentifierArgument.id())
                        .executes(ctx -> dimension(game, ctx.getSource(), IdentifierArgument.getId(ctx, "dimension").toString(), false))))
                    .then(Commands.literal("all").executes(ctx -> saveAccess(game, ctx.getSource(), WorldAccessSettings.defaults()))))));
    }

    /** Applies a {@code setting} edit: config.json scopes in memory and on disk, file scopes through a reload. */
    static void editSetting(SovereigntyGame game, String scope, String field, String value) throws IOException {
        var file = SettingsScopes.file(scope);
        if (file.isEmpty()) {
            game.updateConfiguration(game.configuration().editGlobal(scope, field, value));
            return;
        }
        file.get().edit(game.configDirectory(), field, value);
        try {
            game.reloadConfiguration();
        } catch (RuntimeException otherFileInvalid) {
            throw new IllegalStateException("Saved " + file.get().fileName() + " but not applied: "
                + ConfigurationLayers.describe(otherFileInvalid), otherFileInvalid);
        }
    }

    private static int review(SovereigntyGame game, CommandSourceStack source, String kingId) {
        if (!source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) return 0;
        var king = game.configuration().kings().stream().filter(k -> k.id().equals(kingId)).findFirst().orElse(null);
        if (king == null || !king.enabled()) {
            source.sendFailure(Component.literal("No enabled King " + kingId));
            return 0;
        }
        game.request(source.getServer(), kingId, "Administrator requested a strategic review.", source.getPlayer());
        source.sendSuccess(() -> Component.literal("Requested a review from King " + kingId + "."), false);
        return 1;
    }

    /** An operator's binding order: the King is asked at once and told to carry it out with its own actions. */
    private static int decree(SovereigntyGame game, CommandSourceStack source, String kingId, String order) {
        if (!source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) return 0;
        var king = game.configuration().kings().stream().filter(k -> k.id().equals(kingId)).findFirst().orElse(null);
        if (king == null || !king.enabled()) {
            source.sendFailure(Component.literal("No enabled King " + kingId));
            return 0;
        }
        String text;
        try {
            text = com.swishhyy.artificialsovereignty.config.DecreeFiles.resolve(game.configDirectory(), order);
        } catch (IOException | IllegalArgumentException unreadable) {
            source.sendFailure(Component.literal(safe(unreadable.getMessage(), 300)));
            return 0;
        }
        if (text.equalsIgnoreCase("clear")) {
            game.keepDecree(source.getServer(), kingId, null);
            source.sendSuccess(() -> Component.literal("Cleared the standing decree of King " + kingId + "."), true);
            return 1;
        }
        game.keepDecree(source.getServer(), kingId, text);
        game.request(source.getServer(), kingId, "DECREE: " + text + com.swishhyy.artificialsovereignty.config.DecreeFiles.BINDING, source.getPlayer());
        int length = text.length();
        source.sendSuccess(() -> Component.literal("Decree sent to King " + kingId + " (" + length + " characters)."), true);
        return 1;
    }

    private static int addProtectedArea(SovereigntyGame game, CommandContext<CommandSourceStack> ctx) {
        return configure(game, ctx.getSource(), "Protected area added.", () -> game.configuration().addProtectedArea(
            new ModConfiguration.ProtectedArea(IdentifierArgument.getId(ctx, "dimension").toString(),
                integer(StringArgumentType.getString(ctx, "x"), "x"), integer(StringArgumentType.getString(ctx, "z"), "z"),
                integer(StringArgumentType.getString(ctx, "radius"), "radius"))));
    }

    private interface Edit {
        ModConfiguration apply();
    }

    private static int configure(SovereigntyGame game, CommandSourceStack source, String done, Edit edit) {
        if (!source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) return 0;
        try {
            game.updateConfiguration(edit.apply());
        } catch (IllegalArgumentException | IOException failure) {
            source.sendFailure(Component.literal("Not saved: " + safe(SettingsFile.reason(failure), MESSAGE_CHARS)));
            return 0;
        }
        return done(game, source, done);
    }

    private static int dimension(SovereigntyGame game, CommandSourceStack source, String dimension, boolean allow) {
        if (!source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) return 0;
        var allowed = new ArrayList<>(WorldAccessSettings.active().allowedDimensions());
        if (allow && !allowed.contains(dimension)) allowed.add(dimension);
        if (!allow) {
            // An empty list allows everything, so denying one dimension starts from all loaded ones.
            if (allowed.isEmpty()) source.getServer().levelKeys().forEach(key -> allowed.add(key.identifier().toString()));
            allowed.remove(dimension);
            if (allowed.isEmpty()) {
                source.sendFailure(Component.literal("At least one dimension must stay allowed."));
                return 0;
            }
        }
        return saveAccess(game, source, new WorldAccessSettings(allowed, WorldAccessSettings.active().wildernessTrees(),
            WorldAccessSettings.active().wildernessPaths()));
    }

    private static int saveAccess(SovereigntyGame game, CommandSourceStack source, WorldAccessSettings access) {
        if (!source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) return 0;
        try {
            SettingsFile.save(game.configDirectory(), WorldAccessSettings.FILE_NAME, access);
            game.reloadConfiguration();
        } catch (IllegalArgumentException | IllegalStateException | IOException failure) {
            ArtificialSovereignty.LOGGER.warn("Dimension permissions not applied", failure);
            source.sendFailure(Component.literal("Not applied: " + safe(SettingsFile.reason(failure), MESSAGE_CHARS)));
            return 0;
        }
        return done(game, source, access.allowedDimensions().isEmpty() ? "Kingdoms may act in every dimension."
            : "Kingdoms may act in: " + String.join(" ", access.allowedDimensions()));
    }

    private static int done(SovereigntyGame game, CommandSourceStack source, String message) {
        source.sendSuccess(() -> Component.literal(message), false);
        if (source.getPlayer() != null) game.panel(source.getServer(), source.getPlayer());
        return 1;
    }

    private static int integer(String value, String name) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException notNumber) {
            throw new IllegalArgumentException(name + " must be a whole number");
        }
    }
}
