package com.swishhyy.artificialsovereignty.world.logistics;

import com.swishhyy.artificialsovereignty.construction.Materials;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import net.minecraft.server.MinecraftServer;

/** Records completed exchanges in both sides' trade books and journals, and answers sanction checks between Kings. */
public final class TradeLog {
    private TradeLog() {}

    /** True when either King sanctions the other; offers, deals and deliveries between them are refused without hostility. */
    public static boolean sanctioned(KingdomState first, String firstId, KingdomState second, String secondId) {
        return first.relations().foreign().sanctioned("king:" + secondId) || second.relations().foreign().sanctioned("king:" + firstId);
    }

    /** The buyer King's citizen took the seller's standing offer: the seller gave goods and received payment. */
    public static void kingAccepted(MinecraftServer server, KingdomState seller, String sellerId, KingdomState buyer, String buyerId,
                                    String offer, String goods, int quantity, String payment, int price) {
        long day = day(server);
        String label = "offer " + offer;
        seller.economy().trades.record(day, "king:" + buyerId, Materials.key(goods), quantity, Materials.key(payment), price, label);
        seller.economy().trades.offerAccepted(offer);
        buyer.economy().trades.record(day, "king:" + sellerId, Materials.key(payment), price, Materials.key(goods), quantity, label);
        String summary = buyerId + " accepted offer " + offer + ": " + quantity + " " + goods + " for " + price + " " + payment;
        SovereigntyGame.logEvent(server, sellerId, "trade", summary);
        SovereigntyGame.logEvent(server, buyerId, "trade", summary);
    }

    /** A player took the King's standing offer. */
    public static void playerAccepted(MinecraftServer server, KingdomState seller, String sellerId, String player,
                                      String offer, String goods, int quantity, String payment, int price) {
        seller.economy().trades.record(day(server), "player:" + player, Materials.key(goods), quantity, Materials.key(payment), price, "offer " + offer);
        seller.economy().trades.offerAccepted(offer);
        SovereigntyGame.logEvent(server, sellerId, "trade", player + " accepted offer " + offer + ": " + quantity + " " + goods
            + " for " + price + " " + payment);
    }

    static long day(MinecraftServer server) {
        return server.overworld().getGameTime() / 24000L;
    }
}
