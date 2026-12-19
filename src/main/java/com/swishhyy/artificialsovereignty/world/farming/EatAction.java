package com.swishhyy.artificialsovereignty.world.farming;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.farming.FarmingSettings;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import com.swishhyy.artificialsovereignty.world.housing.CitizenTraits;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import java.util.Map;

/**
 * eat: optional item (default bread). Consumes one carried food and heals half a health point per nutrition
 * point. Bread, and foods farming.json accepts for upkeep, also clear the eater's hunger days; other food only
 * heals. With housing.json personalTraits, a citizen's favourite food raises its loyalty.
 */
public final class EatAction implements WorldAction {
    /** Health restored per nutrition point; bread (nutrition 5) heals 2.5. */
    public static final float HEALTH_PER_NUTRITION = 0.5f;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        Item food = args.containsKey("item") ? GatheringSupport.item(args.get("item")) : Items.BREAD;
        FoodProperties nutrition = food.components().get(DataComponents.FOOD);
        if (nutrition == null) throw new IllegalArgumentException("eat item must be a food");
        if (!PhysicalInventory.take(context.actor().getInventory(), food, 1)) return Outcome.FAILURE;
        var id = BuiltInRegistries.ITEM.getKey(food);
        if (FarmingSettings.active().breadValue(id.toString()) > 0) context.citizen().hungerDays = 0;
        context.actor().heal(nutrition.nutrition() * HEALTH_PER_NUTRITION);
        var citizen = context.citizen();
        // Loyalty exists only once housing.json personalTraits assigned it.
        if (citizen.loyalty != null && id.getPath().equals(citizen.favouriteFood)) {
            CitizenTraits.addLoyalty(citizen, CitizenTraits.FAVOURITE_MEAL_GAIN);
            CitizenTraits.remember(citizen, context.server().overworld().getGameTime() / 24000L, "enjoyed " + id.getPath());
        }
        return Outcome.SUCCESS;
    }
}
