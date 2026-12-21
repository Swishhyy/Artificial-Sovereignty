package com.swishhyy.artificialsovereignty.world.observation;

import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.economy.PopulationEconomy;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import com.swishhyy.artificialsovereignty.farming.VanillaFoods;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.farming.FoodSection;
import com.swishhyy.artificialsovereignty.world.survival.SurvivalLedger;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A short 0-100 scorecard of the realm's condition (food, health, armour, weapons, shelter, safety), shown
 * first in every review so the King sees at a glance what is weakest and can plan to raise it. It only counts
 * what is loaded and owned; unloaded members are left out, never counted as empty.
 */
public final class RealmVitals {
    /** Days of food that count as fully stocked. */
    static final int FULL_FOOD_DAYS = 7;
    /** Armour points that count as fully armoured (a full iron set). */
    static final int FULL_ARMOUR = 15;

    private RealmVitals() {}

    /** Raw counts gathered from the world; {@code loaded} includes the King. */
    public record Counts(int citizens, int loaded, float healthFraction, float averageArmour, int armed,
                         int housed, int foodUnits, int dailyNeed, int hurt, int deaths, int hungry) {}

    private record Stat(String name, int score, String detail, String advice) {}

    public static String render(ObservationContext context) {
        int loaded = 0, armed = 0, foodUnits = 0, armourTotal = 0;
        float health = 0;
        List<Citizen> members = new ArrayList<>();
        if (context.king() != null && context.king().isAlive()) members.add(context.king());
        for (CitizenState worker : context.kingdom().workers) {
            Citizen citizen = FoodSection.loadedVillager(context.server(), worker.uuid);
            if (citizen != null && citizen.isAlive()) members.add(citizen);
        }
        for (Citizen member : members) {
            loaded++;
            health += member.getHealth() / Math.max(1f, member.getMaxHealth());
            armourTotal += member.getArmorValue();
            boolean weapon = isWeapon(member.getMainHandItem()) || isWeapon(member.getOffhandItem());
            var inventory = member.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (stack.isEmpty()) continue;
                weapon |= isWeapon(stack);
                foodUnits += foodValue(stack);
            }
            if (weapon) armed++;
        }
        if (context.king() != null && context.king().level() instanceof net.minecraft.server.level.ServerLevel level) {
            foodUnits += com.swishhyy.artificialsovereignty.world.logistics.Pantry.foodUnits(level, context.kingdom());
        } else if (context.kingdom().claimEstablished) {
            var level = com.swishhyy.artificialsovereignty.world.construction.Sites.level(context.server(), context.kingdom().kingDimension);
            if (level != null) foodUnits += com.swishhyy.artificialsovereignty.world.logistics.Pantry.foodUnits(level, context.kingdom());
        }
        int housed = (int) context.kingdom().workers.stream().filter(worker -> worker.bed != null).count();
        int hungry = (context.kingdom().kingBehavior != null && context.kingdom().kingBehavior.hungerDays > 0 ? 1 : 0)
            + (int) context.kingdom().workers.stream().filter(worker -> worker.hungerDays > 0).count();
        int population = context.kingdom().workers.size() + 1;
        int need = PopulationEconomy.dailyBreadRequired(population, context.config().rules().dailyUpkeepBread());
        int[] harm = harm(context.kingdom().survival, context.day());
        return render(new Counts(context.kingdom().workers.size(), loaded, loaded == 0 ? 0 : health / loaded,
            loaded == 0 ? 0 : (float) armourTotal / loaded, armed, housed, foodUnits, need, harm[0], harm[1], hungry));
    }

    /** The scorecard text; the lowest score is named so a plan can target it. */
    static String render(Counts counts) {
        List<Stat> stats = new ArrayList<>();
        int foodScore = counts.dailyNeed() <= 0 ? 100
            : Math.min(100, counts.foodUnits() * 100 / (counts.dailyNeed() * FULL_FOOD_DAYS));
        if (counts.hungry() > 0) foodScore = Math.min(foodScore, Math.max(0, 40 - 15 * counts.hungry()));
        String foodDetail = counts.dailyNeed() <= 0 ? "no upkeep"
            : counts.foodUnits() / counts.dailyNeed() + " days stocked";
        if (counts.hungry() > 0) foodDetail += ", " + counts.hungry() + " hungry";
        stats.add(new Stat("food", foodScore, foodDetail,
            "farm wheat and bake bread, breed and cook animals, fish"));
        if (counts.loaded() > 0) {
            stats.add(new Stat("health", Math.round(counts.healthFraction() * 100), "average of loaded members",
                "eat, sleep in safe beds, stay out of fights you cannot win"));
            stats.add(new Stat("armour", Math.min(100, Math.round(counts.averageArmour() * 100 / FULL_ARMOUR)),
                String.format("average %.1f of %d points", counts.averageArmour(), FULL_ARMOUR),
                "craft and equip leather, then iron armour"));
            stats.add(new Stat("weapons", counts.armed() * 100 / counts.loaded(),
                counts.armed() + " of " + counts.loaded() + " carry a weapon", "craft stone, then iron swords, axes or bows"));
        }
        if (counts.citizens() > 0)
            stats.add(new Stat("shelter", counts.housed() * 100 / counts.citizens(),
                counts.housed() + " of " + counts.citizens() + " citizens have a bed",
                "build a lit, walled house with a bed for every citizen"));
        stats.add(new Stat("safety", Math.max(0, 100 - 10 * counts.hurt() - 30 * counts.deaths()),
            counts.hurt() + " hurt, " + counts.deaths() + " died in " + SurvivalLedger.WINDOW_DAYS + " days",
            "light the area, wall it in, arm guards, stay inside at night"));
        StringBuilder text = new StringBuilder("0-100, higher is better; raise the lowest first. ");
        for (Stat stat : stats) text.append(stat.name()).append(' ').append(stat.score())
            .append(" (").append(stat.detail()).append("); ");
        Stat weakest = stats.stream().min(Comparator.comparingInt(Stat::score)).orElseThrow();
        if (weakest.score() >= 80) text.append("All vitals are healthy: grow, build or expand.");
        else text.append("Weakest: ").append(weakest.name()).append(" - ").append(weakest.advice())
            .append(". Put this in your plan and assign citizens to it.");
        if (counts.loaded() < counts.citizens() + 1)
            text.append(" (Only loaded members counted.)");
        return text.toString();
    }

    private static boolean isWeapon(ItemStack stack) {
        return stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES) || stack.is(ItemTags.SPEARS)
            || stack.is(Items.BOW) || stack.is(Items.CROSSBOW) || stack.is(Items.MACE) || stack.is(Items.TRIDENT);
    }

    private static int foodValue(ItemStack stack) {
        if (stack.is(Items.BREAD)) return stack.getCount();
        Integer value = VanillaFoods.VALUES.get(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        return value == null ? 0 : value * stack.getCount();
    }

    /** {hurt, deaths} within the ledger's window. */
    private static int[] harm(SurvivalLedger ledger, long day) {
        int[] totals = new int[2];
        if (ledger == null || ledger.entries == null) return totals;
        for (SurvivalLedger.Entry entry : ledger.entries)
            if (entry.day >= day - SurvivalLedger.WINDOW_DAYS) totals[entry.death ? 1 : 0] += entry.count;
        return totals;
    }
}
