package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.Map;

/**
 * "equip_offhand": item=&lt;id&gt; moves one carried item (typically a shield) into the empty off hand;
 * item=none returns the off-hand item to inventory. A held shield is raised in melee automatically.
 */
public final class EquipOffhandAction implements WorldAction {
    private static final String NONE = "none";

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        Villager actor = context.actor();
        String id = arguments.get("item");
        if (id == null) throw new IllegalArgumentException("equip_offhand needs item=<id> or item=none");
        if (NONE.equals(id)) {
            ItemStack held = actor.getOffhandItem();
            if (held.isEmpty()) return Outcome.SUCCESS;
            Engagement.lowerShield(actor);
            ItemStack remainder = actor.getInventory().addItem(held.copy());
            if (!remainder.isEmpty()) {
                context.report().accept(Engagement.shortId(context.citizen().uuid) + " has no room to stow its off-hand item");
                return Outcome.FAILURE;
            }
            actor.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            return Outcome.SUCCESS;
        }
        Item item = GatheringSupport.item(id);
        if (!actor.getOffhandItem().isEmpty()) throw new IllegalArgumentException("the off hand is full; equip_offhand item=none first");
        var inventory = actor.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (!inventory.getItem(slot).is(item)) continue;
            actor.setItemInHand(InteractionHand.OFF_HAND, inventory.removeItem(slot, 1));
            // A held off-hand item must drop on death like carried items, never vanish with the citizen.
            actor.setGuaranteedDrop(EquipmentSlot.OFFHAND);
            return Outcome.SUCCESS;
        }
        context.report().accept(Engagement.shortId(context.citizen().uuid) + " carries no " + id + " for its off hand");
        return Outcome.FAILURE;
    }
}
