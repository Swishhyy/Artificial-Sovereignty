package com.swishhyy.artificialsovereignty.world.players;

import com.swishhyy.artificialsovereignty.entity.Citizen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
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
 * Sneak-right-clicking a kingdom citizen or King opens its carried inventory (slots 0-35) and worn/held gear
 * (slots 36-41: head, chest, legs, feet, mainhand, offhand) in a chest-style window. When editable, the window is
 * backed directly by the citizen's live inventory and equipment slots so items move with no copying or duplication;
 * otherwise it shows read-only copies.
 */
final class InventoryPeek {
    static final int ROWS = 5;
    static final int SIZE = ROWS * 9;
    static final int INVENTORY_SLOTS = 36;
    private static final double MAX_DISTANCE_SQ = 64.0;
    private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
        EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
    private static final int GEAR_START = INVENTORY_SLOTS;
    private static final int ARMOR_END = GEAR_START + 4;
    private static final int GEAR_END = GEAR_START + WORN.length;

    private InventoryPeek() {}

    static void open(ServerPlayer viewer, Citizen citizen) {
        open(viewer, citizen, true);
    }

    static void open(ServerPlayer viewer, Citizen citizen, boolean editable) {
        if (!editable) {
            SimpleContainer copy = new SimpleContainer(SIZE);
            var carried = citizen.getInventory();
            for (int slot = 0; slot < carried.getContainerSize() && slot < INVENTORY_SLOTS; slot++) copy.setItem(slot, carried.getItem(slot).copy());
            for (int index = 0; index < WORN.length; index++) copy.setItem(GEAR_START + index, citizen.getItemBySlot(WORN[index]).copy());
            viewer.openMenu(new SimpleMenuProvider((id, inventory, player) -> new ReadOnlyMenu(id, inventory, copy),
                Component.literal(citizen.getName().getString() + " (carried | worn and held)")));
            return;
        }
        CitizenContainer live = new CitizenContainer(citizen);
        viewer.openMenu(new SimpleMenuProvider((id, inventory, player) -> new CitizenInventoryMenu(id, inventory, live),
            Component.literal(citizen.getName().getString() + " (inventory | gear)")));
    }

    /** Live view over a citizen's real 36-slot inventory and 6 equipment slots (slots 42-44 stay empty and locked). */
    static final class CitizenContainer implements Container {
        private final Citizen citizen;

        CitizenContainer(Citizen citizen) {
            this.citizen = citizen;
        }

        @Override public int getContainerSize() {
            return SIZE;
        }

        @Override public boolean isEmpty() {
            if (!citizen.getInventory().isEmpty()) return false;
            for (EquipmentSlot slot : WORN) if (!citizen.getItemBySlot(slot).isEmpty()) return false;
            return true;
        }

        @Override public ItemStack getItem(int slot) {
            if (slot >= 0 && slot < INVENTORY_SLOTS) return citizen.getInventory().getItem(slot);
            if (slot >= GEAR_START && slot < GEAR_END) return citizen.getItemBySlot(WORN[slot - GEAR_START]);
            return ItemStack.EMPTY;
        }

        @Override public ItemStack removeItem(int slot, int amount) {
            if (slot >= 0 && slot < INVENTORY_SLOTS) return citizen.getInventory().removeItem(slot, amount);
            if (slot >= GEAR_START && slot < GEAR_END) {
                EquipmentSlot eq = WORN[slot - GEAR_START];
                ItemStack current = citizen.getItemBySlot(eq);
                if (current.isEmpty() || amount <= 0) return ItemStack.EMPTY;
                ItemStack split = current.split(amount);
                citizen.setItemSlot(eq, current);
                setChanged();
                return split;
            }
            return ItemStack.EMPTY;
        }

        @Override public ItemStack removeItemNoUpdate(int slot) {
            if (slot >= 0 && slot < INVENTORY_SLOTS) return citizen.getInventory().removeItemNoUpdate(slot);
            if (slot >= GEAR_START && slot < GEAR_END) {
                EquipmentSlot eq = WORN[slot - GEAR_START];
                ItemStack current = citizen.getItemBySlot(eq);
                citizen.setItemSlot(eq, ItemStack.EMPTY);
                return current;
            }
            return ItemStack.EMPTY;
        }

        @Override public void setItem(int slot, ItemStack stack) {
            if (slot >= 0 && slot < INVENTORY_SLOTS) {
                citizen.getInventory().setItem(slot, stack);
                return;
            }
            if (slot >= GEAR_START && slot < GEAR_END) {
                EquipmentSlot eq = WORN[slot - GEAR_START];
                citizen.setItemSlot(eq, stack);
                if (!stack.isEmpty()) citizen.setGuaranteedDrop(eq);
                setChanged();
            }
        }

        @Override public boolean canPlaceItem(int slot, ItemStack stack) {
            if (slot >= 0 && slot < INVENTORY_SLOTS) return true;
            if (slot >= GEAR_START && slot < ARMOR_END) {
                EquipmentSlot eq = WORN[slot - GEAR_START];
                return !stack.isEmpty() && citizen.canUseSlot(eq) && citizen.getEquipmentSlotForItem(stack) == eq;
            }
            return slot >= ARMOR_END && slot < GEAR_END;
        }

        @Override public void setChanged() {
            citizen.getInventory().setChanged();
        }

        @Override public boolean stillValid(Player player) {
            return citizen.isAlive() && !citizen.isRemoved() && player.level() == citizen.level()
                && player.distanceToSqr(citizen) <= MAX_DISTANCE_SQ;
        }

        @Override public void clearContent() {}
    }

    /** Live chest menu enforcing armor slot types and locking the 3 unused tail slots. */
    static final class CitizenInventoryMenu extends ChestMenu {
        CitizenInventoryMenu(int id, net.minecraft.world.entity.player.Inventory playerInventory, CitizenContainer container) {
            super(MenuType.GENERIC_9x5, id, playerInventory, container, ROWS);
            for (int index = GEAR_START; index < ARMOR_END; index++) {
                final int slotIndex = index;
                Slot existing = this.slots.get(index);
                Slot replacement = new Slot(container, index, existing.x, existing.y, existing.getSection()) {
                    @Override public boolean mayPlace(ItemStack stack) {
                        return container.canPlaceItem(slotIndex, stack);
                    }

                    @Override public int getMaxStackSize() {
                        return 1;
                    }
                };
                replacement.index = existing.index;
                this.slots.set(index, replacement);
            }
            for (int index = GEAR_END; index < SIZE; index++) {
                Slot existing = this.slots.get(index);
                Slot replacement = new Slot(container, index, existing.x, existing.y, existing.getSection()) {
                    @Override public boolean mayPlace(ItemStack stack) {
                        return false;
                    }

                    @Override public boolean mayPickup(Player player) {
                        return false;
                    }

                    @Override public boolean allowModification(Player player) {
                        return false;
                    }

                    @Override public boolean isHighlightable() {
                        return false;
                    }
                };
                replacement.index = existing.index;
                this.slots.set(index, replacement);
            }
        }

        @Override public ItemStack quickMoveStack(Player player, int index) {
            if (index >= GEAR_END && index < SIZE) return ItemStack.EMPTY;
            Slot slot = this.slots.get(index);
            if (!slot.hasItem()) return ItemStack.EMPTY;
            ItemStack stack = slot.getItem();
            ItemStack original = stack.copy();
            if (index < GEAR_END) {
                if (!this.moveItemStackTo(stack, SIZE, this.slots.size(), true)) return ItemStack.EMPTY;
            } else {
                boolean moved = false;
                for (int armor = GEAR_START; armor < ARMOR_END; armor++) {
                    if (this.slots.get(armor).mayPlace(stack) && !this.slots.get(armor).hasItem()) {
                        moved = this.moveItemStackTo(stack, GEAR_START, ARMOR_END, false);
                        break;
                    }
                }
                if (!moved && !this.moveItemStackTo(stack, 0, INVENTORY_SLOTS, false)) return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
            else slot.setChanged();
            return original;
        }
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
