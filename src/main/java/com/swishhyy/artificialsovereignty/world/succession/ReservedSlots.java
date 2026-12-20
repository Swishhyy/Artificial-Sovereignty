package com.swishhyy.artificialsovereignty.world.succession;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.List;
import java.util.Map;

/**
 * King slots an administrator set aside in succession.json for kingdoms born of secession or civil war.
 * A slot is vacant only while it is configured, disabled, and holds no King, citizens or interregnum, so a
 * new kingdom can never displace a living one. The slot's provider and model are the administrator's.
 */
public final class ReservedSlots {
    private ReservedSlots() {}

    public static boolean vacant(SuccessionSettings settings, ModConfiguration config, Map<String, KingdomState> kingdoms, String slot) {
        if (!settings.reservedSlots().contains(slot)) return false;
        boolean disabled = config.kings().stream().anyMatch(king -> king.id().equals(slot) && !king.enabled());
        KingdomState state = kingdoms.get(slot);
        return disabled && (state == null || state.kingUuid == null && state.workers.isEmpty() && !state.successionPending);
    }

    public static List<String> vacant(SuccessionSettings settings, ModConfiguration config, Map<String, KingdomState> kingdoms) {
        return settings.reservedSlots().stream().filter(slot -> vacant(settings, config, kingdoms, slot)).toList();
    }
}
