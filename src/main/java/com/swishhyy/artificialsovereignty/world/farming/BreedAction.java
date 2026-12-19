package com.swishhyy.artificialsovereignty.world.farming;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import java.util.List;
import java.util.Map;

/**
 * breed: feeds two adult animals of one species with real breeding food from inventory so they
 * fall in love; vanilla AI then produces the offspring. Succeeds once two are in love.
 */
public final class BreedAction implements WorldAction {
    private static final int PAIR = 2;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        EntityType<?> species = BuiltInRegistries.ENTITY_TYPE.getOptional(GatheringSupport.id(args.get("species")))
            .orElseThrow(() -> new IllegalArgumentException("Unknown species"));
        List<Animal> herd = Livestock.nearby(context, Animal.class, Livestock.radius(args),
            animal -> animal.getType() == species && !animal.isBaby());
        long inLove = herd.stream().filter(Animal::isInLove).count();
        if (inLove >= PAIR) return Outcome.SUCCESS;
        List<Animal> eligible = herd.stream().filter(animal -> animal.getAge() == 0 && animal.canFallInLove()).toList();
        if (inLove + eligible.size() < PAIR) {
            context.report().accept("breed needs two adult " + species.getDescription().getString() + " ready to breed nearby.");
            return Outcome.FAILURE;
        }
        // Feed the partner closest to an animal already in love (love lasts only 30 s and partners must be
        // close), otherwise the animal closest to the actor; a stable choice avoids zig-zagging between targets.
        Animal anchor = herd.stream().filter(Animal::isInLove).findFirst().orElse(null);
        Animal target = eligible.stream().min(java.util.Comparator.comparingDouble(
            animal -> anchor != null ? animal.distanceToSqr(anchor) : context.actor().distanceToSqr(animal))).orElseThrow();
        SimpleContainer inventory = context.actor().getInventory();
        int foodSlot = -1;
        int food = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (!target.isFood(inventory.getItem(slot))) continue;
            if (foodSlot < 0) foodSlot = slot;
            food += inventory.getItem(slot).getCount();
        }
        if (food < PAIR - inLove) {
            context.report().accept("breed has no food that " + species.getDescription().getString() + " accept for both animals.");
            return Outcome.FAILURE;
        }
        Outcome reach = Livestock.reach(context, target);
        if (reach != Outcome.SUCCESS) return reach;
        inventory.removeItem(foodSlot, 1);
        target.setInLove(null);
        return inLove + 1 >= PAIR ? Outcome.SUCCESS : Outcome.RUNNING;
    }
}
