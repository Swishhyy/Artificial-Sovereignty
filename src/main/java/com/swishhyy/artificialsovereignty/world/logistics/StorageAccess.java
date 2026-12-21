package com.swishhyy.artificialsovereignty.world.logistics;

import com.swishhyy.artificialsovereignty.navigation.Point;
import com.swishhyy.artificialsovereignty.world.navigation.RouteFollower;
import java.util.List;
import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.construction.Materials;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.logistics.ItemReservations;
import com.swishhyy.artificialsovereignty.logistics.StorageRegistry;
import com.swishhyy.artificialsovereignty.logistics.StorageRegistry.StorageSite;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.construction.Sites;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import java.util.Map;
import java.util.TreeMap;

/**
 * Walking to, counting and taking from registered storage with real containers. Only loaded chunks
 * are read; a loaded position without a container marks the storage destroyed.
 */
public final class StorageAccess {
    static final double MAX_WALK = 64;
    private static final int SHORT_ID = 8;

    private StorageAccess() {}

    public static StorageRegistry registry(ActionContext context) {
        return context.kingdom().construction().storage();
    }

    public static long day(ActionContext context) {
        return context.server().overworld().getGameTime() / 24000L;
    }

    public static String key(Item item) {
        return Materials.key(BuiltInRegistries.ITEM.getKey(item).toString());
    }

    /** The named site in the actor's dimension; reports and throws when there is none. */
    public static StorageSite site(ActionContext context, String name) {
        StorageSite site = name == null ? null : registry(context).sites.get(name);
        if (site == null) return reject(context, "No registered storage named " + name);
        if (!site.dimension.equals(Sites.dimension(context.level())))
            return reject(context, "Storage " + name + " is in " + site.dimension + ", not this dimension");
        return site;
    }

    private static StorageSite reject(ActionContext context, String reason) {
        context.report().accept(reason);
        throw new IllegalArgumentException(reason);
    }

    public static BlockPos pos(StorageSite site) {
        return new BlockPos(site.x, site.y, site.z);
    }

    /** The container there if its chunk is loaded, without walking or recording anything. */
    public static Container peek(ServerLevel level, StorageSite site) {
        return containerAt(level, pos(site));
    }

    /** True when both positions open the same container: the same block, or the two halves of one double chest. */
    public static boolean sameContainer(ServerLevel level, BlockPos first, BlockPos second) {
        if (first.equals(second)) return true;
        if (!GatheringSupport.loaded(level, first)) return false;
        BlockState state = level.getBlockState(first);
        return state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
            && ChestBlock.getConnectedBlockPos(first, state).equals(second);
    }

    /**
     * The container at a loaded position, or null. A chest joined to a loaded neighbour is the combined 54-slot
     * double chest, as a player opening either half sees it; an unloaded other half leaves just this half.
     */
    public static Container containerAt(ServerLevel level, BlockPos pos) {
        if (!GatheringSupport.loaded(level, pos)) return null;
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock chest && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
            && GatheringSupport.loaded(level, ChestBlock.getConnectedBlockPos(pos, state))) {
            Container combined = ChestBlock.getContainer(chest, state, level, pos, true);
            if (combined != null) return combined;
        }
        return level.getBlockEntity(pos) instanceof Container container ? container : null;
    }

    /** Walks within reach of the storage; travelling first when it is far; FAILURE with a report when it is unreachable, unloaded or not editable. */
    public static Outcome walkTo(ActionContext context, String name, StorageSite site) {
        BlockPos pos = pos(site);
        Point column = new Point(pos.getX(), pos.getZ());
        var citizen = context.citizen();
        if (!GatheringSupport.near(context, pos, MAX_WALK)) {
            // Out of walking range: travel home first. A journey left over from other work is dropped.
            if (citizen.journey != null && !citizen.journey.destination().equals(column)) citizen.journey = null;
            return RouteFollower.follow(context, List.of(column)) == Outcome.FAILURE ? Outcome.FAILURE : Outcome.RUNNING;
        }
        if (citizen.journey != null && citizen.journey.destination().equals(column)) citizen.journey = null;
        if (!GatheringSupport.loaded(context.level(), pos)) {
            context.report().accept("Storage " + name + " is in an unloaded area; it cannot be reached or counted.");
            return Outcome.FAILURE;
        }
        if (!context.mayEdit().test(pos)) {
            context.report().accept("Storage " + name + " is not where your kingdom may work (claim or protection).");
            return Outcome.FAILURE;
        }
        Outcome approach = GatheringSupport.approach(context, pos, GatheringSupport.REACH);
        if (approach == Outcome.FAILURE) context.report().accept("No path to storage " + name + ".");
        return approach;
    }

    /**
     * At the storage: re-counts and returns its container, or marks it destroyed and returns null.
     * Changes since the previous count were not made by citizens (they re-count after each transfer),
     * so they are journaled as storage changes made outside logistics: players, hoppers or theft.
     */
    public static Container open(ActionContext context, String name, StorageSite site) {
        Container container = peek(context.level(), site);
        if (container == null) {
            registry(context).markDestroyed(name, day(context));
            context.report().accept("Storage " + name + " at " + pos(site).toShortString() + " no longer holds a container.");
            return null;
        }
        long previousDay = site.observedDay;
        Map<String, Integer> change = registry(context).observe(name, count(container), freeSlots(container), day(context));
        if (!change.isEmpty()) SovereigntyGame.logEvent(context.server(), context.kingId(), "storage", "Storage " + name
            + " changed outside logistics since day " + previousDay + ": " + StorageRegistry.signed(change));
        return container;
    }

    /** Re-counts after a citizen's own transfer and adds it to the storage's in/out ledger and the recent transfers. */
    /** Ledgers a transfer_items move when the chest at pos is one of the kingdom's registered storages. */
    public static void noteChestTransfer(ActionContext context, BlockPos pos, Item item, int delta) {
        ServerLevel level = context.level();
        String dimension = com.swishhyy.artificialsovereignty.world.construction.Sites.dimension(level);
        for (var entry : registry(context).sites.entrySet()) {
            if (!entry.getValue().dimension.equals(dimension) || !sameContainer(level, pos(entry.getValue()), pos)) continue;
            Container container = containerAt(level, pos);
            if (container != null) recordTransfer(context, entry.getKey(), container, item, delta);
            return;
        }
    }

    static void recordTransfer(ActionContext context, String name, Container container, Item item, int delta) {
        String who = context.citizen() == context.kingdom().kingBehavior ? "King" : "citizen " + context.citizen().uuid.substring(0, SHORT_ID);
        String line = who + (delta > 0 ? " put " + delta + " " + key(item) + " into " : " took " + -delta + " " + key(item) + " from ") + name;
        registry(context).recordTransfer(name, count(container), freeSlots(container), day(context), key(item), delta, line);
    }

    public static int freeSlots(Container container) {
        int free = 0;
        for (int slot = 0; slot < container.getContainerSize(); slot++) if (container.getItem(slot).isEmpty()) free++;
        return free;
    }

    /** Ordinary (component-free) stacks only, the same ones physical transfers can move. */
    public static Map<String, Integer> count(Container container) {
        Map<String, Integer> counts = new TreeMap<>();
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (!stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, new ItemStack(stack.getItem())))
                counts.merge(key(stack.getItem()), stack.getCount(), Integer::sum);
        }
        return counts;
    }

    /**
     * Reserves, walks to the storage and moves between {@code minimum} and {@code maximum} of the item into
     * the actor's inventory. RUNNING while walking; the reservation stops other workers claiming the same items.
     */
    public static Outcome take(ActionContext context, String name, StorageSite site, Item item, int minimum, int maximum) {
        return take(context, name, site, item, minimum, maximum, 1, true);
    }

    /**
     * {@link #take} moving a multiple of {@code unit}; {@code budgeted} applies department budgets to
     * treasury storage (wage collection has its own allowance and passes false).
     */
    static Outcome take(ActionContext context, String name, StorageSite site, Item item, int minimum, int maximum, int unit, boolean budgeted) {
        ItemReservations reservations = registry(context).reservations();
        String key = key(item);
        String holder = context.actor().getStringUUID();
        long tick = context.server().overworld().getGameTime();
        String department = context.kingdom().management == null ? null : context.kingdom().management.departmentOf(context.citizen().uuid);
        boolean limited = budgeted && StorageRegistry.TREASURY.equals(site.category) && context.citizen() != context.kingdom().kingBehavior;
        if (limited) {
            int allowance = context.kingdom().economy().budgetRemaining(department, key, day(context));
            if (allowance < minimum) {
                context.report().accept("Treasury " + name + ": department " + department + " has " + allowance + " " + key
                    + " of budget left today (see the economy section).");
                return Outcome.FAILURE;
            }
            maximum = Math.min(maximum, allowance);
        }
        Container visible = peek(context.level(), site);
        int known = visible != null ? PhysicalInventory.count(visible, item) : site.indexed(key);
        int wanted = Math.min(maximum, known - reservations.reservedByOthers(name, key, holder, tick));
        if (wanted < minimum || !reservations.reserve(name, key, holder, wanted, known, tick)) {
            context.report().accept("Storage " + name + " has fewer than " + minimum + " " + key
                + " not reserved by other workers (last known " + known + ").");
            return Outcome.FAILURE;
        }
        Outcome walk = walkTo(context, name, site);
        if (walk != Outcome.SUCCESS) {
            if (walk == Outcome.FAILURE) reservations.release(holder);
            return walk;
        }
        reservations.release(holder);
        Container source = open(context, name, site);
        if (source == null) return Outcome.FAILURE;
        int free = PhysicalInventory.count(source, item) - reservations.reservedByOthers(name, key, holder, tick);
        int amount = Math.min(wanted, Math.min(free, PhysicalInventory.capacity(context.actor().getInventory(), item)));
        amount -= amount % unit;
        if (amount < minimum) {
            context.report().accept("At storage " + name + ": " + Math.max(0, free) + " " + key
                + " free of other reservations, room to carry " + PhysicalInventory.capacity(context.actor().getInventory(), item) + ".");
            return Outcome.FAILURE;
        }
        if (!PhysicalInventory.transfer(source, context.actor().getInventory(), item, amount)) return Outcome.FAILURE;
        recordTransfer(context, name, source, item, -amount);
        if (limited) context.kingdom().economy().spend(department, key, amount, day(context));
        context.citizen().actionTicks = 0;
        return Outcome.SUCCESS;
    }
}
