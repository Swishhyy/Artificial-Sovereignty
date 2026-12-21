package com.swishhyy.artificialsovereignty.behavior;

import com.swishhyy.artificialsovereignty.behavior.ArgumentRule.IdKind;
import java.util.HashMap;
import java.util.Map;

/**
 * Publish-time argument rules for primitives, so a malformed state is rejected with a corrected example
 * instead of failing silently at runtime. A primitive without a rule here accepts any text arguments.
 */
public final class PrimitiveArguments {
    private static final Map<String, ArgumentRule> RULES = new HashMap<>();
    private static final String XYZ = "x,y,z";

    static {
        add("find_block", rule().require("block").id("block", IdKind.BLOCK).range("radius", 1, 16).choice("mature", "true", "false")
            .example("{\"block\":\"oak_log\",\"radius\":\"12\"}"));
        add("move_to", rule().together(XYZ).example("{\"target\":\"king\"} or {\"x\":\"10\",\"y\":\"64\",\"z\":\"-3\"}"));
        add("furnace", rule().require("item").require("operation").id("item", IdKind.ITEM).choice("operation", "input", "fuel", "collect").together(XYZ)
            .example("{\"operation\":\"input\",\"item\":\"raw_iron\"}"));
        add("harvest", rule().together(XYZ).example("{} after find_block mature=true, or {\"x\":\"1\",\"y\":\"64\",\"z\":\"2\"}"));
        add("trade", rule().require("king").require("offer").example("{\"king\":\"king_2\",\"offer\":\"lunch\"}"));
        add("mine_block", rule().id("block", IdKind.BLOCK).together(XYZ).example("{\"block\":\"stone\"} after find_block"));
        add("collect_items", rule().id("item", IdKind.ITEM).example("{\"item\":\"oak_log\"}"));
        add("place_block", rule().require("item").id("item", IdKind.ITEM).choice("facing", "north", "south", "east", "west").together(XYZ)
            .example("{\"item\":\"oak_planks\",\"x\":\"10\",\"y\":\"64\",\"z\":\"-3\"}"));
        add("craft", rule().require("item|grid").id("item", IdKind.ITEM).id("expected", IdKind.ITEM).choice("size", "2", "3")
            .example("{\"item\":\"crafting_table\"} or {\"grid\":\"oak_planks,oak_planks,oak_planks,oak_planks\",\"size\":\"2\"}"));
        add("stonecut", rule().require("item").require("output").id("item", IdKind.ITEM).id("output", IdKind.ITEM)
            .example("{\"item\":\"stone\",\"output\":\"stone_bricks\"}"));
        add("smith", rule().require("base").require("template").require("addition").id("base", IdKind.ITEM)
            .id("template", IdKind.ITEM).id("addition", IdKind.ITEM)
            .example("{\"base\":\"diamond_sword\",\"template\":\"netherite_upgrade_smithing_template\",\"addition\":\"netherite_ingot\"}"));
        add("equip_armor", rule().require("item").id("item", IdKind.ITEM).example("{\"item\":\"iron_chestplate\"}"));
        add("unequip_armor", rule().choice("slot", "head", "chest", "legs", "feet").example("{\"slot\":\"head\"}"));
        add("interact", rule().require("operation").together(XYZ).example("{\"operation\":\"till\"} after find_block"));
        add("transfer_items", rule().require("item").id("item", IdKind.ITEM).range("count", 1, 64).together(XYZ).example("{\"target\":\"chest\",\"direction\":\"give\",\"item\":\"wheat\",\"count\":\"16\"}"));
        add("equip", rule().require("item").id("item", IdKind.ITEM).example("{\"item\":\"iron_pickaxe\"}"));
        add("build", rule().require("blueprint").choice("rotation", "0", "90", "180", "270").choice("mirror", "none", "x", "z").together(XYZ)
            .example("{\"blueprint\":\"hut\",\"x\":\"10\",\"y\":\"64\",\"z\":\"-3\",\"rotation\":\"90\"}"));
        add("check_condition", rule().example("{\"condition\":\"inventory\",\"item\":\"bread\",\"count\":\"2\"}"));
        add("delegate", rule().require("citizen").require("template")
            .example("{\"citizen\":\"<citizen UUID>\",\"template\":\"farmer\"}"));
        add("send_message", rule().require("text").example("{\"text\":\"Need wood\"}"));
        add("wait", rule().range("ticks", 20, 2400).example("{\"ticks\":\"100\"}"));
        add("set_var", rule().require("name").require("value|add").range("add", -Blackboard.MAX_ADD, Blackboard.MAX_ADD)
            .choice("scope", "self", "department", "kingdom").example("{\"name\":\"loads\",\"add\":\"1\"} or {\"name\":\"site\",\"value\":\"north\",\"scope\":\"kingdom\"}"));
        add("travel", rule().require("x|place|nearest|route|places").together("x,z").example("{\"x\":\"200\",\"z\":\"-40\"} or {\"place\":\"granary\"}"));
        add("explore", rule().range("distance", 16, 256).example("{\"direction\":\"north\",\"distance\":\"64\"}"));
        add("retreat", rule().range("radius", 4, 32).example("{\"radius\":\"16\"}"));
        add("fell_tree", rule().range("radius", 1, 16).choice("replant", "true", "false").together(XYZ).example("{\"replant\":\"true\"}"));
        add("plant_sapling", rule().require("item").id("item", IdKind.ITEM).together(XYZ).example("{\"item\":\"oak_sapling\"}"));
        add("select_tool", rule().id("block", IdKind.BLOCK).together(XYZ).example("{\"block\":\"stone\"}"));
        add("harvest_plant", rule().together(XYZ).example("{} after find_block"));
        add("breed", rule().require("species").id("species", IdKind.ENTITY).range("radius", 1, 16).example("{\"species\":\"cow\",\"radius\":\"8\"}"));
        add("shear", rule().range("radius", 1, 16).example("{\"radius\":\"8\"}"));
        add("milk", rule().range("radius", 1, 16).example("{\"radius\":\"8\"}"));
        add("finish_task", rule().require("outcome").choice("outcome", "done", "failed").example("{\"outcome\":\"done\",\"note\":\"stocked\"}"));
        add("shoot", rule().range("range", 4, 24).example("{\"range\":\"16\"}"));
        add("guard", rule().range("radius", 4, 24).range("watch", 10, 120).together(XYZ).example("{\"radius\":\"12\",\"watch\":\"60\"}"));
        add("patrol", rule().require("route|places").range("radius", 4, 16).example("{\"places\":\"gate,well\"}"));
        add("follow_leader", rule().range("distance", 2, 8).example("{\"distance\":\"3\"}"));
        add("manage_department", rule()
            .choice("operation", "round", "distribute", "request_assistance", "respond_emergency", "stand_down")
            .example("{} for the routine round, or {\"operation\":\"request_assistance\",\"note\":\"need 2 miners\"}"));
        add("build_project", rule().require("project").example("{\"project\":\"wall\"}"));
        add("repair_project", rule().require("project").example("{\"project\":\"wall\"}"));
        add("haul", rule().require("from").require("to").require("item").id("item", IdKind.ITEM).range("count", 1, 64)
            .example("{\"from\":\"mine_chest\",\"to\":\"project:wall\",\"item\":\"cobblestone\",\"count\":\"32\"}"));
        add("hunt_player", rule().require("player").example("{\"player\":\"Steve\"}"));
        add("harm_pet", rule().require("player").range("radius", 1, 16).example("{\"player\":\"Steve\",\"radius\":\"16\"}"));
        add("entomb", rule().require("player").require("item").id("item", IdKind.ITEM).example("{\"player\":\"Steve\",\"item\":\"obsidian\"}"));
        add("seize_from_container", rule().require("player").id("item", IdKind.ITEM).range("count", 1, 64).together(XYZ)
            .example("{\"player\":\"Steve\",\"x\":\"10\",\"y\":\"64\",\"z\":\"-3\",\"item\":\"diamond\"}"));
        add("fetch", rule().require("storage").require("item").id("item", IdKind.ITEM).range("count", 1, 64)
            .example("{\"storage\":\"stores\",\"item\":\"stone_pickaxe\"}"));
        add("store", rule().require("storage").id("item", IdKind.ITEM)
            .example("{\"storage\":\"granary\",\"keep\":\"wheat_seeds,bread\"}"));
        add("inventory_storage", rule().require("name").example("{\"name\":\"granary\"}"));
        add("light_portal", rule().together(XYZ).example("{} after find_block obsidian"));
        add("use_portal", rule().range("radius", 1, 16).together(XYZ).example("{\"radius\":\"8\"}"));
        add("call", rule().require("template").example("{\"template\":\"restock\",\"item\":\"bread\"} (other keys fill its parameters)"));
    }

    private PrimitiveArguments() {}

    private static ArgumentRule rule() {
        return new ArgumentRule();
    }

    private static void add(String primitive, ArgumentRule rule) {
        if (RULES.put(primitive, rule) != null) throw new IllegalStateException("Duplicate argument rule " + primitive);
    }

    /** Registry ID keys of a primitive's literal arguments, for world-side existence checks. */
    public static Map<String, IdKind> ids(String primitive) {
        ArgumentRule rule = RULES.get(primitive);
        return rule == null ? Map.of() : rule.ids();
    }

    /** The publish-time rule of a primitive, or null when it accepts any text arguments. */
    public static ArgumentRule rule(String primitive) {
        return RULES.get(primitive);
    }

    static void check(String where, String primitive, Map<String, String> arguments) {
        if ("check_condition".equals(primitive)) {
            ConditionCatalog.check(where, arguments == null ? Map.of() : arguments);
            return;
        }
        ArgumentRule rule = RULES.get(primitive);
        if (rule != null) rule.check(where, primitive, arguments);
    }
}
