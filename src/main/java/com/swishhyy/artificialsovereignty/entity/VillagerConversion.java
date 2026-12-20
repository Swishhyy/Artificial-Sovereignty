package com.swishhyy.artificialsovereignty.entity;

import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Worlds saved before Kings and citizens had their own mob hold them as vanilla villagers tagged by the mod.
 * Each such villager is replaced by a {@link Citizen} with the same UUID, position, name, tags, health,
 * inventory and equipment the first time it loads, so kingdom state keeps pointing at the same person.
 * Conversion waits until the end of the tick: entities are not added while chunks are loading them.
 */
public final class VillagerConversion {
    private static final List<String> MANAGED_TAGS = List.of("artificial_sovereignty_king", "artificial_sovereignty_worker");
    private static final List<Pending> PENDING = new ArrayList<>();

    private record Pending(ResourceKey<Level> dimension, UUID uuid) {}

    private VillagerConversion() {}

    public static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof Villager villager && isManaged(villager)) PENDING.add(new Pending(level.dimension(), villager.getUUID()));
        });
        ServerTickEvents.END_SERVER_TICK.register(VillagerConversion::convertPending);
    }

    static boolean isManaged(Villager villager) {
        return villager.entityTags().stream().anyMatch(MANAGED_TAGS::contains);
    }

    private static void convertPending(MinecraftServer server) {
        if (PENDING.isEmpty()) return;
        List<Pending> due = new ArrayList<>(PENDING);
        PENDING.clear();
        for (Pending pending : due) {
            ServerLevel level = server.getLevel(pending.dimension());
            if (level != null && level.getEntity(pending.uuid()) instanceof Villager villager && villager.isAlive()) convert(level, villager);
        }
    }

    private static void convert(ServerLevel level, Villager villager) {
        Citizen citizen = ModEntities.CITIZEN.create(level, EntitySpawnReason.CONVERSION);
        if (citizen == null) return;
        if (villager.isSleeping()) villager.stopSleeping();
        citizen.snapTo(villager.getX(), villager.getY(), villager.getZ(), villager.getYRot(), villager.getXRot());
        for (String tag : villager.entityTags()) citizen.addTag(tag);
        citizen.setCustomName(villager.getCustomName());
        citizen.setCustomNameVisible(villager.isCustomNameVisible());
        citizen.setPersistenceRequired();
        citizen.setHealth(Math.min(villager.getHealth(), citizen.getMaxHealth()));
        // Move, not copy: the villager's stacks are emptied as the citizen receives them.
        for (int slot = 0; slot < villager.getInventory().getContainerSize(); slot++)
            citizen.getInventory().setItem(slot, villager.getInventory().removeItemNoUpdate(slot));
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack worn = villager.getItemBySlot(slot);
            if (worn.isEmpty()) continue;
            citizen.setItemSlot(slot, worn);
            villager.setItemSlot(slot, ItemStack.EMPTY);
        }
        UUID uuid = villager.getUUID();
        villager.discard();
        citizen.setUUID(uuid);
        if (level.addFreshEntity(citizen)) {
            ArtificialSovereignty.LOGGER.info("Converted kingdom villager {} to a citizen", uuid);
            return;
        }
        // Never lose the belongings: they fall where the villager stood.
        ArtificialSovereignty.LOGGER.error("Could not convert villager {} to a citizen at {}; its items were dropped there", uuid, citizen.blockPosition());
        net.minecraft.world.Containers.dropContents(level, citizen.blockPosition(), citizen.getInventory());
        for (EquipmentSlot slot : EquipmentSlot.values())
            if (!citizen.getItemBySlot(slot).isEmpty()) net.minecraft.world.level.block.Block.popResource(level, citizen.blockPosition(), citizen.getItemBySlot(slot));
    }
}
