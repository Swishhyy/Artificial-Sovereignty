package com.swishhyy.artificialsovereignty.world.governance;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.governance.CivicRecords;
import com.swishhyy.artificialsovereignty.governance.JusticeOrders;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import java.util.List;

/** Pardons players and erases criminal records named by the King. */
public final class JusticeHandler implements DecisionHandler {
    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        JusticeOrders orders = JusticeOrders.parse(value);
        CivicRecords records = context.kingdom().civic();
        List<String> pardoned = JusticeOrders.resolve(records.justice, orders.pardon());
        List<String> cleared = JusticeOrders.resolve(records.justice, orders.clear());
        long day = context.day();
        return () -> {
            for (String uuid : pardoned) {
                var record = records.justice.get(uuid);
                if (record == null) continue;
                records.justice.pardon(uuid);
                records.reputation.record(uuid, record.name, day, "pardoned", "");
                context.events().append(context.kingId(), "justice", "Pardoned " + record.name);
            }
            for (String uuid : cleared) {
                var record = records.justice.get(uuid);
                if (record == null) continue;
                records.justice.clear(uuid);
                context.events().append(context.kingId(), "justice", "Cleared the criminal record of " + record.name);
            }
        };
    }
}
