package com.swishhyy.artificialsovereignty.world.logistics;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.construction.Materials;
import com.swishhyy.artificialsovereignty.economy.Deal;
import com.swishhyy.artificialsovereignty.economy.DealsField;
import com.swishhyy.artificialsovereignty.economy.EconomySettings;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import java.util.Map;

/**
 * deliver_to_king: a caravan step. The carrier walks to the other party's King (loaded, within 48 blocks;
 * travel or follow_route first for longer trips) and makes one delivery of an accepted deal as a real,
 * all-or-nothing exchange between its own inventory and that King's.
 */
public final class DeliverToKingAction implements WorldAction {
    static final double APPROACH_DISTANCE = 48;
    static final double EXCHANGE_DISTANCE_SQR = 16;
    private static final double WALK_SPEED = 0.9;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        if (!EconomySettings.active().allowDeals()) return refuse(context, "Deals between Kings are disabled on this server.");
        String self = context.kingId();
        String reference = args.get("deal");
        if (reference == null || !DealsField.REFERENCE.matcher(reference).matches())
            throw new IllegalArgumentException("deliver_to_king needs deal=<proposer:id> (or your own deal id)");
        var key = DealsField.split(reference, self);
        KingdomState proposer = key.getKey().equals(self) ? context.kingdom() : SovereigntyGame.standingKingdom(key.getKey());
        Deal deal = proposer == null ? null : proposer.economy().deals.get(key.getValue());
        if (deal == null || !deal.isParty(self)) throw new IllegalArgumentException("Unknown deal " + reference);
        String otherId = deal.other(self);
        KingdomState other = otherId.equals(key.getKey()) ? proposer : SovereigntyGame.standingKingdom(otherId);
        long day = TradeLog.day(context.server());
        if (other == null) return refuse(context, "Deal " + reference + ": kingdom " + otherId + " is not standing.");
        if (!deal.deliverable(day))
            return refuse(context, "Deal " + reference + " is " + deal.status + " with " + deal.deliveries + "/" + deal.times
                + " delivered; no delivery is due now.");
        if (context.kingdom().government.hostileTo("king:" + otherId) || other.government.hostileTo("king:" + self)
            || TradeLog.sanctioned(context.kingdom(), self, other, otherId))
            return refuse(context, "Deal " + reference + ": hostility or a sanction stands between " + self + " and " + otherId + ".");
        Villager recipient = SovereigntyGame.loadedKing(context.server(), otherId);
        Villager carrier = context.actor();
        if (recipient == null || recipient.level() != carrier.level() || carrier.distanceTo(recipient) > APPROACH_DISTANCE)
            return refuse(context, "King " + otherId + " is not loaded within " + (int) APPROACH_DISTANCE
                + " blocks; travel or follow_route closer first.");
        if (carrier.distanceToSqr(recipient) > EXCHANGE_DISTANCE_SQR) {
            if (carrier.getNavigation().moveTo(recipient.getX(), recipient.getY(), recipient.getZ(), WALK_SPEED)) return Outcome.RUNNING;
            return refuse(context, "No path to King " + otherId + ".");
        }
        boolean proposing = self.equals(deal.proposer);
        String sent = proposing ? deal.give : deal.receive;
        int sentCount = proposing ? deal.quantity : deal.price;
        String received = proposing ? deal.receive : deal.give;
        int receivedCount = proposing ? deal.price : deal.quantity;
        Item sentItem = sent == null ? null : GatheringSupport.item(sent);
        Item receivedItem = received == null ? null : GatheringSupport.item(received);
        String problem = Swap.problem(carrier.getInventory(), sentItem, sentCount, recipient.getInventory(), receivedItem, receivedCount);
        if (problem != null || !Swap.exchange(carrier.getInventory(), sentItem, sentCount, recipient.getInventory(), receivedItem, receivedCount))
            return refuse(context, "Deal " + reference + " delivery failed: " + (problem == null ? "the exchange could not complete" : problem) + ".");
        deal.delivered(day);
        String label = "deal " + deal.proposer + ":" + key.getValue();
        context.kingdom().economy().trades.record(day, "king:" + otherId, key(sent), sentCount, key(received), receivedCount, label);
        other.economy().trades.record(day, "king:" + self, key(received), receivedCount, key(sent), sentCount, label);
        String summary = self + " delivered " + label + " (" + deal.deliveries + "/" + deal.times + "): " + deal.terms();
        SovereigntyGame.logEvent(context.server(), self, "trade", summary);
        SovereigntyGame.logEvent(context.server(), otherId, "trade", summary);
        return Outcome.SUCCESS;
    }

    private static String key(String item) {
        return item == null ? null : Materials.key(item);
    }

    private static Outcome refuse(ActionContext context, String reason) {
        context.report().accept(reason);
        return Outcome.FAILURE;
    }
}
