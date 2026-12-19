package com.swishhyy.artificialsovereignty.world.military;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.military.FriendlyFire;
import com.swishhyy.artificialsovereignty.military.Military;
import com.swishhyy.artificialsovereignty.military.MilitaryOrders;
import com.swishhyy.artificialsovereignty.military.Platoon;
import com.swishhyy.artificialsovereignty.military.Squad;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import com.swishhyy.artificialsovereignty.world.governance.Envoys;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Applies "military": replaces squads and platoons, records formal war declarations, aims, peace and
 * surrender on both sides, releases prisoners and handles binding accords (see {@link Accords}).
 */
public final class MilitaryHandler implements DecisionHandler {
    /** Same inbox bound and review delay as ordinary diplomacy and treaty notices. */
    private static final int INBOX_LIMIT = 32;
    private static final int REVIEW_DELAY_TICKS = 20;
    /** Mirrors Government's relationship table limit, so a declaration never fails after validation. */
    private static final int MAX_RELATIONSHIPS = 128;
    static final String NEUTRAL = "neutral";

    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        MilitaryOrders orders = MilitaryOrders.parse(value);
        KingdomState kingdom = context.kingdom();
        Map<String, Squad> squads = orders.squads() == null ? null : enlist(kingdom, orders.squads());
        Military current = kingdom.military;
        Map<String, Squad> finalSquads = squads != null ? squads : current == null ? Map.of() : current.squads;
        if (orders.platoons() != null) checkPlatoons(kingdom, orders.platoons(), finalSquads);
        for (String target : orders.declare()) {
            if (!context.config().rules().allowKingWarfare())
                throw new IllegalArgumentException("military.war.declare: the server does not allow war between Kings");
            KingdomState enemy = standing(context, target, "military.war.declare");
            Map<String, String> relationships = kingdom.government.relationships;
            if (relationships.size() >= MAX_RELATIONSHIPS && !relationships.containsKey(subject(target)))
                throw new IllegalArgumentException("relationship table is full; remove a relationship before declaring war on " + target);
            // Re-declaring an existing war only re-asserts the stance, so it needs no new delivery.
            if (current == null || !current.wars.containsKey(target)) requireEnvoy(context, enemy, target);
        }
        for (String target : orders.aims().keySet())
            if (!orders.declare().contains(target) && (current == null || !current.wars.containsKey(target)))
                throw new IllegalArgumentException("military.war.aims: you are not at war with " + target + "; declare war first");
        for (String target : orders.surrender()) {
            standing(context, target, "military.war.surrender");
            boolean atWar = current != null && current.wars.containsKey(target) || declaredOnUs(context, target);
            if (!atWar) throw new IllegalArgumentException("military.war.surrender: there is no war with " + target + " to surrender");
        }
        for (String prisoner : orders.release())
            if (current == null || !current.prisoners.containsKey(prisoner))
                throw new IllegalArgumentException("military.prisoners.release: " + prisoner + " is not your prisoner");
        Runnable accords = Accords.prepare(context, orders.accords());
        return () -> {
            Military military = kingdom.military();
            if (squads != null) military.squads = squads;
            if (orders.platoons() != null) military.platoons = new LinkedHashMap<>(orders.platoons());
            else if (squads != null) military.platoons.values().removeIf(platoon -> !squads.keySet().containsAll(platoon.squads()));
            for (String target : orders.declare()) {
                // The decision's government replaced the old one before appliers run, so read it now.
                Government government = kingdom.government;
                if (government.relationships.size() < MAX_RELATIONSHIPS || government.relationships.containsKey(subject(target)))
                    government.setRelationship(subject(target), FriendlyFire.HOSTILE);
                if (military.wars.putIfAbsent(target, context.day()) == null)
                    announce(context, target, "formally declares war on " + target + " (day " + context.day() + ")"
                        + (orders.aims().containsKey(target) ? "; stated aim: " + orders.aims().get(target) : ""));
            }
            orders.aims().forEach((target, aim) -> {
                if (aim.isEmpty()) military.warAims.remove(target);
                else military.warAims.put(target, aim);
            });
            // Peace is unilateral: it never needs the other King's presence and ends whatever hostility we hold.
            for (String target : orders.peace()) if (endHostility(kingdom, target)) announce(context, target, "makes peace with " + target + " (day " + context.day() + ")");
            for (String target : orders.surrender()) {
                endHostility(kingdom, target);
                military.recordCombat(context.day(), "we surrendered to " + target);
                KingdomState victor = context.kingdoms().get(target);
                if (victor != null) victor.military().recordCombat(context.day(), context.kingId() + " surrendered to us");
                announce(context, target, "surrenders to " + target + " (day " + context.day() + ")");
            }
            for (String prisoner : orders.release()) Captivity.release(context, prisoner);
            accords.run();
        };
    }

    /** Ends our declaration on {@code target} and a hostile stance toward it; true when there was either. */
    public static boolean endHostility(KingdomState kingdom, String target) {
        Military military = kingdom.military();
        boolean declared = military.wars.remove(target) != null;
        military.warAims.remove(target);
        boolean hostile = FriendlyFire.HOSTILE.equals(kingdom.government.relationships.get(subject(target)));
        if (hostile) kingdom.government.setRelationship(subject(target), NEUTRAL);
        return declared || hostile;
    }

    private static boolean declaredOnUs(DecisionContext context, String target) {
        KingdomState other = context.kingdoms().get(target);
        return other != null && other.military != null && other.military.wars.containsKey(context.kingId());
    }

    private static void checkPlatoons(KingdomState kingdom, Map<String, Platoon> platoons, Map<String, Squad> squads) {
        for (var entry : platoons.entrySet()) {
            for (String squad : entry.getValue().squads())
                if (!squads.containsKey(squad)) throw new IllegalArgumentException("military.platoons." + entry.getKey() + " names unknown squad " + squad);
            if (!enrolled(kingdom, entry.getValue().officer()))
                throw new IllegalArgumentException("military.platoons." + entry.getKey() + ".officer is not a citizen of your kingdom");
        }
    }

    /** Squads with rally dimensions filled in, after checking every member belongs to this kingdom. */
    private static Map<String, Squad> enlist(KingdomState kingdom, Map<String, Squad> squads) {
        Map<String, Squad> enlisted = new LinkedHashMap<>();
        for (var entry : squads.entrySet()) {
            Squad squad = entry.getValue();
            for (String member : squad.members())
                if (!enrolled(kingdom, member))
                    throw new IllegalArgumentException("military.squads." + entry.getKey() + ": " + member + " is not a citizen of your kingdom");
            Squad.Rally rally = squad.rally();
            enlisted.put(entry.getKey(), new Squad(squad.members(), squad.leader(),
                rally == null ? null : new Squad.Rally(rally.x(), rally.y(), rally.z(), kingdom.kingDimension), squad.objective(), squad.formation()));
        }
        return enlisted;
    }

    private static boolean enrolled(KingdomState kingdom, String uuid) {
        return uuid.equals(kingdom.kingUuid) || kingdom.workers.stream().map((CitizenState worker) -> worker.uuid).anyMatch(uuid::equals);
    }

    static KingdomState standing(DecisionContext context, String target, String field) {
        KingdomState other = context.kingdoms().get(target);
        boolean enabled = context.config().kings().stream().anyMatch(king -> king.enabled() && king.id().equals(target));
        if (target.equals(context.kingId()) || other == null || other.collapsed || !enabled)
            throw new IllegalArgumentException(field + ": " + target + " is not another standing kingdom");
        return other;
    }

    static void requireEnvoy(DecisionContext context, KingdomState other, String target) {
        if (!Envoys.canCorrespond(context.server(), context.config(), context.kingdom(), other))
            throw new IllegalArgumentException("Messenger mode: your King must stand beside King " + target + " to deliver this");
    }

    /** Records the act in both histories and delivers it to the other King as correspondence. */
    static void announce(DecisionContext context, String target, String text) {
        String self = context.kingId();
        KingdomState other = context.kingdoms().get(target);
        if (other != null) {
            if (other.inbox.size() < INBOX_LIMIT) {
                other.inbox.add(self + ": " + self + " " + text);
                other.nextReviewTick = Math.min(other.nextReviewTick, context.tick() + REVIEW_DELAY_TICKS);
            }
            context.events().append(target, "war", self + " " + text);
        }
        context.events().append(self, "war", self + " " + text);
    }

    static String subject(String king) {
        return "king:" + king;
    }
}
