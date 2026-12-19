package com.swishhyy.artificialsovereignty.world.behavior;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.behavior.WorkReport;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.TemplateLifecycle;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Wraps one primitive step of a citizen: claims its work target and checks its department budget first, then
 * records the real inventory change, navigation failures and budget withdrawals in the template's work report.
 */
public final class ActionStep {
    private static final Set<String> NAVIGATION = Set.of("move_to", "travel");

    private ActionStep() {}

    public static Outcome run(KingdomState kingdom, CitizenState citizen, Villager actor, String action,
                              Map<String, String> arguments, long tick, long day, Supplier<Outcome> perform) {
        String holder = actor.getStringUUID();
        String template = citizen.template;
        WorkTargets.claim(kingdom, citizen, holder, action, arguments, tick);
        String budgetItem = DepartmentBudget.check(kingdom, citizen, holder, actor, action, arguments, day);
        Map<String, Integer> before = carried(actor);
        Outcome outcome = null;
        try {
            outcome = perform.get();
        } finally {
            Map<String, Integer> delta = difference(before, carried(actor));
            if (template != null && !delta.isEmpty()) TemplateLifecycle.report(kingdom, template).recordItems(delta);
            if (budgetItem != null) DepartmentBudget.record(kingdom, holder, budgetItem, delta.getOrDefault(budgetItem, 0), day);
            // A thrown failure leaves outcome null and frees the target too.
            if (outcome != Outcome.RUNNING) WorkTargets.release(kingdom, holder);
        }
        if (outcome == Outcome.FAILURE && NAVIGATION.contains(action) && template != null)
            TemplateLifecycle.report(kingdom, template).recordNavigationFailure();
        return outcome;
    }

    /** Counts of every carried, held and worn item, by full item ID. */
    public static Map<String, Integer> carried(Villager actor) {
        Map<String, Integer> counts = new HashMap<>();
        var inventory = actor.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) add(counts, inventory.getItem(slot));
        for (EquipmentSlot slot : EquipmentSlot.values()) add(counts, actor.getItemBySlot(slot));
        return counts;
    }

    private static void add(Map<String, Integer> counts, ItemStack stack) {
        if (!stack.isEmpty()) counts.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum);
    }

    /** Per-item change from {@code before} to {@code after}; unchanged items are omitted. */
    public static Map<String, Integer> difference(Map<String, Integer> before, Map<String, Integer> after) {
        Map<String, Integer> delta = new HashMap<>();
        after.forEach((item, count) -> delta.merge(item, count, Integer::sum));
        before.forEach((item, count) -> delta.merge(item, -count, Integer::sum));
        delta.values().removeIf(change -> change == 0);
        return delta;
    }

    /** Idle ticks of a citizen whose template finished but stays assigned, counted between scheduler visits. */
    public static void countIdle(KingdomState kingdom, CitizenState citizen, long tick) {
        if (citizen.template == null || !kingdom.templates.containsKey(citizen.template)) return;
        if (citizen.idleCountedAt >= 0 && tick > citizen.idleCountedAt) {
            WorkReport report = TemplateLifecycle.report(kingdom, citizen.template);
            report.recordIdle(tick - citizen.idleCountedAt);
        }
        citizen.idleCountedAt = tick;
    }
}
