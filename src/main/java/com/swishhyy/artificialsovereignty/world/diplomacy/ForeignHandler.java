package com.swishhyy.artificialsovereignty.world.diplomacy;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.diplomacy.ForeignAffairs;
import com.swishhyy.artificialsovereignty.diplomacy.ForeignOrders;
import com.swishhyy.artificialsovereignty.diplomacy.TreatyTerms;
import com.swishhyy.artificialsovereignty.governance.Treaty;
import com.swishhyy.artificialsovereignty.governance.TreatyBook;
import com.swishhyy.artificialsovereignty.governance.TreatyOrders;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import com.swishhyy.artificialsovereignty.world.players.InventoryExchange;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Applies "foreign". Typed terms may only accompany a treaty proposed in the same decision, so they
 * reach the partner with the proposal (the treaties field already checked that the envoy can deliver it).
 */
public final class ForeignHandler implements DecisionHandler {
    private static final int INBOX_LIMIT = 32;
    private static final int REVIEW_DELAY_TICKS = 20;

    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        ForeignOrders orders = ForeignOrders.parse(value);
        String self = context.kingId();
        KingdomState kingdom = context.kingdom();
        ForeignAffairs foreign = kingdom.relations().foreign();
        Map<String, TreatyTerms> terms = new LinkedHashMap<>();
        Map<String, String> partners = new LinkedHashMap<>();
        if (!orders.terms().isEmpty()) {
            JsonElement treaties = context.field("treaties");
            TreatyOrders proposals = treaties == null ? null : TreatyOrders.parse(treaties);
            for (var entry : orders.terms().entrySet()) {
                String where = "foreign.terms." + entry.getKey();
                TreatyOrders.Proposal proposal = proposals == null ? null : proposals.propose().stream()
                    .filter(p -> p.id().equals(entry.getKey())).findFirst().orElse(null);
                if (proposal == null) throw new IllegalArgumentException(where + ": propose treaty " + entry.getKey() + " in this decision's treaties field");
                TreatyTerms parsed = TreatyTerms.parse(entry.getValue(), where, self, proposal.with(), context.day(), TreatyBook.PROPOSAL_DAYS);
                for (Map<String, Integer> items : java.util.Arrays.asList(parsed.items(), parsed.returnItems()))
                    if (items != null) items.keySet().forEach(InventoryExchange::item);
                KingdomState partner = context.kingdoms().get(proposal.with());
                if (partner != null && partner.relations().foreign().terms.size() >= ForeignAffairs.MAX_TERMS
                    || foreign.terms.size() + terms.size() >= ForeignAffairs.MAX_TERMS)
                    throw new IllegalArgumentException(where + ": typed treaty records are full (" + ForeignAffairs.MAX_TERMS + ")");
                String key = Treaty.key(self, entry.getKey());
                terms.put(key, parsed);
                partners.put(key, proposal.with());
            }
        }
        for (String subject : orders.sanction())
            if (subject.equals("king:" + self)) throw new IllegalArgumentException("foreign.sanction: you cannot sanction yourself");
        long added = orders.sanction().stream().filter(subject -> !foreign.sanctioned(subject)).count();
        if (foreign.sanctions.size() - orders.lift().stream().filter(foreign::sanctioned).count() + added > ForeignAffairs.MAX_SANCTIONS)
            throw new IllegalArgumentException("foreign.sanction: at most " + ForeignAffairs.MAX_SANCTIONS + " sanctions");
        for (var entry : orders.ambassadors().entrySet()) {
            String where = "foreign.ambassadors." + entry.getKey();
            KingdomState host = context.kingdoms().get(entry.getKey());
            boolean enabled = context.config().kings().stream().anyMatch(king -> king.enabled() && king.id().equals(entry.getKey()));
            if (entry.getKey().equals(self) || host == null || host.collapsed || !enabled)
                throw new IllegalArgumentException(where + ": " + entry.getKey() + " is not another standing kingdom");
            if (entry.getValue().equals(ForeignOrders.RECALL)) continue;
            if (kingdom.workers.stream().noneMatch(worker -> entry.getValue().equals(worker.uuid)))
                throw new IllegalArgumentException(where + ": " + entry.getValue() + " is not a citizen of your kingdom (your King cannot be an ambassador)");
            if (!foreign.ambassadors.containsKey(entry.getKey()) && foreign.ambassadors.size() >= ForeignAffairs.MAX_AMBASSADORS)
                throw new IllegalArgumentException(where + ": at most " + ForeignAffairs.MAX_AMBASSADORS + " ambassadors");
        }
        return () -> {
            terms.forEach((key, parsed) -> {
                String partner = partners.get(key);
                foreign.terms.put(key, parsed);
                KingdomState other = context.kingdoms().get(partner);
                if (other != null) {
                    other.relations().foreign().terms.put(key, parsed);
                    if (other.inbox.size() < INBOX_LIMIT) other.inbox.add(self + ": [treaty terms " + key + "] " + parsed.summary());
                    other.nextReviewTick = Math.min(other.nextReviewTick, context.tick() + REVIEW_DELAY_TICKS);
                }
                context.events().append(self, "treaty", "Typed terms for " + key + " sent to " + partner + ": " + parsed.summary());
                context.events().append(partner, "treaty", self + " attached terms to " + key + ": " + parsed.summary());
            });
            foreign.sanctions.removeAll(orders.lift());
            for (String subject : orders.sanction()) if (!foreign.sanctioned(subject)) foreign.sanctions.add(subject);
            if (!orders.sanction().isEmpty() || !orders.lift().isEmpty())
                context.events().append(self, "sanctions", "Sanctions now: " + foreign.sanctions);
            orders.ambassadors().forEach((king, citizen) -> {
                if (citizen.equals(ForeignOrders.RECALL)) foreign.ambassadors.remove(king);
                else foreign.ambassadors.put(king, citizen);
                context.events().append(self, "ambassador", citizen.equals(ForeignOrders.RECALL) ? "Recalled the ambassador to " + king
                    : "Accredited " + citizen + " as ambassador to " + king + "; it must stand beside that King to carry word");
            });
        };
    }
}
