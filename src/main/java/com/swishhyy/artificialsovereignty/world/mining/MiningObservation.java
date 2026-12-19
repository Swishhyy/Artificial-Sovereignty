package com.swishhyy.artificialsovereignty.world.mining;

import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import com.swishhyy.artificialsovereignty.world.observation.ObservationContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import java.util.UUID;

/** King observation sections for extraction sites and the tools citizens are holding. */
public final class MiningObservation {
    public static final int MAX_SITE_CHARACTERS = 1200;
    public static final int MAX_TOOL_CHARACTERS = 900;
    private static final int MAX_CITIZENS_LISTED = 16;

    private MiningObservation() {}

    public static String sites(ObservationContext context) {
        return context.kingdom().extraction == null ? null : context.kingdom().extraction.render(context.day());
    }

    /** Each loaded citizen's held item with remaining durability; unloaded citizens are not guessed at. */
    public static String tools(ObservationContext context) {
        StringBuilder text = new StringBuilder();
        int listed = 0;
        for (CitizenState citizen : context.kingdom().workers) {
            if (listed >= MAX_CITIZENS_LISTED) break;
            Villager villager = loaded(context, citizen.uuid);
            if (villager == null || villager.getMainHandItem().isEmpty()) continue;
            text.append(citizen.uuid, 0, Math.min(8, citizen.uuid.length())).append(' ').append(GatheringSupport.held(villager)).append("; ");
            listed++;
        }
        return text.toString().strip();
    }

    private static Villager loaded(ObservationContext context, String rawUuid) {
        if (rawUuid == null) return null;
        UUID uuid;
        try {
            uuid = UUID.fromString(rawUuid);
        } catch (IllegalArgumentException malformed) {
            return null;
        }
        for (ServerLevel level : context.server().getAllLevels())
            if (level.getEntity(uuid) instanceof Villager villager) return villager;
        return null;
    }
}
