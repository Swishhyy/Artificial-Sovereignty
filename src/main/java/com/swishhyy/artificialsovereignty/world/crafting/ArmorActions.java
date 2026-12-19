package com.swishhyy.artificialsovereignty.world.crafting;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.List;

/** Moves real armor stacks between a citizen's inventory and its head, chest, legs and feet slots. */
public final class ArmorActions {
    private static final List<EquipmentSlot> ARMOR_SLOTS =
        List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    private ArmorActions() {}

    /** Wears one carried armor piece in its own slot; the slot must be empty. */
    public static final WorldAction EQUIP = (context, arguments) -> {
        Item item = RegistryIds.item(arguments.get("item"));
        var actor = context.actor();
        EquipmentSlot slot = actor.getEquipmentSlotForItem(new ItemStack(item));
        if (!ARMOR_SLOTS.contains(slot)) throw new IllegalArgumentException(RegistryIds.of(item) + " is not worn armor");
        if (!actor.canUseSlot(slot) || !actor.getItemBySlot(slot).isEmpty()) return Outcome.FAILURE;
        var inventory = actor.getInventory();
        for (int index = 0; index < inventory.getContainerSize(); index++) {
            if (!inventory.getItem(index).is(item)) continue;
            actor.setItemSlot(slot, inventory.removeItem(index, 1));
            // Worn armor must drop on death like carried items, never vanish with the citizen.
            actor.setGuaranteedDrop(slot);
            return Outcome.SUCCESS;
        }
        return Outcome.FAILURE;
    };

    /** Returns the named slot (head, chest, legs, feet) or every worn piece to the inventory. */
    public static final WorldAction UNEQUIP = (context, arguments) -> {
        List<EquipmentSlot> slots = arguments.containsKey("slot") ? List.of(armorSlot(arguments.get("slot"))) : ARMOR_SLOTS;
        for (EquipmentSlot slot : slots) if (!store(context, slot)) return Outcome.FAILURE;
        return Outcome.SUCCESS;
    };

    private static EquipmentSlot armorSlot(String name) {
        for (EquipmentSlot slot : ARMOR_SLOTS) if (slot.getName().equals(name)) return slot;
        throw new IllegalArgumentException("slot must be head, chest, legs or feet");
    }

    private static boolean store(ActionContext context, EquipmentSlot slot) {
        var actor = context.actor();
        ItemStack worn = actor.getItemBySlot(slot);
        if (worn.isEmpty()) return true;
        ItemStack remainder = actor.getInventory().addItem(worn.copy());
        actor.setItemSlot(slot, remainder);
        return remainder.isEmpty();
    }
}
