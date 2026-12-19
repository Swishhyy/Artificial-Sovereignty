package com.swishhyy.artificialsovereignty.world.dimensions;

import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.observation.ObservationContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.Villager;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Observation section: the kingdom's own loaded citizens outside its home dimension, where they stand, what they
 * carry and the dangers around them (lava and creatures each can see within a short radius).
 */
public final class ExpeditionObservation {
    public static final int MAX_CHARACTERS = 1200;
    /** How far around each citizen abroad creatures and lava are counted; what the citizen itself could see. */
    static final int HAZARD_RADIUS = 16;
    static final int LAVA_RADIUS = 4;
    private static final int SHORT_UUID = 8;

    private ExpeditionObservation() {}

    public static String render(ObservationContext context) {
        StringBuilder text = new StringBuilder();
        String home = context.kingdom().kingDimension;
        for (CitizenState citizen : context.kingdom().workers) {
            Villager villager = loaded(context, citizen.uuid);
            if (villager == null || !(villager.level() instanceof ServerLevel level)) continue;
            String dimension = Portals.dimension(level);
            if (dimension.equals(home)) continue;
            text.append(citizen.uuid, 0, Math.min(SHORT_UUID, citizen.uuid.length())).append(' ').append(citizen.title)
                .append(" in ").append(dimension.replace("minecraft:", "")).append(" at ").append(villager.blockPosition().toShortString())
                .append(" health ").append(Math.round(villager.getHealth())).append(" carrying ")
                .append(carried(villager)).append(" items").append(hazards(level, villager)).append("; ");
            if (text.length() > MAX_CHARACTERS) break;
        }
        return text.toString().strip();
    }

    /** Lava and nearby creatures by type, hostile ones marked; e.g. ", lava within 4, 1 ghast (hostile), 3 piglin". */
    static String hazards(ServerLevel level, Villager villager) {
        StringBuilder text = new StringBuilder();
        if (DimensionConditions.lavaNearby(level, villager, LAVA_RADIUS)) text.append(", lava within ").append(LAVA_RADIUS);
        Map<String, Integer> counts = new TreeMap<>();
        for (LivingEntity creature : level.getEntitiesOfClass(LivingEntity.class, villager.getBoundingBox().inflate(HAZARD_RADIUS),
                candidate -> candidate != villager && candidate.isAlive() && !(candidate instanceof Villager) && villager.hasLineOfSight(candidate)))
            counts.merge(BuiltInRegistries.ENTITY_TYPE.getKey(creature.getType()).getPath() + (creature instanceof Enemy ? " (hostile)" : ""),
                1, Integer::sum);
        counts.forEach((name, count) -> text.append(", ").append(count).append(' ').append(name));
        return text.toString();
    }

    private static int carried(Villager villager) {
        int total = 0;
        for (int slot = 0; slot < villager.getInventory().getContainerSize(); slot++) total += villager.getInventory().getItem(slot).getCount();
        return total;
    }

    private static Villager loaded(ObservationContext context, String uuid) {
        UUID id = UUID.fromString(uuid);
        for (ServerLevel level : context.server().getAllLevels())
            if (level.getEntity(id) instanceof Villager villager) return villager;
        return null;
    }
}
