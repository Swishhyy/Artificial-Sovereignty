package com.swishhyy.artificialsovereignty.behavior;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * The single list of behavior primitives a King may use, with the reference text the King reads.
 * Validation and the prompt both derive from this list so they cannot drift apart.
 * Deliberately free of Minecraft classes so it stays unit-testable.
 */
public final class PrimitiveCatalog {
    private static final Map<String, String> PRIMITIVES = new LinkedHashMap<>();

    static {
        add("observe", "scan nearby blocks and inventory, report facts.");
        add("find_block", "block ID, radius 1–16, optional mature=true for crops; remembers position.");
        add("move_to", "target king, nearest_player, bed, block (remembered), king:other_king_id for messengers; or x,y,z.\n"
            + "  hostile:PlayerName pursues a permitted hostile player within 64 blocks, rechecking permission on each step.");
        add("furnace", "remembered furnace, smoker or blast furnace (or x,y,z), item ID and operation input, fuel or collect.\n"
            + "  Each step moves one item. Collect waits for the named output. Vanilla furnace time applies.");
        add("harvest", "remembered position or x,y,z. Harvest mature wheat, carrots, potatoes or beets,\n"
            + "  reserve one seed to replant and carry the drops. Overflow falls at the crop.");
        add("trade", "king and offer IDs. Approach the other King first and carry payment.\n"
            + "  Publish or replace all standing offers using \"offers\":{\"sale\":{\"give\":\"bread\",\"quantity\":1,\"receive\":\"wheat\",\"price\":3}}.\n"
            + "  Use {} to withdraw. Both participants must have real goods and space.");
        add("mine_block", "remembered block or x,y,z; optional block ID verification. Appropriate equipped tool required for hard blocks; produces actual drops.");
        add("collect_items", "optional item ID, picks up nearby dropped items physically.");
        add("place_block", "item ID and remembered block or x,y,z; requires physical block item and valid placement.\n"
            + "  Doors and beds use two blocks. place_block supports facing north/south/east/west.");
        add("craft", "item ID (see recipe reference); consumes physical materials, nearby crafting table for larger recipes.\n"
            + "  Advanced recipes: grid as comma-separated item IDs row-major, \"-\" for empty, size=2 or 3,\n"
            + "  with optional expected item ID. Uses the actual Minecraft recipe registry, including mods.\n"
            + "  Example 2x2: oak_planks,oak_planks,oak_planks,oak_planks creates a crafting table.");
        add("stonecut", "item (input ID) and output ID at a stonecutter within 3 blocks; consumes one input per step, live stonecutting recipes.");
        add("smith", "base, template and addition item IDs at a smithing table within 3 blocks; live smithing recipes.\n"
            + "  Plain (undamaged, unenchanted) inputs only; armor trims are not supported.");
        add("equip_armor", "item ID; wears one carried armor piece in its empty head/chest/legs/feet slot.");
        add("unequip_armor", "optional slot=head, chest, legs or feet (default all); returns worn armor to inventory.");
        add("interact", "operation=till, plant_wheat, plant_potato, plant_carrot, plant_beetroot, open or close.\n"
            + "  Use a remembered position or x,y,z. Plant on farmland or its air block. Open/close hand-operated doors.");
        add("transfer_items", "item, count 1–64, target=king or chest (remembered position or x,y,z), direction=take or give.");
        add("equip", "item ID, equips from inventory into empty main hand.");
        add("unequip", "return the main hand item to inventory.");
        add("build", "blueprint ID, x,y,z anchor or remembered block. Relative designs can have up to 256 distinct positions,\n"
            + "  x/z within 16 and y -8..16, each with optional facing north/south/east/west. Optional rotation=0/90/180/270\n"
            + "  (clockwise) and mirror=none/x/z turn positions and facings. Builds one physical block per step; no creative resources.");
        add("eat", "consume bread and recover.");
        add("sleep", "travel to assigned safe bed.");
        add("attack", "optional target name; nearest permitted hostile you can see within 24 blocks. Approaches and lands one melee\n"
            + "  blow with the held item's real attack damage after its attack-speed cooldown; weapons wear, armor applies.");
        add("check_condition", "condition=inventory (item,count), hungry, has_bed, health_below (health), hostile_nearby (radius 1-32, optional name), or block (block ID and position).");
        add("delegate", "citizen UUID and template ID; only citizens in your own kingdom.");
        add("send_message", "text, optionally king=destination; communication can require travel.");
        add("wait", "ticks 20–2400.");
        add("set_var", "name plus value (text) or add (integer -1000..1000); the worker's own variables (max 16, 128 chars),\n"
            + "  read as ${name} in arguments (shadowing parameters) or with check_condition condition=var name, equals or at_least.");
        add("travel", "x,z or place=<named place>; walks up to 512 blocks to the surface of that column in short hops\n"
            + "  (ignores y; finish indoors or underground with move_to). Only through already loaded chunks; detours around\n"
            + "  obstacles; refuses lava, fire, cactus, magma and similar hazards at stops and the destination.");
        add("explore", "direction=north/south/east/west/northeast/... or spiral (default), distance 16–256 (default 64).\n"
            + "  Remembers forests, water, exposed ores, farmland, beds/bells, hazards and foreign claims it sees (see geography).");
        add("retreat", "optional radius 4–32 (default 16). Moves away from the nearest hostile creature, to its bed or\n"
            + "  the claim center when that lies away from the threat. Succeeds when none is within radius or home is reached.");
        add("fell_tree", "explicit x,y,z log, else remembered log, else nearest log within radius 1-16 (default 8).\n"
            + "  Fells up to 64 connected logs of a natural tree (leaves attached) from its base, one paced log per step;\n"
            + "  real drops go to inventory, overflow falls. replant=true then plants the matching sapling from inventory.");
        add("plant_sapling", "item (sapling ID) and remembered position or x,y,z; plants on top of soil. Needs a real sapling and valid ground.");
        add("select_tool", "block ID, or the block at the remembered position/x,y,z. Holds the fastest suitable inventory tool,\n"
            + "  putting the held item away. Fails if no inventory tool can harvest or speed up that block.");
        add("harvest_plant", "remembered position or x,y,z. Picks ripe sweet berries, replants mature cocoa or nether wart from drops,\n"
            + "  cuts sugar cane, bamboo or cactus above the base, breaks a melon or pumpkin off its stem. Real drops.");
        add("breed", "species entity ID (e.g. cow), optional radius 1-16. Feeds two adults their real breeding food from inventory;\n"
            + "  succeeds when two are in love. Eggs: collect_items item=egg, blue_egg or brown_egg.");
        add("shear", "optional radius 1-16. Shears the nearest woolly sheep with held shears (wears them); wool drops beside it.");
        add("milk", "optional radius 1-16. Fills one empty inventory bucket from the nearest adult cow or mooshroom.");
        add("claim_task", "claim your highest-priority open task (own department or none, assignee you or none, dependencies done).\n"
            + "  Keeps a task you already hold. Switches to the task's template if it names one. Fails when nothing is claimable;\n"
            + "  like any failure this can prompt an early royal review, so avoid tight claim loops on an empty board.");
        add("finish_task", "outcome=done or failed, optional note; closes the task you hold.");
        add("shoot", "optional name, range 4-24 (default 16). Held bow or crossbow; draws (1s, crossbow 1.25s) then looses one real\n"
            + "  arrow from inventory at the nearest visible permitted target in range. Holds fire if anyone else is in the line.");
        add("guard", "optional x,y,z post (default where it stands), radius 4-24 (default 12), watch 10-120 steps (default 60).\n"
            + "  Engages permitted hostiles within radius of the post (bow at range when carrying arrows), then returns to it.\n"
            + "  Succeeds when the watch ends; loop the state to keep guarding.");
        add("patrol", "route=x,z;x,z;... or places=a,b,... (2-16 waypoints, legs up to 64 blocks, loop closes back to the first),\n"
            + "  radius 4-16 (default 8). Walks one lap engaging permitted hostiles it sees; succeeds when the lap is done.");
        add("rally", "walk to your squad's rally point (within 48 blocks; see the military decision field).");
        add("follow_leader", "distance 2-8 (default 3). Takes position that far behind your squad leader; succeeds once in place,\n"
            + "  fails if the leader is not loaded within 24 blocks.");
        add("manage_department", "officers only, own department only: assign the default template to idle members up to\n"
            + "  workerQuota (assign_idle), reopen tasks held by dead citizens (release_missing), record a report (report).");
        add("build_project", "project ID. Places the project's missing blocks one per step from inventory, reserving each position\n"
            + "  so builders never collide; fetches missing items (up to 16) from the project's storage. Succeeds when complete.\n"
            + "  Doors and beds are not placed by projects (use place_block).");
        add("repair_project", "project ID of a completed project; re-places blocks that were removed, like build_project.");
        add("haul", "from=<storage>, to=<storage> or project:<id>, item, count 1-64. Walks to the source, takes the items\n"
            + "  (reserved against other workers), carries them to the target and deposits. Fails if the target is full.");
        add("inventory_storage", "name=<storage>. Walks to the registered storage and records its contents for the storage section.");
        add("light_portal", "remembered position or x,y,z inside (or a frame block of) a complete empty obsidian frame, overworld or nether.\n"
            + "  Carried flint_and_steel loses one durability (else one fire_charge is used); invalid frames cost nothing. Needs edit rights.");
        add("use_portal", "optional x,y,z of a lit portal block, else nearest within radius 1-16 (default 8). Walks in and waits for\n"
            + "  vanilla to carry the actor to the other dimension; succeeds on arrival. Recorded in the portals observation.");
        add("throw_eye", "throws one carried ender_eye like a player; the ender eye bearings observation records the compass bearing it flew\n"
            + "  (degrees clockwise from north, or that it sank close by), never a distance. The real eye shatters or drops (collect_items). One throw per kingdom per 5s.");
        add("fill_end_portal", "x,y,z (or remembered=true) of an empty end_portal_frame, else nearest within radius 1-8 (default 6). Sets one carried\n"
            + "  ender_eye via vanilla; the portal opens when the ring is full. Frames outside your claim are allowed if dimensions.json permits.");
        add("use_bucket", "operation=fill (empty bucket from a water/lava source) or empty (item water_bucket default, or lava_bucket) at x,y,z or\n"
            + "  remembered position. Vanilla rules: water evaporates in the nether; flowing water onto a lava source makes obsidian. Needs edit rights.");
        add("barter_piglin", "optional radius 1-16 (default 8). Walks to the nearest visible adult piglin with empty hands and tosses it one\n"
            + "  carried gold_ingot; vanilla bartering drops random loot near it a few seconds later (collect_items).\n"
            + "  Other dimensions: check_condition also accepts lava_nearby (radius 1-8, default 4), mob_nearby (entity ID, radius 1-32,\n"
            + "  default 16) and in_dimension (dimension, e.g. the_nether). Outside the home claim, citizens may edit blocks in\n"
            + "  other dimensions only as dimensions.json allows (default: within 96 blocks of a portal you travelled through there; never in the End).\n"
            + "  travel/explore stand near the walker's own height under the nether roof and skip End void; explore also records\n"
            + "  structure blocks (fortress, bastion, end_portal_frame, end_city, spawner, ruined_portal). The End is one-way until its\n"
            + "  exit portal is active (after the dragon dies); use_portal ignores end gateways (they stay inside the End).");
        add("loom_banner", "optional pattern (vanilla loom pattern) and color (dye); without them, the next layer of your identity\n"
            + "  banner. At a loom (x,y,z or nearest within radius 1-8, default 6), uses one carried dye of that color on a carried banner\n"
            + "  (max 6 layers); patterns such as creeper, skull, flower, globe need their pattern item carried (not used up).");
        add("place_banner", "x,y,z or remembered position; places one carried banner (your finished identity banner if you have one,\n"
            + "  else any; any=true allows any) standing on a floor or hung on a wall beside it. Needs edit rights.");
    }

    private PrimitiveCatalog() {}

    private static void add(String name, String reference) {
        if (PRIMITIVES.put(name, reference) != null) throw new IllegalStateException("Duplicate primitive " + name);
    }

    public static Set<String> names() {
        return Collections.unmodifiableSet(PRIMITIVES.keySet());
    }

    public static boolean contains(String name) {
        return PRIMITIVES.containsKey(name);
    }

    /** Reference lines for the King's system prompt, one bullet per primitive. */
    public static String reference() {
        StringBuilder text = new StringBuilder();
        PRIMITIVES.forEach((name, reference) -> text.append("- ").append(name).append(": ").append(reference).append('\n'));
        return text.toString();
    }
}
