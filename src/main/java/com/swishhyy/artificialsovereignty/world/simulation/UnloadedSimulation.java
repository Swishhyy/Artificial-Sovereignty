package com.swishhyy.artificialsovereignty.world.simulation;

import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.simulation.AbstractSimulator;
import com.swishhyy.artificialsovereignty.simulation.ProductionRate;
import com.swishhyy.artificialsovereignty.simulation.Settlement;
import com.swishhyy.artificialsovereignty.simulation.SimulationLedger;
import com.swishhyy.artificialsovereignty.simulation.Transaction;
import com.swishhyy.artificialsovereignty.simulation.UnloadedSimulationSettings;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;

/**
 * Tier 3 of the simulation: measures what each template really produces while loaded, turns unloaded
 * work time into pending estimates, and confirms or rolls them back physically when the citizen loads
 * again. Nothing enters an inventory except during a loaded confirmation. Server thread only.
 */
public final class UnloadedSimulation {
    /** Longest gap between two loaded steps counted as work time (max interval x max throttle x hunger slowdown). */
    static final long MAX_MEASURED_GAP_TICKS = 2400L * 16 * 3;

    private UnloadedSimulation() {}

    private static UnloadedSimulationSettings settings() {
        return UnloadedSimulationSettings.active();
    }

    private static boolean running(CitizenState citizen) {
        return citizen.template != null && !citizen.completed;
    }

    private static int revision(KingdomState state, String template) {
        return state.templateHistory().current(template);
    }

    /** Runs one loaded worker action, recording its real inventory change into the template's measured rate. */
    public static <T> T measure(KingdomState state, CitizenState citizen, Villager actor, String action, Supplier<T> perform) {
        if (!settings().enabled() || citizen.template == null) return perform.get();
        Map<String, Integer> before = carried(actor);
        T result = perform.get();
        Map<String, Integer> delta = new TreeMap<>();
        Map<String, Integer> after = carried(actor);
        Set<String> items = new HashSet<>(before.keySet());
        items.addAll(after.keySet());
        for (String item : items) {
            int change = after.getOrDefault(item, 0) - before.getOrDefault(item, 0);
            if (change != 0) delta.put(item, change);
        }
        if (!delta.isEmpty()) state.simulation().rate(citizen.template, revision(state, citizen.template)).record(action, delta);
        return result;
    }

    /**
     * Before a loaded worker step: counts the time since its previous loaded step as measured work, then
     * confirms or rolls back its pending estimates. Returns true when an estimate was settled, so the caller
     * saves at once: a crash must not reload a delivered estimate as still pending.
     */
    public static boolean loadedStep(KingdomState state, CitizenState citizen, Villager actor, long now, BiConsumer<String, String> events) {
        if (settings().enabled() && running(citizen) && citizen.lastLoadedStepTick > 0)
            state.simulation().rate(citizen.template, revision(state, citizen.template))
                .recordTicks(Math.min(MAX_MEASURED_GAP_TICKS, now - citizen.lastLoadedStepTick));
        citizen.lastLoadedStepTick = now;
        citizen.lastSimulatedTick = now;
        if (state.simulation == null) return false;
        List<Transaction> pending = state.simulation.pendingFor(citizen.uuid);
        for (Transaction transaction : pending) settle(state, citizen, actor, transaction, now, events);
        return !pending.isEmpty();
    }

    /**
     * When an unloaded worker is due. Returns true when abstract simulation is enabled (tier 3). Once an
     * interval has passed, re-estimates the citizen's whole unconfirmed stretch from its template's trusted
     * measured rate; time without a usable rate is never credited later.
     */
    public static boolean unloadedStep(KingdomState state, CitizenState citizen, long now) {
        citizen.lastLoadedStepTick = 0;
        var settings = settings();
        if (!settings.enabled()) return false;
        if (citizen.lastSimulatedTick < 0 || citizen.lastSimulatedTick > now) {
            citizen.lastSimulatedTick = now;
            return true;
        }
        Transaction existing = state.simulation == null ? null : state.simulation.production(citizen.uuid);
        if (now - (existing != null ? existing.toTick : citizen.lastSimulatedTick) < settings.intervalTicks()) return true;
        ProductionRate rate = state.simulation == null || !running(citizen) ? null : state.simulation.rates.get(citizen.template);
        boolean usable = rate != null && rate.trusted() && rate.revision == revision(state, citizen.template)
            && (existing == null || existing.template.equals(citizen.template) && existing.revision == rate.revision);
        if (!usable) {
            if (existing == null) citizen.lastSimulatedTick = now;
            return true;
        }
        long from = existing != null ? existing.fromTick : citizen.lastSimulatedTick;
        String id = existing != null ? existing.id : UUID.randomUUID().toString();
        AbstractSimulator.estimate(rate, citizen.uuid, citizen.template, from, now, settings, id).ifPresent(state.simulation::accrue);
        return true;
    }

    /**
     * Each kingdom pass while the King is loaded: forgets stale rates and departed citizens' estimates,
     * surveys beds and the King's bread, and settles queued offline recruitments through the real recruit path.
     */
    public static void kingLoaded(KingdomState state, Villager king, long day, long tick, BooleanSupplier recruit,
                                  BiConsumer<String, String> events) {
        var settings = settings();
        boolean recruiting = settings.enabled() && settings.offlineRecruitment();
        if (state.simulation == null && !recruiting) return;
        SimulationLedger ledger = state.simulation();
        maintain(state, tick);
        if (recruiting && state.housing().censusDay >= 0)
            ledger.survey(day, state.housing().freeValidBeds, PhysicalInventory.count(king.getInventory(), Items.BREAD));
        for (Transaction transaction : ledger.pending(Transaction.Kind.RECRUITMENT)) {
            boolean recruited = recruiting && recruit.getAsBoolean();
            String note = recruited ? "recruited at return" : recruiting ? "no free valid bed or bread at return" : "offline recruitment disabled";
            ledger.settle(transaction, recruited ? Transaction.State.CONFIRMED : Transaction.State.ROLLED_BACK, note, tick);
            events.accept(recruited ? "offline_recruitment_confirmed" : "offline_recruitment_rolled_back", transaction.describe());
        }
    }

    /** Each kingdom pass while the King is unloaded: may queue one recruitment under the King's standing order. */
    public static void kingUnloaded(KingdomState state, long day, long tick, int recruitmentBread, int populationRoom,
                                    BiConsumer<String, String> events) {
        var settings = settings();
        if (state.simulation == null) return;
        maintain(state, tick);
        if (!settings.enabled() || !settings.offlineRecruitment()) return;
        Transaction queued = state.simulation.queueRecruitment(UUID.randomUUID().toString(), day, tick, recruitmentBread,
            settings.maxCatchUpDays(), populationRoom);
        if (queued != null) events.accept("offline_recruitment_queued", queued.describe());
    }

    private static void maintain(KingdomState state, long tick) {
        Set<String> citizens = new HashSet<>();
        for (CitizenState worker : state.workers) citizens.add(worker.uuid);
        state.simulation.rollBackMissing(citizens, tick);
        state.simulation.retainRates(state.templates.keySet());
    }

    private static void settle(KingdomState state, CitizenState citizen, Villager actor, Transaction transaction, long tick,
                               BiConsumer<String, String> events) {
        SimulationLedger ledger = state.simulation;
        String problem = !settings().enabled() ? "unloaded simulation disabled"
            : !transaction.template.equals(citizen.template) || transaction.revision != revision(state, citizen.template)
                ? "assignment changed before confirmation"
            : !resolvable(transaction) ? "an item no longer exists"
            : missingInfrastructure(state, citizen, actor, transaction);
        if (problem != null) {
            ledger.settle(transaction, Transaction.State.ROLLED_BACK, problem, tick);
            events.accept("estimate_rolled_back", transaction.describe());
            return;
        }
        Map<String, Integer> carried = carried(actor);
        Settlement plan = Settlement.plan(transaction, carried);
        var inventory = actor.getInventory();
        Map<String, Long> delivered = new TreeMap<>();
        for (var entry : plan.deliver().entrySet()) {
            Item item = item(entry.getKey());
            int amount = (int) Math.min(entry.getValue(), PhysicalInventory.capacity(inventory, item));
            if (amount > 0 && PhysicalInventory.put(inventory, item, amount)) delivered.put(entry.getKey(), (long) amount);
        }
        if (delivered.isEmpty()) {
            ledger.settle(transaction, Transaction.State.ROLLED_BACK, plan.empty() ? "inputs not carried" : "no inventory space", tick);
            events.accept("estimate_rolled_back", transaction.describe());
            return;
        }
        Map<String, Long> used = Settlement.inputsFor(transaction, Settlement.deliveredShare(transaction, delivered), carried);
        for (var entry : used.entrySet()) PhysicalInventory.take(inventory, item(entry.getKey()), entry.getValue().intValue());
        ledger.settle(transaction, Transaction.State.CONFIRMED, "delivered " + delivered + (used.isEmpty() ? "" : " used " + used), tick);
        events.accept("estimate_confirmed", transaction.describe());
    }

    private static boolean resolvable(Transaction transaction) {
        return transaction.items.keySet().stream().allMatch(id -> item(id) != null)
            && transaction.costs.keySet().stream().allMatch(id -> item(id) != null);
    }

    /** The bed and the work site the estimate relies on must still exist where the citizen stands. */
    private static String missingInfrastructure(KingdomState state, CitizenState citizen, Villager actor, Transaction transaction) {
        ServerLevel level = (ServerLevel) actor.level();
        if (citizen.bed != null && level.dimension().identifier().toString().equals(citizen.bedDimension)) {
            BlockPos bed = BlockPos.of(Long.parseLong(citizen.bed));
            if (level.hasChunkAt(bed) && !(level.getBlockState(bed).getBlock() instanceof BedBlock)) return "bed gone";
        }
        ProductionRate rate = state.simulation.rates.get(transaction.template);
        List<String> sources = rate == null ? List.of() : List.copyOf(rate.sources);
        return WorkSites.missing(level, actor, sources);
    }

    /** Ordinary stacks the actor carries, by item ID, matching what {@link PhysicalInventory} can take. */
    static Map<String, Integer> carried(Villager actor) {
        Map<String, Integer> counts = new TreeMap<>();
        var inventory = actor.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty() || !ItemStack.isSameItemSameComponents(stack, new ItemStack(stack.getItem()))) continue;
            counts.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum);
        }
        return counts;
    }

    private static Item item(String id) {
        Identifier key = Identifier.tryParse(id);
        if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) return null;
        return BuiltInRegistries.ITEM.getValue(key);
    }
}
