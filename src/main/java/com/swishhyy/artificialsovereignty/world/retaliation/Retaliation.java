package com.swishhyy.artificialsovereignty.world.retaliation;

import com.swishhyy.artificialsovereignty.governance.RetaliationLog;
import com.swishhyy.artificialsovereignty.governance.RetaliationSettings;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Shared gate for the retaliation actions: the server switch, an online target in the same dimension, the respawn
 * grace, the kingdom's daily limit against that player and the usual permission to harm players (hostility setting,
 * protected areas, creative and spectator immunity, the King's stance). Every refusal is reported to the King.
 */
public final class Retaliation {
    private Retaliation() {}

    public static RetaliationLog log(KingdomState kingdom) {
        if (kingdom.retaliation == null) kingdom.retaliation = new RetaliationLog();
        return kingdom.retaliation;
    }

    /** The online player named in args.player whom this action may act against now, or null with a report. */
    public static ServerPlayer target(ActionContext context, java.util.Map<String, String> args, String action, boolean limited) {
        RetaliationSettings settings = RetaliationSettings.active();
        if (!settings.allows(action)) return refuse(context, action + " is disabled on this server (retaliation.json).");
        String name = args.get("player");
        if (name == null || name.isBlank()) throw new IllegalArgumentException(action + " needs player=<name>");
        ServerPlayer player = context.server().getPlayerList().getPlayerByName(name.strip());
        if (player == null) return refuse(context, action + ": " + name + " is not online; nothing is done to offline players.");
        if (player.level() != context.level()) return refuse(context, action + ": " + name + " is in another dimension.");
        if (player.tickCount < settings.respawnGraceSeconds() * 20) return refuse(context, action + ": " + name + " just (re)spawned; wait.");
        if (limited && log(context.kingdom()).count(player.getStringUUID(), day(context)) >= settings.maxPerPlayerPerDay())
            return refuse(context, action + ": the server allows " + settings.maxPerPlayerPerDay() + " retaliation(s) against "
                + name + " per day, already used.");
        if (!context.mayAttack().test(player))
            return refuse(context, action + ": " + name + " may not be harmed here (server hostility rules, protected area, game mode or your stance).");
        return player;
    }

    /** Counts a completed retaliation against the player and journals it. */
    public static void completed(ActionContext context, ServerPlayer player, String what) {
        log(context.kingdom()).record(player.getStringUUID(), day(context));
        com.swishhyy.artificialsovereignty.world.SovereigntyGame.logEvent(context.server(), context.kingId(), "retaliation",
            "Citizen " + context.citizen().uuid.substring(0, 8) + " " + what + " (" + player.getName().getString() + ")");
    }

    /** Remembers where one of the kingdom's people saw the player. */
    public static void saw(ActionContext context, ServerPlayer player) {
        ServerLevel level = context.level();
        log(context.kingdom()).saw(player.getStringUUID(), player.getName().getString(), player.getBlockX(), player.getBlockY(),
            player.getBlockZ(), level.dimension().identifier().toString(), level.getServer().overworld().getGameTime());
    }

    static long day(ActionContext context) {
        return context.server().overworld().getGameTime() / 24000L;
    }

    private static ServerPlayer refuse(ActionContext context, String reason) {
        context.report().accept(reason);
        return null;
    }
}
