package com.swishhyy.artificialsovereignty.world.survival;

import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.world.farming.EatAction;
import com.swishhyy.artificialsovereignty.world.navigation.Terrain;
import com.swishhyy.artificialsovereignty.world.settlement.SpawnGround;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Involuntary self-preservation for managed villagers, configured in survival.json: step out of lava, fire
 * and other dangerous blocks, and (only if the administrator opts in) eat carried food when badly hurt.
 * Runs from the villager's own server tick.
 * It never flees from creatures or leaves the kingdom's rules; fighting back is SelfDefense, run ahead of the job.
 */
public final class SurvivalReflex {
    static final int INTERVAL_TICKS = 10;
    static final int ESCAPE_HORIZONTAL = 4;
    static final int ESCAPE_VERTICAL = 2;
    static final double ESCAPE_SPEED = 1.0;
    /** Ticks between reflex meals, long enough for the meal's healing to show before another. */
    static final int EAT_COOLDOWN_TICKS = 100;
    /** Eaten first to last; bread is last because recruiting and upkeep spend it. Harmful foods are never eaten by reflex. */
    static final List<Item> REFLEX_FOODS = List.of(Items.COOKED_BEEF, Items.COOKED_PORKCHOP, Items.COOKED_MUTTON,
        Items.COOKED_CHICKEN, Items.COOKED_SALMON, Items.COOKED_COD, Items.COOKED_RABBIT, Items.BAKED_POTATO,
        Items.GOLDEN_CARROT, Items.APPLE, Items.CARROT, Items.BEETROOT, Items.BREAD);

    private SurvivalReflex() {}

    public static void tick(ServerLevel level, Citizen villager) {
        if (villager.tickCount % INTERVAL_TICKS != 0 || !villager.isAlive()) return;
        SurvivalSettings settings = SurvivalSettings.active();
        if (settings.escapeHazards() && villager.getVehicle() == null && inHazard(level, villager)) escape(level, villager);
        if (settings.eatBelowHealth() > 0 && villager.getHealth() < settings.eatBelowHealth() && mealDue(villager)) eat(villager);
    }

    private static boolean inHazard(ServerLevel level, Citizen villager) {
        if (villager.isInLava()) return true;
        String hazard = Terrain.hazard(level, villager.blockPosition());
        return hazard != null && !hazard.equals(Terrain.UNLOADED);
    }

    /** Walks to the nearest loaded, safe standing spot; vanilla pathing decides the route. */
    private static void escape(ServerLevel level, Citizen villager) {
        BlockPos here = villager.blockPosition();
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos candidate : BlockPos.betweenClosed(here.offset(-ESCAPE_HORIZONTAL, -ESCAPE_VERTICAL, -ESCAPE_HORIZONTAL),
                here.offset(ESCAPE_HORIZONTAL, ESCAPE_VERTICAL, ESCAPE_HORIZONTAL))) {
            double distance = candidate.distSqr(here);
            if (distance == 0 || distance >= bestDistance || !level.hasChunkAt(candidate) || !SpawnGround.standing(level, candidate)) continue;
            best = candidate.immutable();
            bestDistance = distance;
        }
        if (best != null) villager.getNavigation().moveTo(best.getX() + .5, best.getY(), best.getZ() + .5, ESCAPE_SPEED);
    }

    // shortcut: process-wide and unsaved, like HurtMemory; a restart only allows one early meal.
    private static final Map<UUID, Integer> LAST_MEAL = new HashMap<>();

    private static boolean mealDue(Citizen villager) {
        Integer last = LAST_MEAL.get(villager.getUUID());
        return last == null || villager.tickCount - last >= EAT_COOLDOWN_TICKS || villager.tickCount < last;
    }

    private static void eat(Citizen villager) {
        for (Item food : REFLEX_FOODS) {
            var nutrition = food.components().get(DataComponents.FOOD);
            if (nutrition == null || !PhysicalInventory.take(villager.getInventory(), food, 1)) continue;
            villager.heal(nutrition.nutrition() * EatAction.HEALTH_PER_NUTRITION);
            LAST_MEAL.put(villager.getUUID(), villager.tickCount);
            return;
        }
    }

    public static void forget(UUID member) {
        LAST_MEAL.remove(member);
    }

    public static void clear() {
        LAST_MEAL.clear();
    }
}
