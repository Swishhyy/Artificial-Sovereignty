package com.swishhyy.artificialsovereignty.world.housing;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.farming.EatAction;
import com.swishhyy.artificialsovereignty.world.farming.Livestock;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * treat: item (a carried food, potion or other consumable), optional citizen=<UUID> else the nearest injured
 * member of the kingdom (King included) within radius 1-16 (default 8). Walks to the patient and gives
 * them one real item: its vanilla consume effects apply (healing potions, golden apple regeneration) and
 * food heals half a health point per nutrition point. Leftovers such as glass bottles return to the healer.
 */
public final class TreatAction implements WorldAction {
    static final int DEFAULT_RADIUS = 8;
    static final int MAX_RADIUS = 16;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        Item remedy = GatheringSupport.item(args.get("item"));
        if (!new ItemStack(remedy).has(DataComponents.CONSUMABLE))
            throw new IllegalArgumentException("treat item must be something that can be eaten or drunk");
        Villager patient = patient(context, args);
        if (patient == null) return Outcome.FAILURE;
        SimpleContainer inventory = context.actor().getInventory();
        int slot = -1;
        for (int index = 0; index < inventory.getContainerSize() && slot < 0; index++)
            if (inventory.getItem(index).is(remedy)) slot = index;
        if (slot < 0) {
            context.report().accept("treat carries no " + BuiltInRegistries.ITEM.getKey(remedy).getPath() + ".");
            return Outcome.FAILURE;
        }
        if (patient != context.actor()) {
            Outcome reach = Livestock.reach(context, patient);
            if (reach != Outcome.SUCCESS) return reach;
        }
        ItemStack dose = inventory.removeItem(slot, 1);
        FoodProperties food = dose.get(DataComponents.FOOD);
        ItemStack leftover = dose.finishUsingItem(context.level(), patient);
        if (food != null) patient.heal(food.nutrition() * EatAction.HEALTH_PER_NUTRITION);
        GatheringSupport.giveOrDrop(context, List.of(leftover));
        context.kingdom().workers.stream().filter(worker -> worker.uuid.equals(patient.getStringUUID()) && worker.loyalty != null).findFirst()
            .ifPresent(worker -> CitizenTraits.remember(worker, context.server().overworld().getGameTime() / 24000L,
                "was treated with " + BuiltInRegistries.ITEM.getKey(remedy).getPath()));
        return Outcome.SUCCESS;
    }

    /** The named or nearest injured loaded member of the actor's own kingdom, in reach of the actor's level. */
    private static Villager patient(ActionContext context, Map<String, String> args) {
        Set<String> members = new java.util.HashSet<>();
        if (context.kingdom().kingUuid != null) members.add(context.kingdom().kingUuid);
        context.kingdom().workers.forEach(worker -> members.add(worker.uuid));
        String named = args.get("citizen");
        if (named != null && !members.contains(named)) throw new IllegalArgumentException("treat citizen must be a member of your kingdom");
        int radius = GatheringSupport.number(args, "radius", DEFAULT_RADIUS, 1, MAX_RADIUS);
        var actor = context.actor();
        return context.level().getEntitiesOfClass(Villager.class, actor.getBoundingBox().inflate(radius),
                villager -> villager.isAlive() && villager.getHealth() < villager.getMaxHealth()
                    && (named == null ? members.contains(villager.getStringUUID()) : named.equals(villager.getStringUUID())))
            .stream().min(Comparator.comparingDouble(actor::distanceToSqr)).orElse(null);
    }
}
