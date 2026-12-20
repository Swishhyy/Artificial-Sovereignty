package com.swishhyy.artificialsovereignty.world;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.swishhyy.artificialsovereignty.governance.Justice;
import com.swishhyy.artificialsovereignty.governance.Treaty;
import com.swishhyy.artificialsovereignty.players.Contract;
import com.swishhyy.artificialsovereignty.world.players.InventoryExchange;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import static com.swishhyy.artificialsovereignty.world.SovereigntyGame.safe;

/**
 * "/kingdom", open to every player: public facts about each kingdom plus the caller's own standing.
 * Never shows inventories, other players' records, provider data or the King's private memory.
 */
final class KingdomCommand {
    private static final int MAX_REPLY = 4000;
    private static final int MAX_SECTION = 800;

    private KingdomCommand() {}

    static void register(SovereigntyGame game) {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) ->
            dispatcher.register(Commands.literal("kingdom")
                .then(Commands.literal("list").executes(ctx -> reply(ctx.getSource(), list(game, day(ctx.getSource().getServer())))))
                .then(Commands.literal("info").then(Commands.argument("king", StringArgument.word()).executes(ctx -> {
                    String id = StringArgumentType.getString(ctx, "king");
                    KingdomState state = visible(game, id) ? game.kingdom(id) : null;
                    if (state == null) {
                        ctx.getSource().sendFailure(Component.literal("No kingdom " + safe(id, 32) + ". Try /kingdom list."));
                        return 0;
                    }
                    return reply(ctx.getSource(), info(game, ctx.getSource(), id, state));
                })))));
    }

    private static int reply(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(safe(text, MAX_REPLY)), false);
        return 1;
    }

    private static boolean visible(SovereigntyGame game, String id) {
        return game.configuration().kings().stream().anyMatch(king -> king.enabled() && king.id().equals(id)) && game.kingdom(id) != null;
    }

    private static String list(SovereigntyGame game, long day) {
        StringBuilder text = new StringBuilder("Kingdoms:");
        for (var king : game.configuration().kings()) {
            if (!visible(game, king.id())) continue;
            KingdomState state = game.kingdom(king.id());
            text.append("\n").append(king.id()).append(": ").append(state.government.name.isBlank() ? "unnamed" : state.government.name)
                .append(", ruler #").append(state.generation);
            if (state.collapsed) text.append(", collapsed");
            else text.append(", ").append(state.offers.size()).append(" offers, ")
                .append(state.contracts == null ? 0 : state.contracts.open(day).size()).append(" open contracts");
        }
        return text.append("\nDetails: /kingdom info <king>").toString();
    }

    private static String info(SovereigntyGame game, CommandSourceStack source, String id, KingdomState state) {
        MinecraftServer server = source.getServer();
        long day = day(server);
        StringBuilder text = new StringBuilder(id + ", ruler #" + state.generation + (state.collapsed ? " (collapsed)" : ""));
        text.append("\n").append(safe(game.laws(state), MAX_SECTION));
        text.append("\nStanding offers (\"@").append(id).append(" trade <offer>\" near the King): ").append(safe(state.offers.toString(), MAX_SECTION));
        text.append("\nOpen contracts (\"@").append(id).append(" deliver <contract>\" near the King):");
        Villager king = game.kingEntity(server, state);
        for (Contract contract : state.contracts == null ? java.util.List.<Contract>of() : state.contracts.open(day))
            text.append("\n- ").append(safe(contract.toString(), MAX_SECTION)).append(rewardStock(king, contract));
        text.append("\nTreaties in force:");
        for (Treaty treaty : state.civic().treaties.active())
            text.append(" ").append(treaty.key()).append(" with ").append(treaty.other(id))
                .append(treaty.expiresDay == null ? "" : " until day " + treaty.expiresDay).append(";");
        ServerPlayer player = source.getPlayer();
        if (player != null) text.append("\n").append(standing(state, player, day));
        return text.toString();
    }

    /** Rewards are not set aside, so tell players whether the King holds one now; unknown while unloaded. */
    private static String rewardStock(Villager king, Contract contract) {
        if (king == null) return " [reward stock unknown: King not loaded]";
        try {
            return contract.exchange().kingShortfall(item -> InventoryExchange.count(king.getInventory(), item)).isEmpty()
                ? " [reward in stock]" : " [reward not in stock]";
        } catch (IllegalArgumentException unknownItem) {
            return " [names an unknown item]";
        }
    }

    private static String standing(KingdomState state, ServerPlayer player, long day) {
        String name = player.getName().getString();
        String uuid = player.getUUID().toString();
        Justice justice = state.civic().justice;
        Justice.CriminalRecord record = justice.get(uuid);
        return "Your standing: " + state.members.getOrDefault(name, "visitor") + ", stance " + state.government.playerStance(name, uuid)
            + (record == null || record.total == 0 ? ", no offenses" : ", " + record.total + " offenses " + record.lawCounts)
            + (justice.wanted(uuid, day) ? ", wanted until day " + record.wantedUntilDay : "")
            + (justice.fineOwed(uuid) > 0 ? ", fine owed " + justice.fineOwed(uuid) + " bread" : "");
    }

    private static long day(MinecraftServer server) {
        return server.overworld().getGameTime() / 24000L;
    }
}
