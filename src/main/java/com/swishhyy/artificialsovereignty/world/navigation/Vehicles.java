package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.boat.AbstractChestBoat;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import net.minecraft.world.item.Item;
import java.util.Comparator;
import java.util.Locale;
import java.util.UUID;

/**
 * Rideable vehicles a citizen may use: plain boats and rafts, rideable minecarts, and tamed, saddled
 * horses. A vehicle is usable when nobody rides it and it stands where the kingdom may edit, or the
 * citizen placed it itself. Boat and minecart items and entities share registry IDs, which is how a
 * carried item is placed and a placed vehicle picked up again.
 */
final class Vehicles {
    enum Kind { BOAT, MINECART, HORSE }

    private Vehicles() {}

    static void requireAllowed() {
        if (!NavigationSettings.active().allowVehicles())
            throw new IllegalArgumentException("vehicles are disabled on this server (navigation.json)");
    }

    static Kind kind(String name) {
        try {
            return Kind.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException unknown) {
            throw new IllegalArgumentException("vehicle must be boat, minecart or horse");
        }
    }

    static Kind kindOf(Entity entity) {
        if (entity instanceof AbstractBoat && !(entity instanceof AbstractChestBoat)) return Kind.BOAT;
        if (entity instanceof Minecart) return Kind.MINECART;
        if (entity instanceof AbstractHorse horse && horse.isTamed() && horse.isSaddled() && !horse.isBaby()) return Kind.HORSE;
        return null;
    }

    /** Nearest usable vehicle of the kind within radius, or null. */
    static Entity nearest(ActionContext context, Kind kind, int radius) {
        var actor = context.actor();
        return context.level().getEntities(actor, actor.getBoundingBox().inflate(radius),
                e -> e.isAlive() && kindOf(e) == kind && usable(context, e) && actor.distanceTo(e) <= radius)
            .stream().min(Comparator.comparingDouble(actor::distanceToSqr)).orElse(null);
    }

    static boolean usable(ActionContext context, Entity vehicle) {
        return !vehicle.isVehicle() && !vehicle.isPassenger()
            && (ownPlaced(context, vehicle) || context.mayEdit().test(vehicle.blockPosition()));
    }

    static boolean ownPlaced(ActionContext context, Entity vehicle) {
        return vehicle.getUUID().toString().equals(NavigationRecord.of(context.citizen()).placedVehicle);
    }

    /** A new, not yet added vehicle entity for a carried boat or minecart item at the position, or why not. */
    static Entity create(ActionContext context, Item item, BlockPos pos) {
        var level = context.level();
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(BuiltInRegistries.ITEM.getKey(item));
        Entity vehicle = type == null ? null : type.create(level, EntitySpawnReason.SPAWN_ITEM_USE);
        Kind kind = vehicle == null ? null : kindOf(vehicle);
        if (kind == null || kind == Kind.HORSE) throw new IllegalArgumentException("item must be a boat, raft or minecart item");
        if (kind == Kind.BOAT && !(level.getFluidState(pos).is(FluidTags.WATER) && level.getBlockState(pos.above()).isAir()))
            throw new IllegalArgumentException("a boat goes on a water surface block with air above");
        if (kind == Kind.MINECART && !level.getBlockState(pos).is(BlockTags.RAILS))
            throw new IllegalArgumentException("a minecart goes on a rail");
        vehicle.setPos(pos.getX() + .5, kind == Kind.BOAT ? pos.getY() + 1 : pos.getY(), pos.getZ() + .5);
        vehicle.setYRot(context.actor().getYRot());
        return vehicle;
    }

    /** The item a placed boat or minecart turns back into when picked up. */
    static Item itemOf(Entity vehicle) {
        return BuiltInRegistries.ITEM.getValue(BuiltInRegistries.ENTITY_TYPE.getKey(vehicle.getType()));
    }

    static Entity loaded(ActionContext context, String uuid) {
        return uuid == null ? null : context.level().getEntity(UUID.fromString(uuid));
    }
}
