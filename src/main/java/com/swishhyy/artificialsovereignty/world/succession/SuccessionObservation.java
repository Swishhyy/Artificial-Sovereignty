package com.swishhyy.artificialsovereignty.world.succession;

import com.swishhyy.artificialsovereignty.world.KingdomState;

/** King-facing succession summary: the mode that crowned this King and the designated heir, if any. */
public final class SuccessionObservation {
    public static final int MAX_CHARACTERS = 200;

    private SuccessionObservation() {}

    public static String render(KingdomState kingdom) {
        SuccessionRecord record = kingdom.succession;
        if (record == null || (record.heir == null && record.lastMode == null)) return null;
        StringBuilder text = new StringBuilder();
        if (record.lastMode != null) text.append("you were chosen by ").append(record.lastMode);
        if (record.heir != null) {
            if (!text.isEmpty()) text.append("; ");
            boolean living = kingdom.workers.stream().anyMatch(worker -> record.heir.equals(worker.uuid));
            text.append("designated heir ").append(record.heir).append(living ? "" : " (no longer your citizen)");
        }
        return text.toString();
    }
}
