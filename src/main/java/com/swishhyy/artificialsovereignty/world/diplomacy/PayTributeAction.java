package com.swishhyy.artificialsovereignty.world.diplomacy;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.diplomacy.ForeignAffairs;
import com.swishhyy.artificialsovereignty.diplomacy.TreatyTerms;
import com.swishhyy.artificialsovereignty.diplomacy.TributeLedger;
import com.swishhyy.artificialsovereignty.governance.Treaty;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.players.InventoryExchange;
import com.swishhyy.artificialsovereignty.world.players.KingdomHost;
import com.swishhyy.artificialsovereignty.world.players.PlayerInteractions;
import java.util.Map;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * "pay_tribute": a citizen carrying this period's owed items, standing beside the recipient King,
 * hands them over. The payment is recorded only after the items moved; nothing is created or skipped.
 */
public final class PayTributeAction implements WorldAction {
    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        String key = arguments.get("treaty");
        if (key == null || !key.matches("[^:\\s]{1,64}:[a-zA-Z0-9_-]{1,32}"))
            throw new IllegalArgumentException("pay_tribute needs treaty=<proposer>:<treaty id>");
        KingdomHost host = PlayerInteractions.host();
        String self = context.kingId();
        KingdomState proposer = host.kingdoms().get(key.substring(0, key.indexOf(':')));
        Treaty treaty = proposer == null ? null : proposer.civic().treaties.get(key);
        TreatyTerms terms = proposer == null ? null : proposer.relations().foreign().terms.get(key);
        if (treaty == null || treaty.status != Treaty.Status.ACTIVE || terms == null)
            throw new IllegalArgumentException("pay_tribute: " + key + " is not an active treaty with typed terms");
        TreatyTerms.Obligation owed = terms.obligations(treaty.proposer, treaty.partner).stream()
            .filter(obligation -> obligation.payer().equals(self)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("pay_tribute: you owe nothing under " + key));
        long day = host.day(context.server());
        long period = TributeLedger.period(treaty.changedDay, day, terms.everyDays());
        ForeignAffairs records = proposer.relations().foreign();
        TributeLedger ledger = records.ledger(key, self);
        if (!ledger.payable(period)) {
            context.report().accept("Tribute under " + key + " is already paid for this period.");
            return Outcome.SUCCESS;
        }
        KingdomState recipient = host.standing(owed.recipient());
        Villager king = recipient == null ? null : host.king(context.server(), recipient);
        Villager actor = context.actor();
        if (king == null || king.level() != actor.level() || actor.distanceToSqr(king) > Embassies.PRESENCE_DISTANCE_SQR) {
            context.report().accept("pay_tribute: stand beside King " + owed.recipient() + " (move_to target=king:" + owed.recipient() + ")");
            return Outcome.FAILURE;
        }
        if (!InventoryExchange.move(actor.getInventory(), king.getInventory(), owed.items())) {
            context.report().accept("pay_tribute: carry " + owed.items() + " as plain items; King " + owed.recipient() + " also needs room");
            return Outcome.FAILURE;
        }
        ledger.pay(period);
        context.kingdom().relations().foreign().contact(owed.recipient(), day);
        recipient.relations().foreign().contact(self, day);
        String text = self + " paid " + owed.items() + " to " + owed.recipient() + " under " + key + " (" + ledger + ")";
        host.event(context.server(), self, "tribute", text);
        host.event(context.server(), owed.recipient(), "tribute", text);
        host.save();
        return Outcome.SUCCESS;
    }
}
