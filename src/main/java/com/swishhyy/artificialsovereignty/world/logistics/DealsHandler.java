package com.swishhyy.artificialsovereignty.world.logistics;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.economy.Deal;
import com.swishhyy.artificialsovereignty.economy.DealsField;
import com.swishhyy.artificialsovereignty.economy.EconomyRecords;
import com.swishhyy.artificialsovereignty.economy.EconomySettings;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Applies "deals". Proposals live with the proposer; the counterparty accepts or rejects them by
 * reference, and either party may cancel (breaking an accepted deal). Both Kings are journaled and
 * the other King is asked to review soon.
 */
public final class DealsHandler implements DecisionHandler {
    private static final int REVIEW_NUDGE_TICKS = 20;

    /** A located deal: where it is stored, its id and the deal itself. */
    private record Found(KingdomState proposer, String proposerId, String id, Deal deal) {}

    @Override
    public Runnable prepare(DecisionContext context, JsonElement value) {
        DealsField.Orders orders = DealsField.parse(value);
        boolean any = !orders.propose().isEmpty() || !orders.accept().isEmpty() || !orders.reject().isEmpty() || !orders.cancel().isEmpty();
        if (any && !EconomySettings.active().allowDeals()) throw new IllegalArgumentException("Deals between Kings are disabled on this server");
        String self = context.kingId();
        long day = context.day();
        int proposalDays = EconomySettings.active().dealProposalDays();
        Map<String, Deal> own = context.kingdom().economy().deals;
        List<Deal> proposals = new ArrayList<>();
        for (DealsField.Proposal proposal : orders.propose()) {
            if (proposal.to().equals(self) || !standing(context, proposal.to()))
                throw new IllegalArgumentException("Deal " + proposal.id() + ": " + proposal.to() + " is not another standing kingdom");
            if (TradeLog.sanctioned(context.kingdom(), self, context.kingdoms().get(proposal.to()), proposal.to()))
                throw new IllegalArgumentException("Deal " + proposal.id() + ": a sanction stands between you and " + proposal.to());
            Deal existing = own.get(proposal.id());
            if (existing != null && Deal.ACCEPTED.equals(existing.status))
                throw new IllegalArgumentException("Deal " + proposal.id() + " is accepted; cancel it before proposing new terms under that id");
            Deal deal = new Deal();
            deal.proposer = self;
            deal.counterparty = proposal.to();
            deal.give = proposal.give() == null ? null : ItemNames.resolve(context, proposal.give());
            deal.quantity = proposal.quantity();
            deal.receive = proposal.receive() == null ? null : ItemNames.resolve(context, proposal.receive());
            deal.price = proposal.price();
            deal.times = proposal.times();
            deal.everyDays = proposal.everyDays();
            deal.proposedDay = day;
            proposals.add(deal);
        }
        long open = own.entrySet().stream().filter(entry -> !entry.getValue().closed() && !entry.getValue().expired(day, proposalDays)
            && orders.propose().stream().noneMatch(proposal -> proposal.id().equals(entry.getKey()))).count();
        if (open + proposals.size() > EconomyRecords.MAX_DEALS)
            throw new IllegalArgumentException("At most " + EconomyRecords.MAX_DEALS + " open deals you proposed; cancel some first");
        List<Found> accepted = new ArrayList<>(), rejected = new ArrayList<>(), cancelled = new ArrayList<>();
        for (String reference : orders.accept()) {
            Found found = answerable(context, reference, day, proposalDays);
            if (TradeLog.sanctioned(context.kingdom(), self, found.proposer(), found.proposerId()))
                throw new IllegalArgumentException("Deal " + reference + ": a sanction stands between you and " + found.proposerId());
            accepted.add(found);
        }
        for (String reference : orders.reject()) rejected.add(answerable(context, reference, day, proposalDays));
        for (String reference : orders.cancel()) {
            Found found = find(context, reference);
            if (!found.deal().isParty(self) || found.deal().closed())
                throw new IllegalArgumentException("Deal " + reference + " is not an open deal of yours");
            cancelled.add(found);
        }
        return () -> {
            for (int i = 0; i < proposals.size(); i++) {
                Deal deal = proposals.get(i);
                String id = orders.propose().get(i).id();
                own.put(id, deal);
                notify(context, deal.counterparty, "deal", self + " proposed deal " + self + ":" + id + ": " + deal.terms());
            }
            // Finished deals stay visible as history until room is needed; open ones are bounded above.
            var finished = own.entrySet().iterator();
            while (own.size() > EconomyRecords.MAX_STORED_DEALS && finished.hasNext()) {
                Deal deal = finished.next().getValue();
                if (deal.closed() || deal.expired(day, proposalDays)) finished.remove();
            }
            for (Found found : accepted) {
                found.deal().status = Deal.ACCEPTED;
                found.deal().acceptedDay = day;
                notify(context, found.proposerId(), "deal", self + " accepted deal " + found.proposerId() + ":" + found.id() + ": " + found.deal().terms());
            }
            for (Found found : rejected) {
                found.deal().status = Deal.REJECTED;
                notify(context, found.proposerId(), "deal", self + " rejected deal " + found.proposerId() + ":" + found.id());
            }
            for (Found found : cancelled) {
                Deal deal = found.deal();
                boolean broken = Deal.ACCEPTED.equals(deal.status);
                deal.status = broken ? Deal.BROKEN : Deal.CANCELLED;
                if (broken) deal.brokenBy = self;
                notify(context, deal.other(self), "deal", self + (broken ? " broke" : " withdrew") + " deal " + found.proposerId() + ":" + found.id());
            }
        };
    }

    private static boolean standing(DecisionContext context, String king) {
        KingdomState state = context.kingdoms().get(king);
        return state != null && !state.collapsed && context.config().kings().stream().anyMatch(k -> k.enabled() && k.id().equals(king));
    }

    private static Found find(DecisionContext context, String reference) {
        var key = DealsField.split(reference, context.kingId());
        KingdomState proposer = context.kingdoms().get(key.getKey());
        Deal deal = proposer == null || proposer.economy == null ? null : proposer.economy.deals.get(key.getValue());
        if (deal == null) throw new IllegalArgumentException("Unknown deal " + reference);
        return new Found(proposer, key.getKey(), key.getValue(), deal);
    }

    private static Found answerable(DecisionContext context, String reference, long day, int proposalDays) {
        Found found = find(context, reference);
        if (!context.kingId().equals(found.deal().counterparty) || !Deal.PROPOSED.equals(found.deal().status) || found.deal().expired(day, proposalDays))
            throw new IllegalArgumentException("Deal " + reference + " is not an open proposal to you");
        return found;
    }

    /** Journals the change for both Kings and asks the other King to review soon. */
    private static void notify(DecisionContext context, String other, String category, String summary) {
        context.events().append(context.kingId(), category, summary);
        context.events().append(other, category, summary);
        KingdomState state = context.kingdoms().get(other);
        if (state != null) state.nextReviewTick = Math.min(state.nextReviewTick, context.tick() + REVIEW_NUDGE_TICKS);
    }
}
