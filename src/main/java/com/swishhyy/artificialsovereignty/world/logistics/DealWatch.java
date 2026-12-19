package com.swishhyy.artificialsovereignty.world.logistics;

import com.swishhyy.artificialsovereignty.economy.Deal;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import net.minecraft.server.MinecraftServer;

/** Journals missed scheduled deliveries (late tribute, unpaid contract instalments) of a kingdom's deals to both Kings. */
public final class DealWatch {
    private DealWatch() {}

    /** Cheap: at most the proposer's stored deals; run from the kingdom pass. */
    public static void check(MinecraftServer server, String proposerId, KingdomState proposer) {
        if (proposer.economy == null || proposer.economy.deals.isEmpty()) return;
        long day = TradeLog.day(server);
        proposer.economy.deals.forEach((id, deal) -> {
            int missed = deal.newlyMissed(day);
            if (missed == 0) return;
            String debtor = debtor(deal);
            String summary = "Breach of deal " + proposerId + ":" + id + ": " + missed + " scheduled deliver" + (missed == 1 ? "y" : "ies")
                + " overdue (" + deal.deliveries + "/" + deal.times + " made" + (debtor == null ? "" : ", owed by " + debtor) + "): " + deal.terms();
            SovereigntyGame.logEvent(server, deal.proposer, "breach", summary);
            SovereigntyGame.logEvent(server, deal.counterparty, "breach", summary);
        });
    }

    /** The side that owes goods when only one side gives (tribute); null when both give, since either may deliver. */
    private static String debtor(Deal deal) {
        if (deal.receive == null) return deal.proposer;
        if (deal.give == null) return deal.counterparty;
        return null;
    }
}
