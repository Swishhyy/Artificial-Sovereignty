package com.swishhyy.artificialsovereignty.world.players;

import com.swishhyy.artificialsovereignty.entity.Citizen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Sneak-right-clicking a kingdom citizen shows what it carries and wears in a chest-style window. The window holds
 * copies and ignores every click, so nothing can be taken or added through it (no duplication, no theft).
 */
final class InventoryPeek {
    static final int ROWS = 5;
    private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
        EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};

    private InventoryPeek() {}

    static void open(ServerPlayer viewer, Citizen citizen) {
        SimpleContainer copy = new SimpleContainer(ROWS * 9);
        var carried = citizen.getInventory();
        for (int slot = 0; slot < carried.getContainerSize() && slot < 36; slot++) copy.setItem(slot, carried.getItem(slot).copy());
        for (int index = 0; index < WORN.length; index++) copy.setItem(36 + index, citizen.getItemBySlot(WORN[index]).copy());
        viewer.openMenu(new SimpleMenuProvider((id, inventory, player) -> new ReadOnlyMenu(id, inventory, copy),
            Component.literal(citizen.getName().getString() + " (carried | worn and held)")));
    }

    /** A chest menu whose clicks, shift-clicks and drags do nothing. */
    static final class ReadOnlyMenu extends ChestMenu {
        ReadOnlyMenu(int id, net.minecraft.world.entity.player.Inventory inventory, SimpleContainer copy) {
            super(MenuType.GENERIC_9x5, id, inventory, copy, ROWS);
        }

        @Override public void clicked(int slot, int button, ContainerInput input, Player player) {}

        @Override public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }

        @Override public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
            return false;
        }

        @Override public boolean canDragTo(Slot slot) {
            return false;
        }
    }
}
