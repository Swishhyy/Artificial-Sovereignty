package com.swishhyy.artificialsovereignty.world.behavior;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.behavior.ConditionCatalog;
import com.swishhyy.artificialsovereignty.construction.ConstructionProject;
import com.swishhyy.artificialsovereignty.logistics.StorageRegistry.StorageSite;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import java.util.Map;
import java.util.Set;

/**
 * check_condition cases beyond the original inventory/hunger/bed/health/hostile/block set. Each reads only what
 * the citizen can sense where it stands or what its kingdom's own records say; nothing scans the wider world.
 */
public final class ConditionChecks {
    private static final Set<String> HANDLED = Set.of("time", "weather", "equipped", "storage_has", "project_complete",
        "project_progress", "citizens_nearby", "in_territory", "at_war", "relation", "emergency", "has_task");
    private static final int DEFAULT_NEARBY_RADIUS = 8;

    private ConditionChecks() {}

    public static Set<String> names() {
        return HANDLED;
    }

    public static boolean handles(Map<String, String> condition) {
        return HANDLED.contains(condition.getOrDefault("condition", ConditionCatalog.DEFAULT));
    }

    public static Outcome check(ActionContext context, Map<String, String> condition) {
        return holds(context, condition) ? Outcome.SUCCESS : Outcome.FAILURE;
    }

    private static boolean holds(ActionContext context, Map<String, String> condition) {
        KingdomState kingdom = context.kingdom();
        String self = context.actor().getStringUUID();
        return switch (condition.get("condition")) {
            case "time" -> ConditionCatalog.withinDayWindow(GatheringSupport.number(condition, "from", 0, 0, 23999),
                GatheringSupport.number(condition, "to", 0, 0, 23999), context.level().getOverworldClockTime());
            case "weather" -> weather(context, condition.get("is"));
            case "equipped" -> equipped(context, GatheringSupport.item(condition.get("item")), condition.get("slot"));
            case "storage_has" -> storage(kingdom, condition.get("storage"))
                .indexed(BuiltInRegistries.ITEM.getKey(GatheringSupport.item(condition.get("item"))).toString())
                >= GatheringSupport.number(condition, "count", 1, 1, 100000);
            case "project_complete" -> project(kingdom, condition.get("project")).complete;
            case "project_progress" -> progress(project(kingdom, condition.get("project"))) >= GatheringSupport.number(condition, "at_least", 0, 0, 100);
            case "citizens_nearby" -> citizensNearby(context, GatheringSupport.number(condition, "radius", DEFAULT_NEARBY_RADIUS, 1, 32))
                >= GatheringSupport.number(condition, "count", 1, 1, 64);
            case "in_territory" -> territory(context).equals(condition.get("which"));
            case "at_war" -> {
                var military = kingdom.military;
                String king = condition.get("king");
                yield military != null && (king == null ? !military.wars.isEmpty() : military.wars.containsKey(king));
            }
            case "relation" -> kingdom.government.relationships.getOrDefault("king:" + condition.get("king"), "neutral")
                .equals(condition.get("status"));
            case "emergency" -> kingdom.management != null && kingdom.management.emergencyFor(self);
            case "has_task" -> kingdom.management != null && kingdom.management.heldBy(self) != null;
            default -> throw new IllegalArgumentException("condition " + condition.get("condition") + " is not handled here");
        };
    }

    private static boolean weather(ActionContext context, String expected) {
        var level = context.level();
        String actual = level.isThundering() ? "thunder" : level.isRaining() ? "rain" : "clear";
        if (expected == null) throw new IllegalArgumentException("condition weather needs is=clear, rain or thunder");
        return actual.equals(expected);
    }

    private static boolean equipped(ActionContext context, Item item, String slot) {
        if (slot != null) return context.actor().getItemBySlot(slot(slot)).is(item);
        for (EquipmentSlot each : EquipmentSlot.values()) if (context.actor().getItemBySlot(each).is(item)) return true;
        return false;
    }

    private static EquipmentSlot slot(String name) {
        return switch (name) {
            case "mainhand" -> EquipmentSlot.MAINHAND;
            case "offhand" -> EquipmentSlot.OFFHAND;
            case "head" -> EquipmentSlot.HEAD;
            case "chest" -> EquipmentSlot.CHEST;
            case "legs" -> EquipmentSlot.LEGS;
            case "feet" -> EquipmentSlot.FEET;
            default -> throw new IllegalArgumentException("condition equipped slot must be mainhand, offhand, head, chest, legs or feet, got '" + name + "'");
        };
    }

    /** Last counted contents (inventory_storage and haul recount it); the condition never reads the chest remotely. */
    private static StorageSite storage(KingdomState kingdom, String name) {
        StorageSite site = kingdom.construction == null || name == null ? null : kingdom.construction.storage().sites.get(name);
        if (site == null) throw new IllegalArgumentException("condition storage_has: no registered storage named '" + name
            + "'; register it with the storage decision field");
        return site;
    }

    private static ConstructionProject project(KingdomState kingdom, String id) {
        ConstructionProject project = kingdom.construction == null || id == null ? null : kingdom.construction.projects.get(id);
        if (project == null) throw new IllegalArgumentException("condition project: no project named '" + id + "'; create it with the projects decision field");
        return project;
    }

    /** Percent placed at the last survey; 0 before the first survey. */
    private static int progress(ConstructionProject project) {
        return project.surveyedDay < 0 || project.total() == 0 ? 0 : project.placed * 100 / project.total();
    }

    private static long citizensNearby(ActionContext context, int radius) {
        KingdomState kingdom = context.kingdom();
        Villager actor = context.actor();
        return context.level().getEntitiesOfClass(Villager.class, actor.getBoundingBox().inflate(radius),
            other -> other != actor && other.isAlive() && (other.getStringUUID().equals(kingdom.kingUuid)
                || kingdom.workers.stream().anyMatch(worker -> other.getStringUUID().equals(worker.uuid)))).size();
    }

    private static String territory(ActionContext context) {
        String owner = SovereigntyGame.claimOwnerAt(context.level(), context.actor().blockPosition());
        return owner == null ? "none" : owner.equals(context.kingId()) ? "own" : "foreign";
    }
}
