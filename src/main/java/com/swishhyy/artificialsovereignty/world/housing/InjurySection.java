package com.swishhyy.artificialsovereignty.world.housing;

import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.farming.FoodSection;
import com.swishhyy.artificialsovereignty.world.observation.ObservationContext;
import net.minecraft.world.entity.npc.villager.Villager;
import java.util.Locale;

/** The King's "injured" observation: loaded members below full health, so it can order treatment. */
public final class InjurySection {
    public static final int MAX_CHARACTERS = 500;
    static final int MAX_LISTED = 10;

    private InjurySection() {}

    public static String render(ObservationContext context) {
        StringBuilder text = new StringBuilder();
        int listed = 0;
        if (context.king() != null && injured(context.king())) {
            text.append("you ").append(health(context.king()));
            listed++;
        }
        for (CitizenState worker : context.kingdom().workers) {
            if (listed >= MAX_LISTED) break;
            Villager villager = FoodSection.loadedVillager(context.server(), worker.uuid);
            if (villager == null || !villager.isAlive() || !injured(villager)) continue;
            if (listed++ > 0) text.append(", ");
            text.append(worker.uuid).append(' ').append(health(villager));
        }
        return listed == 0 ? null : text.append(" (health/max; treat item=<food or potion> heals with real items)").toString();
    }

    private static boolean injured(Villager villager) {
        return villager.getHealth() < villager.getMaxHealth();
    }

    private static String health(Villager villager) {
        return String.format(Locale.ROOT, "%.0f/%.0f", villager.getHealth(), villager.getMaxHealth());
    }
}
