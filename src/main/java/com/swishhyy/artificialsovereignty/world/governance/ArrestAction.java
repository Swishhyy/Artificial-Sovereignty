package com.swishhyy.artificialsovereignty.world.governance;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import java.util.Comparator;
import java.util.Map;

/**
 * "arrest": walk up to a visible wanted, exiled or accused player inside the claim and arrest them. The
 * arrest is a record and a summons; the citizen never holds, moves or harms the player.
 */
public final class ArrestAction implements WorldAction {
    static final int DEFAULT_RADIUS = 16;
    static final int MAX_RADIUS = 24;
    private static final double ARREST_REACH_SQR = 9;
    private static final double APPROACH_SPEED = 0.8;

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        CivicAuthority civic = CivicAuthority.active();
        if (!civic.settings().allowArrests()) throw new IllegalArgumentException("arrests are disabled on this server");
        requirePower(context, "arrest");
        int radius = GatheringSupport.number(arguments, "radius", DEFAULT_RADIUS, 4, MAX_RADIUS);
        ServerPlayer target = nearestSuspect(context, arguments.get("name"), radius, false);
        if (target == null) {
            context.report().accept("arrest: no wanted, exiled or accused player in sight within " + radius + " blocks.");
            return Outcome.FAILURE;
        }
        Villager actor = context.actor();
        if (actor.distanceToSqr(target) > ARREST_REACH_SQR)
            return actor.getNavigation().moveTo(target, APPROACH_SPEED) ? Outcome.RUNNING : Outcome.FAILURE;
        actor.getNavigation().stop();
        context.report().accept(civic.custody().arrest(context.server(), context.kingId(), context.kingdom(), target,
            "citizen " + actor.getName().getString()));
        return Outcome.SUCCESS;
    }

    /** When any office holds the power, only citizens holding such an office may use it. */
    static void requirePower(ActionContext context, String power) {
        var polity = context.kingdom().government.polity();
        if (!polity.anyoneHolds(power)) return;
        boolean holds = context.kingdom().civic().appointments.officesOf(context.citizen().uuid).stream()
            .anyMatch(office -> polity.holdsPower(office, power));
        if (!holds) throw new IllegalArgumentException("only citizens holding an office with the " + power + " power may do this");
    }

    /** Nearest visible survival player in the claim who is arrestable (or, for escorts, already under arrest). */
    static ServerPlayer nearestSuspect(ActionContext context, String name, int radius, boolean arrested) {
        Villager actor = context.actor();
        long day = CivicWorld.day(context.server());
        var justice = context.kingdom().civic().justice;
        return context.level().players().stream()
            .filter(player -> !player.isSpectator() && !player.isCreative() && player.isAlive())
            .filter(player -> name == null || name.equals(player.getName().getString()))
            .filter(player -> actor.distanceTo(player) <= radius && actor.hasLineOfSight(player))
            .filter(player -> CivicAuthority.active().inClaim(context.kingdom(), player))
            .filter(player -> arrested ? justice.arrested(player.getUUID().toString())
                : Custody.arrestable(context.kingdom(), player.getUUID().toString(), day) && !justice.arrested(player.getUUID().toString())
                    && !justice.detained(player.getUUID().toString(), day))
            .min(Comparator.comparingDouble(actor::distanceToSqr)).orElse(null);
    }
}
