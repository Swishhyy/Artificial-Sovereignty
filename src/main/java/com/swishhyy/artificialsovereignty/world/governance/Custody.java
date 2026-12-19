package com.swishhyy.artificialsovereignty.world.governance;

import com.swishhyy.artificialsovereignty.governance.GovernanceSettings;
import com.swishhyy.artificialsovereignty.governance.Justice;
import com.swishhyy.artificialsovereignty.governance.Polity;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import java.util.function.Supplier;

/**
 * Arrest and surrender of players. An arrest is a record and a summons: the player is told to walk into
 * the prison and surrender, and a trial is opened. Nothing moves or holds the player; detention begins
 * only when the player surrenders inside the prison or follows an escort there.
 */
final class Custody {
    /** A surrendered player is held until the King's verdict, at most this many days unless sentenced. */
    static final long PRETRIAL_DAYS = 1;
    private final CivicWorld world;
    private final LawEnforcement laws;
    private final Supplier<GovernanceSettings> settings;

    Custody(CivicWorld world, LawEnforcement laws, Supplier<GovernanceSettings> settings) {
        this.world = world;
        this.laws = laws;
        this.settings = settings;
    }

    static final String ARRESTS_DISABLED = "arrests are disabled on this server (they need allowArrests, player detention and trials)";

    /** An arrest opens a trial and ends in detention, so it needs all three server switches. */
    boolean arrestsAllowed() {
        GovernanceSettings current = settings.get();
        return current.allowArrests() && !current.playerDetention().equals("off") && current.responseEnabled("trial");
    }

    /** Wanted, exiled or awaiting trial: the only players an arrest may name. */
    static boolean arrestable(KingdomState state, String uuid, long day) {
        Justice justice = state.civic().justice;
        return justice.wanted(uuid, day) || justice.exiled(uuid, day) || state.civic().trials.pending(uuid);
    }

    /** Returns a reply for whoever made the arrest; the target is told separately. */
    String arrest(MinecraftServer server, String id, KingdomState state, ServerPlayer target, String by) {
        if (!arrestsAllowed()) return ARRESTS_DISABLED;
        String uuid = target.getUUID().toString();
        long day = CivicWorld.day(server);
        if (!arrestable(state, uuid, day)) return target.getName().getString() + " is not wanted, exiled or awaiting trial.";
        Justice justice = state.civic().justice;
        if (justice.arrested(uuid)) return target.getName().getString() + " is already under arrest.";
        if (justice.detained(uuid, day)) return target.getName().getString() + " is already detained.";
        justice.open(uuid, target.getName().getString(), day);
        justice.arrest(uuid);
        state.civic().trials.open(uuid, target.getName().getString(), day, "arrested by " + by);
        Payments.note(server, state, target, "arrested", by);
        Polity.Prison prison = state.government.polity().prison;
        LawEnforcement.tell(target, id, "You are under arrest by " + by + " and will stand trial. " + (prison == null
            ? "Say \"@" + id + " surrender\" to submit."
            : "Walk into the prison at " + prison.x() + " " + prison.y() + " " + prison.z() + " and say \"@" + id + " surrender\"."));
        world.event(server, id, "arrest", target.getName().getString() + " was arrested by " + by);
        state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + 40);
        world.save();
        return "Arrested " + target.getName().getString() + ".";
    }

    String surrender(MinecraftServer server, String id, KingdomState state, ServerPlayer player) {
        String uuid = player.getUUID().toString();
        Justice justice = state.civic().justice;
        if (!justice.arrested(uuid)) return "You are not under arrest by " + id + ".";
        Polity.Prison prison = state.government.polity().prison;
        if (prison != null && !prison.contains(player.level().dimension().identifier().toString(),
            player.getBlockX(), player.getBlockY(), player.getBlockZ()))
            return "Walk into the prison at " + prison.x() + " " + prison.y() + " " + prison.z() + " first.";
        imprison(server, id, state, player, "surrendered");
        return "You surrendered and await the King's verdict.";
    }

    /** The arrested player is in custody of their own accord: by surrender or by following an escort. */
    void imprison(MinecraftServer server, String id, KingdomState state, ServerPlayer player, String manner) {
        String uuid = player.getUUID().toString();
        long day = CivicWorld.day(server);
        // Detention ends the arrest; where the server has since turned player detention off, submitting ends it instead.
        if (settings.get().playerDetention().equals("off")) state.civic().justice.release(uuid);
        else laws.detain(server, id, state, player, day + PRETRIAL_DAYS);
        Payments.note(server, state, player, "surrendered", manner);
        world.event(server, id, "arrest", player.getName().getString() + " is in custody (" + manner + ") awaiting trial");
        state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + 40);
        world.save();
    }
}
