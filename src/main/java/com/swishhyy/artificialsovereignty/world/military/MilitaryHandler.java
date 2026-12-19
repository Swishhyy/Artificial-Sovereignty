package com.swishhyy.artificialsovereignty.world.military;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.military.FriendlyFire;
import com.swishhyy.artificialsovereignty.military.Military;
import com.swishhyy.artificialsovereignty.military.MilitaryOrders;
import com.swishhyy.artificialsovereignty.military.Squad;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import com.swishhyy.artificialsovereignty.world.governance.Envoys;
import java.util.LinkedHashMap;
import java.util.Map;

/** Applies "military": replaces squads and records formal war declarations and peace on both sides. */
public final class MilitaryHandler implements DecisionHandler {
    /** Same inbox bound and review delay as ordinary diplomacy and treaty notices. */
    private static final int INBOX_LIMIT = 32;
    private static final int REVIEW_DELAY_TICKS = 20;
    /** Mirrors Government's relationship table limit, so a declaration never fails after validation. */
    private static final int MAX_RELATIONSHIPS = 128;
    private static final String NEUTRAL = "neutral";

    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        MilitaryOrders orders = MilitaryOrders.parse(value);
        KingdomState kingdom = context.kingdom();
        Map<String, Squad> squads = orders.squads() == null ? null : enlist(kingdom, orders.squads());
        Military current = kingdom.military;
        for (String target : orders.declare()) {
            if (!context.config().rules().allowKingWarfare())
                throw new IllegalArgumentException("military.war.declare: the server does not allow war between Kings");
            KingdomState enemy = standing(context, target);
            if (current != null && current.wars.containsKey(target)) throw new IllegalArgumentException("already at war with " + target);
            Map<String, String> relationships = kingdom.government.relationships;
            if (relationships.size() >= MAX_RELATIONSHIPS && !relationships.containsKey(subject(target)))
                throw new IllegalArgumentException("relationship table is full; remove a relationship before declaring war on " + target);
            requireEnvoy(context, enemy, target);
        }
        for (String target : orders.peace()) {
            if (current == null || !current.wars.containsKey(target)) throw new IllegalArgumentException("not at war with " + target);
            KingdomState other = context.kingdoms().get(target);
            if (other != null) requireEnvoy(context, other, target);
        }
        return () -> {
            Military military = kingdom.military();
            if (squads != null) military.squads = squads;
            for (String target : orders.declare()) {
                military.wars.put(target, context.day());
                // The decision's government replaced the old one before appliers run, so read it now.
                Government government = kingdom.government;
                if (government.relationships.size() < MAX_RELATIONSHIPS || government.relationships.containsKey(subject(target)))
                    government.setRelationship(subject(target), FriendlyFire.HOSTILE);
                announce(context, target, "formally declares war on " + target + " (day " + context.day() + ")");
            }
            for (String target : orders.peace()) {
                military.wars.remove(target);
                if (FriendlyFire.HOSTILE.equals(kingdom.government.relationships.get(subject(target))))
                    kingdom.government.setRelationship(subject(target), NEUTRAL);
                announce(context, target, "makes peace with " + target + " (day " + context.day() + ")");
            }
        };
    }

    /** Squads with rally dimensions filled in, after checking every member belongs to this kingdom. */
    private static Map<String, Squad> enlist(KingdomState kingdom, Map<String, Squad> squads) {
        Map<String, Squad> enlisted = new LinkedHashMap<>();
        for (var entry : squads.entrySet()) {
            for (String member : entry.getValue().members())
                if (!member.equals(kingdom.kingUuid) && kingdom.workers.stream().map((CitizenState worker) -> worker.uuid).noneMatch(member::equals))
                    throw new IllegalArgumentException("military.squads." + entry.getKey() + ": " + member + " is not a citizen of your kingdom");
            Squad.Rally rally = entry.getValue().rally();
            enlisted.put(entry.getKey(), new Squad(entry.getValue().members(), entry.getValue().leader(),
                rally == null ? null : new Squad.Rally(rally.x(), rally.y(), rally.z(), kingdom.kingDimension)));
        }
        return enlisted;
    }

    private static KingdomState standing(DecisionContext context, String target) {
        KingdomState enemy = context.kingdoms().get(target);
        boolean enabled = context.config().kings().stream().anyMatch(king -> king.enabled() && king.id().equals(target));
        if (target.equals(context.kingId()) || enemy == null || enemy.collapsed || !enabled)
            throw new IllegalArgumentException("military.war.declare: " + target + " is not another standing kingdom");
        return enemy;
    }

    private static void requireEnvoy(DecisionContext context, KingdomState other, String target) {
        if (!Envoys.canCorrespond(context.server(), context.config(), context.kingdom(), other))
            throw new IllegalArgumentException("Messenger mode: your King must stand beside King " + target + " to deliver this declaration");
    }

    /** Records the act in both histories and delivers it to the other King as correspondence. */
    private static void announce(DecisionContext context, String target, String text) {
        String self = context.kingId();
        KingdomState other = context.kingdoms().get(target);
        if (other != null && other.inbox.size() < INBOX_LIMIT) {
            other.inbox.add(self + ": " + self + " " + text);
            other.nextReviewTick = Math.min(other.nextReviewTick, context.tick() + REVIEW_DELAY_TICKS);
        }
        context.events().append(target, "war", self + " " + text);
        context.events().append(self, "war", self + " " + text);
    }

    private static String subject(String king) {
        return "king:" + king;
    }
}
