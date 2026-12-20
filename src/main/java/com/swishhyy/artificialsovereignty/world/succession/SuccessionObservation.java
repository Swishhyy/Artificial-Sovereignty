package com.swishhyy.artificialsovereignty.world.succession;

import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.observation.ObservationContext;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import java.util.ArrayList;
import java.util.List;

/**
 * King-facing succession summary: how this realm and its King came to be, the designated heir and royal family,
 * rival claimants, and, when the server allows secession, the reserved King slots still vacant.
 */
public final class SuccessionObservation {
    public static final int MAX_CHARACTERS = 800;

    private SuccessionObservation() {}

    public static String render(ObservationContext context) {
        List<String> parts = new ArrayList<>();
        String record = render(context.kingdom());
        if (record != null) parts.add(record);
        Realm realm = SovereigntyGame.realm();
        if (realm != null && realm.succession().allowSecession()) {
            List<String> slots = ReservedSlots.vacant(realm.succession(), context.config(), context.kingdoms());
            if (!slots.isEmpty()) parts.add("vacant King slots for independence: " + slots);
        }
        return String.join("; ", parts);
    }

    public static String render(KingdomState kingdom) {
        SuccessionRecord record = kingdom.succession;
        if (record == null) return null;
        List<String> parts = new ArrayList<>();
        if (record.origin != null) parts.add("this realm began by " + record.origin);
        if (record.lastMode != null) parts.add("you were chosen by " + record.lastMode);
        if (record.heir != null) parts.add("designated heir " + record.heir + (citizen(kingdom, record.heir) ? "" : " (no longer your citizen)"));
        if (record.family != null && !record.family.isEmpty())
            parts.add("royal family " + record.family.stream().map(uuid -> citizen(kingdom, uuid) ? uuid : uuid + " (gone)").toList());
        if (record.claimants != null && !record.claimants.isEmpty())
            parts.add("rival claimants to your crown " + record.claimants.stream().filter(uuid -> citizen(kingdom, uuid)).toList());
        return parts.isEmpty() ? null : String.join("; ", parts);
    }

    private static boolean citizen(KingdomState kingdom, String uuid) {
        return kingdom.workers.stream().anyMatch(worker -> uuid.equals(worker.uuid));
    }
}
