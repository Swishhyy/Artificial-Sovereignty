package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.Map;
import java.util.UUID;

/**
 * "hand_over": walk to another citizen of the same kingdom and move real items from the actor's inventory
 * into theirs (weapons, arrows, potions and food included, components kept). Moves what fits; fails when
 * nothing does or the recipient is not loaded nearby.
 */
public final class HandOverAction implements WorldAction {
    private static final int MAX_COUNT = 64;
    private static final double HAND_REACH_SQR = 9;
    private static final double MAX_WALK = 48;
    private static final double WALK_SPEED = 0.9;

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        Item item = GatheringSupport.item(arguments.get("item"));
        int count = GatheringSupport.number(arguments, "count", 1, 1, MAX_COUNT);
        String to = arguments.get("to");
        Villager actor = context.actor();
        if (to == null || context.kingdom().workers.stream().noneMatch(worker -> to.equals(worker.uuid)) && !to.equals(context.kingdom().kingUuid))
            throw new IllegalArgumentException("to must be the UUID of a citizen of your kingdom");
        if (to.equals(context.citizen().uuid)) throw new IllegalArgumentException("a citizen cannot hand items to itself");
        Entity found = context.level().getEntity(UUID.fromString(to));
        if (!(found instanceof Villager recipient) || !recipient.isAlive() || actor.distanceTo(recipient) > MAX_WALK) {
            context.report().accept(Engagement.shortId(context.citizen().uuid) + " cannot find " + Engagement.shortId(to) + " to hand over " + arguments.get("item"));
            return Outcome.FAILURE;
        }
        if (actor.distanceToSqr(recipient) > HAND_REACH_SQR)
            return actor.getNavigation().moveTo(recipient, WALK_SPEED) ? Outcome.RUNNING : Outcome.FAILURE;
        actor.getNavigation().stop();
        int moved = move(actor.getInventory(), recipient.getInventory(), item, count);
        return moved > 0 ? Outcome.SUCCESS : Outcome.FAILURE;
    }

    /** Moves up to {@code count} of {@code item} stack by stack; whatever the target cannot hold stays with the source. */
    static int move(SimpleContainer source, SimpleContainer target, Item item, int count) {
        int moved = 0;
        for (int slot = 0; slot < source.getContainerSize() && moved < count; slot++) {
            ItemStack stack = source.getItem(slot);
            if (!stack.is(item)) continue;
            ItemStack portion = stack.split(Math.min(count - moved, stack.getCount()));
            int offered = portion.getCount();
            ItemStack remainder = target.addItem(portion);
            moved += offered - remainder.getCount();
            if (!remainder.isEmpty()) {
                if (stack.isEmpty()) source.setItem(slot, remainder);
                else stack.grow(remainder.getCount());
                break;
            }
        }
        source.setChanged();
        target.setChanged();
        return moved;
    }
}
