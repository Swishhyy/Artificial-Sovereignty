package com.swishhyy.artificialsovereignty.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.Vec3;

/**
 * What a managed villager leaves behind when it dies or is removed from the world. Vanilla villagers
 * never drop their 8-slot inventory and drop held items only on a random roll, which would delete the
 * kingdom's real goods. Every stack is taken out of the entity before it is spawned, so nothing is duplicated;
 * equipment with Curse of Vanishing (PREVENT_EQUIPMENT_DROP) vanishes as it does in vanilla.
 */
final class CitizenRemains {
    private final ServerLevel level;
    private final Vec3 position;
    private final List<ItemStack> stacks;

    private CitizenRemains(ServerLevel level, Vec3 position, List<ItemStack> stacks) {
        this.level = level;
        this.position = position;
        this.stacks = stacks;
    }

    /** Empties the villager's inventory and remaining equipment into a list held by the returned remains. */
    static CitizenRemains takeFrom(ServerLevel level, Villager villager) {
        List<ItemStack> stacks = new ArrayList<>(villager.getInventory().removeAllItems());
        for (EquipmentSlot slot : EquipmentSlot.VALUES) {
            ItemStack worn = villager.getItemBySlot(slot);
            if (worn.isEmpty() || EnchantmentHelper.has(worn, EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP)) continue;
            villager.setItemSlot(slot, ItemStack.EMPTY);
            stacks.add(worn);
        }
        return new CitizenRemains(level, villager.position(), stacks);
    }

    /** Spawns the taken stacks as item entities where the villager was. */
    void drop() {
        for (ItemStack stack : stacks)
            net.minecraft.world.Containers.dropItemStack(level, position.x, position.y, position.z, stack);
    }
}
