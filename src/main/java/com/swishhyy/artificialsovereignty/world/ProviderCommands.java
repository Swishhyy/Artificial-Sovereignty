package com.swishhyy.artificialsovereignty.world;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.llm.RetryPolicy;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.Permissions;
import static com.swishhyy.artificialsovereignty.world.SovereigntyGame.safe;

/** Operator diagnostics for a King's model provider: health counters and a one-request probe. */
final class ProviderCommands {
    private static final String PROBE_SYSTEM = "Connectivity test. Reply with the JSON object {\"ok\":true} and nothing else.";
    private static final String PROBE_USER = "ping";

    private ProviderCommands() {}

    static int health(SovereigntyGame game, CommandSourceStack source, String kingId) {
        if (!source.permissions().hasPermission(Permissions.COMMANDS_MODERATOR)) return 0;
        ModConfiguration.King king = find(game, source, kingId);
        if (king == null) return 0;
        source.sendSuccess(() -> Component.literal("King " + kingId + " provider health\n" + game.providers().healthReport(king)), false);
        return 1;
    }

    /** Spends one small request on the primary provider; never retried, never counted against daily budgets. */
    static int test(SovereigntyGame game, CommandSourceStack source, String kingId) {
        if (!source.permissions().hasPermission(Permissions.COMMANDS_MODERATOR)) return 0;
        ModConfiguration.King king = find(game, source, kingId);
        if (king == null) return 0;
        source.sendSuccess(() -> Component.literal("Testing " + king.provider() + "/" + king.model() + " for King " + kingId + "..."), false);
        long started = System.nanoTime();
        game.providers().probe(king, PROBE_SYSTEM, PROBE_USER).whenComplete((result, failure) ->
            source.getServer().execute(() -> {
                long millis = (System.nanoTime() - started) / 1_000_000L;
                if (failure == null) source.sendSuccess(() -> Component.literal("King " + kingId + " provider answered in "
                    + millis + " ms (" + result.text().length() + " characters)."), false);
                else source.sendFailure(Component.literal("King " + kingId + " provider test failed after " + millis + " ms: "
                    + RetryPolicy.errorClass(failure) + " " + safe(RetryPolicy.unwrap(failure).getMessage(), 150)));
            }));
        return 1;
    }

    private static ModConfiguration.King find(SovereigntyGame game, CommandSourceStack source, String kingId) {
        var king = game.configuration().kings().stream().filter(k -> k.id().equals(kingId)).findFirst().orElse(null);
        if (king == null) source.sendFailure(Component.literal("No configured King " + kingId));
        return king;
    }
}
