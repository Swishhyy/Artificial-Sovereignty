package com.swishhyy.artificialsovereignty.world.logistics;

import com.swishhyy.artificialsovereignty.economy.EconomyField;
import com.swishhyy.artificialsovereignty.economy.EconomyRecords;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.registries.BuiltInRegistries;

/** Resolves item IDs in economy decisions, including the "currency" alias, to canonical registry IDs. */
final class ItemNames {
    private ItemNames() {}

    /** The currency in effect once this decision applies: the one it declares, else the kingdom's current one. */
    static EconomyRecords.Currency currency(DecisionContext context) {
        var field = context.field(EconomyField.NAME);
        if (field != null) {
            var orders = EconomyField.parse(field);
            if (orders.currencySet()) return orders.currency();
        }
        return context.kingdom().economy().currency;
    }

    /** A real item's full ID; "currency" becomes the currency's backing item. Throws for unknown items. */
    static String resolve(DecisionContext context, String item) {
        if (EconomyField.CURRENCY_ALIAS.equals(item)) {
            EconomyRecords.Currency currency = currency(context);
            if (currency == null) throw new IllegalArgumentException("\"currency\" used but no currency is declared (economy.currency)");
            item = currency.item();
        }
        return BuiltInRegistries.ITEM.getKey(GatheringSupport.item(item)).toString();
    }
}
