package com.swishhyy.artificialsovereignty.world.governance;

import com.swishhyy.artificialsovereignty.governance.CivicRecords;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.observation.ObservationContext;

/** The King's own civic records: polity, law history, applications, offices, trials, bounties, loyalty and arrears. */
public final class CivicObservation {
    public static final int MAX_CHARACTERS = 2000;

    private CivicObservation() {}

    public static String render(ObservationContext context) {
        KingdomState kingdom = context.kingdom();
        CivicRecords civic = kingdom.civic();
        StringBuilder text = new StringBuilder();
        append(text, "polity", kingdom.government.polity().describe().replace('\n', ';'));
        if (kingdom.government.lawRecords != null && !kingdom.government.lawRecords.isEmpty())
            append(text, "law records", kingdom.government.lawRecords.toString());
        append(text, "applications", civic.citizenship.summary());
        append(text, "office holders", civic.appointments.summary());
        append(text, "trials awaiting your verdict", civic.trials.summary());
        append(text, "bounties", civic.bounties.summary());
        append(text, "citizen detentions", civic.justice.citizenDetentionSummary());
        append(text, "loyalty", civic.politics.summary(kingdom.workers.stream().map(worker -> worker.uuid).toList()));
        append(text, "member tax arrears (days)", civic.taxes.summary());
        return text.toString();
    }

    private static void append(StringBuilder text, String label, String value) {
        if (value == null || value.isBlank()) return;
        if (!text.isEmpty()) text.append(" | ");
        text.append(label).append(": ").append(value);
    }
}
