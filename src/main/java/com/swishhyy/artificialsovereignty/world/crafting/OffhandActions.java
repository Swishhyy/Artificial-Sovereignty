package com.swishhyy.artificialsovereignty.world.crafting;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import java.util.List;

/** Off-hand equipment (shields, torches, totems) and raising a carried shield to block attacks. */
public final class OffhandActions {
    private static final int DEFAULT_GUARD_STEPS = 20;
    private static final int MAX_GUARD_STEPS = 120;

    private OffhandActions() {}

    /** Moves one carried item into the empty off hand. */
    public static final WorldAction EQUIP = (context, arguments) -> {
        var item = RegistryIds.item(Arguments.required(arguments, "item", "carried item ID"));
        var actor = context.actor();
        if (!actor.getOffhandItem().isEmpty()) return Outcome.FAILURE;
        var inventory = actor.getInventory();
        int slot = CarriedStacks.find(inventory, item);
        if (slot < 0) return Outcome.FAILURE;
        actor.setItemSlot(EquipmentSlot.OFFHAND, inventory.removeItem(slot, 1));
        // Held items must drop on death like carried items, never vanish with the citizen.
        actor.setGuaranteedDrop(EquipmentSlot.OFFHAND);
        return Outcome.SUCCESS;
    };

    /** Returns the off-hand item to the inventory. */
    public static final WorldAction UNEQUIP = (context, arguments) -> {
        var actor = context.actor();
        ItemStack held = actor.getOffhandItem();
        if (held.isEmpty()) return Outcome.SUCCESS;
        actor.stopUsingItem();
        if (!CarriedStacks.exchange(actor.getInventory(), List.of(), List.of(held))) return Outcome.FAILURE;
        actor.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        return Outcome.SUCCESS;
    };

    /** Holds the off-hand shield up for the given behavior steps (below the 130-step action limit); vanilla blocking then applies to incoming attacks. */
    public static final WorldAction RAISE_SHIELD = (context, arguments) -> {
        int steps = Arguments.integer(arguments, "steps", DEFAULT_GUARD_STEPS, 1, MAX_GUARD_STEPS);
        var actor = context.actor();
        if (!actor.getOffhandItem().has(DataComponents.BLOCKS_ATTACKS)) {
            context.report().accept("raise_shield needs a shield in the off hand (equip_offhand).");
            return Outcome.FAILURE;
        }
        if (context.actionTicks() >= steps) {
            actor.stopUsingItem();
            return Outcome.SUCCESS;
        }
        if (!actor.isUsingItem()) actor.startUsingItem(InteractionHand.OFF_HAND);
        return Outcome.RUNNING;
    };
}
