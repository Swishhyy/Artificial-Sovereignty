package com.swishhyy.artificialsovereignty.world.livestock;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.farming.Livestock;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * leash operation=leash|tie|unleash with real leads. leash: species, optional radius 1-16; puts one carried
 * lead on the nearest such animal (vanilla leash physics then pull it along; it snaps and drops the lead when
 * the actor gets more than 12 blocks ahead). tie: remembered fence or x,y,z; ties every animal the actor leads
 * to that fence. unleash: removes the leads from animals the actor leads, or from those tied to the fence at
 * x,y,z when given, returning each lead to the inventory.
 */
public final class LeashAction implements WorldAction {
    private static final double KNOT_REACH = 3;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        return switch (args.getOrDefault("operation", "leash")) {
            case "leash" -> leash(context, args);
            case "tie" -> tie(context, args);
            case "unleash" -> unleash(context, args);
            default -> throw new IllegalArgumentException("leash operation must be leash, tie or unleash");
        };
    }

    private static Outcome leash(ActionContext context, Map<String, String> args) {
        EntityType<?> species = Livestock.species(args);
        if (PhysicalInventory.count(context.actor().getInventory(), Items.LEAD) < 1) {
            context.report().accept("leash needs a lead in inventory.");
            return Outcome.FAILURE;
        }
        int radius = Livestock.radius(args);
        var actor = context.actor();
        Animal animal = context.level().getEntitiesOfClass(Animal.class, actor.getBoundingBox().inflate(radius),
                candidate -> candidate.getType() == species && candidate.isAlive() && !candidate.isLeashed() && candidate.canBeLeashed()
                    && Livestock.unclaimed(candidate) && actor.distanceTo(candidate) <= radius && LureAction.mayTake(context, candidate.blockPosition()))
            .stream().min(Comparator.comparingDouble(actor::distanceToSqr)).orElse(null);
        if (animal == null) return Outcome.FAILURE;
        Outcome reach = Livestock.reach(context, animal);
        if (reach != Outcome.SUCCESS) return reach;
        PhysicalInventory.take(actor.getInventory(), Items.LEAD, 1);
        animal.setLeashedTo(actor, true);
        return Outcome.SUCCESS;
    }

    private static Outcome tie(ActionContext context, Map<String, String> args) {
        BlockPos fence = GatheringSupport.position(context, args);
        if (!GatheringSupport.loaded(context.level(), fence) || !context.mayEdit().test(fence)
            || !context.level().getBlockState(fence).is(BlockTags.FENCES)) return Outcome.FAILURE;
        List<Leashable> led = Leashable.leashableLeashedTo(context.actor());
        if (led.isEmpty()) return Outcome.FAILURE;
        Outcome approach = GatheringSupport.approach(context, fence, KNOT_REACH);
        if (approach != Outcome.SUCCESS) return approach;
        LeashFenceKnotEntity knot = LeashFenceKnotEntity.getOrCreateKnot(context.level(), fence);
        led.forEach(animal -> animal.setLeashedTo(knot, true));
        return Outcome.SUCCESS;
    }

    private static Outcome unleash(ActionContext context, Map<String, String> args) {
        Entity holder = context.actor();
        if (args.containsKey("x") && args.containsKey("y") && args.containsKey("z")) {
            BlockPos fence = GatheringSupport.position(context, args);
            if (!GatheringSupport.loaded(context.level(), fence) || !context.mayEdit().test(fence)) return Outcome.FAILURE;
            holder = LeashFenceKnotEntity.getKnot(context.level(), fence).orElse(null);
            if (holder == null) return Outcome.FAILURE;
            Outcome approach = GatheringSupport.approach(context, fence, KNOT_REACH);
            if (approach != Outcome.SUCCESS) return approach;
        }
        List<Leashable> led = Leashable.leashableLeashedTo(holder);
        if (led.isEmpty()) return Outcome.FAILURE;
        for (Leashable animal : led) {
            animal.removeLeash();
            GatheringSupport.giveOrDrop(context, List.of(new ItemStack(Items.LEAD)));
        }
        if (holder instanceof LeashFenceKnotEntity knot) knot.discard();
        return Outcome.SUCCESS;
    }
}
