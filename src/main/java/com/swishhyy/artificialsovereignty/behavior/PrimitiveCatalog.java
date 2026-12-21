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
        add("find_block", "block ID or #tag (#logs = any log), radius 1–16, optional mature=true (any farmable plant ready to harvest); remembers position.");
        add("move_to", "target king, nearest_player, bed, block (remembered), king:other_king_id for messengers; or x,y,z.\n"
            + "  hostile:PlayerName pursues a permitted hostile player within 64 blocks, rechecking permission on each step.");
        add("furnace", "remembered furnace, smoker or blast furnace (or x,y,z), item ID and operation input, fuel or collect.\n"
            + "  Each step moves one item. Collect waits for the named output. Vanilla furnace time applies.");
        add("harvest", "remembered position or x,y,z. Harvest mature wheat, carrots, potatoes or beets,\n"
            + "  reserve one seed to replant and carry the drops. Overflow falls at the crop.");
        add("trade", "king and offer IDs. Approach the other King first and carry payment.\n"
            + "  Publish or replace all standing offers using \"offers\":{\"sale\":{\"give\":\"bread\",\"quantity\":1,\"receive\":\"wheat\",\"price\":3}}.\n"
            + "  Use {} to withdraw. Both participants must have real goods and space.");
        add("mine_block", "remembered block or x,y,z; optional block ID verification. Appropriate equipped tool required for hard blocks; produces actual drops.\n"
            + "  Takes the survival breaking time for the held tool. Refuses when lava/water touches the block or sand/gravel would fall on the miner.");
        add("collect_items", "optional item ID, picks up nearby dropped items physically.");
        add("place_block", "item ID and remembered block or x,y,z; requires physical block item and valid placement.\n"
            + "  Doors and beds use two blocks. place_block supports facing north/south/east/west.");
        add("craft", "item ID from the basic craft list in the prompt (primitive:craft gives their inputs); consumes physical materials; 3x3 recipes (bread, beds, chests, tools) need a crafting_table: walks to one within 16 blocks, else places a carried or newly made one.\n"
            + "  Any wood's planks work; planks and sticks are made from carried logs. Optional storage=<name> fetches missing materials there first.\n"
            + "  Advanced recipes: grid as comma-separated item IDs row-major, \"-\" for empty, size=2 or 3,\n"
            + "  with optional expected item ID. Uses the actual Minecraft recipe registry, including mods.\n"
            + "  Example 2x2: oak_planks,oak_planks,oak_planks,oak_planks creates a crafting table.");
        add("stonecut", "item (input ID) and output ID at a stonecutter (walked to within 16 blocks); consumes one input per step, live stonecutting recipes.");
        add("smith", "base, template and addition item IDs at a smithing table (walked to within 16 blocks; netherite needs one); live smithing recipes.\n"
            + "  Uses real carried stacks: upgrades keep damage and enchantments; trims apply (template, armor, material).");
        add("equip_armor", "item ID; wears one carried armor piece in its empty head/chest/legs/feet slot.");
        add("unequip_armor", "optional slot=head, chest, legs or feet (default all); returns worn armor to inventory.");
        add("interact", "operation=till, plant_wheat, plant_potato, plant_carrot, plant_beetroot, open or close.\n"
            + "  Use a remembered position or x,y,z. Plant on farmland or its air block. Open/close hand-operated doors and fence gates.");
        add("transfer_items", "item, count 1–64, target=king or chest (remembered position or x,y,z), direction=take or give.");
        add("equip", "item ID, equips from inventory into empty main hand.");
        add("unequip", "return the main hand item to inventory.");
        add("build", "blueprint ID, x,y,z anchor or remembered block. Relative designs can have up to 256 distinct positions,\n"
            + "  x/z within 16 and y -8..16, each with optional facing north/south/east/west. Optional rotation=0/90/180/270\n"
            + "  (clockwise) and mirror=none/x/z turn positions and facings. Optional scale=1-3, params=\"name=value,...\" and\n"
            + "  substitute=\"item=item,...\" expand parameterised/composed blueprints. One physical block per step; no creative resources.");
        add("eat", "optional item (default bread): eats one carried food, healing by its nutrition; any food that pays upkeep (bread, cooked and raw meat, baked potatoes and others the server lists) also ends hunger.");
        add("sleep", "travel to assigned safe bed.");
        add("attack", "optional target name; nearest permitted hostile you can see within 24 blocks. Approaches and lands one melee\n"
            + "  blow with the held item's real attack damage after its attack-speed cooldown; weapons wear, armor applies.");
        add("check_condition", "condition=inventory (item,count), hungry, has_bed, health_below (health), hostile_nearby (radius 1-32,\n"
            + "  optional name), block (block ID and position), var (name, equals/at_least, scope), time (from,to day ticks 0-23999,\n"
            + "  0=sunrise, wraps), weather (is=clear/rain/thunder), equipped (item, optional slot mainhand/offhand/head/chest/legs/feet),\n"
            + "  storage_has (storage,item,count; last counted contents), project_complete (project), project_progress (project,\n"
            + "  at_least percent at the last survey), citizens_nearby (radius 1-32, count), in_territory (which=own/foreign/none),\n"
            + "  at_war (optional king: you declared war), relation (king, status=neutral/peaceful/allied/hostile), emergency, has_task.\n"
            + "  Also tool_durability_below (percent 1-100, default 10; true for an empty hand), dark (light 1-15, default 8, at its feet),\n"
            + "  block_tag (tag e.g. minecraft:logs or minecraft:saplings, and position), site_status (site, status active/depleted/abandoned),\n"
            + "  hydrated or mature (position), night, time_between (from,to 0-23999 day ticks, 0 = sunrise), alarm, theft (minutes, seen=true),\n"
            + "  hurt_recently (seconds 1-60, default 10: took any damage that recently).");
        add("delegate", "citizen UUID and template ID. Only the King, or an officer of that citizen's department, may delegate;\n"
            + "  delegating straight back to whoever just delegated to you is refused, and each actor may delegate 4 times per minute.");
        add("send_message", "text, optionally king=destination; communication can require travel.");
        add("wait", "ticks 20–2400.");
        add("set_var", "name plus value (text) or add (integer -1000..1000); the worker's own variables (max 16, 128 chars),\n"
            + "  read as ${name} in arguments (shadowing parameters) or with check_condition condition=var name, equals or at_least.\n"
            + "  scope=department shares it with the department (${dept.name}), scope=kingdom with everyone (${kingdom.name}); 32 each.");
        add("travel", "x,z, place=<named place>, nearest=forest|water|ore[:iron]|farmland|cave|structure|settlement|extraction\n"
            + "  (the closest such place the kingdom remembers from exploring), route=x,z;x,z;... or places=a,b,... (up to 16 stops, 2048 blocks in total, long\n"
            + "  stretches chained into legs). Walks short hops through already loaded chunks only, detouring around obstacles,\n"
            + "  skipping hops across drops over 3 blocks (cliffs are remembered), opening gates it may edit; rides a mounted horse.\n"
            + "  Ends on the standing spot of the column (Nether: nearest free spot to its height); arrive=exact with x,y,z or\n"
            + "  place finishes at that block. Refuses hazardous stops. A completed trip is remembered as a route.");
        add("explore", "direction=north/south/east/west/northeast/... or spiral (default), distance 16–256 (default 64).\n"
            + "  Remembers forests, water, exposed ores, farmland, beds/bells, hazards, caves, structure blocks (spawners, vaults,\n"
            + "  suspicious sand), foreign claims and other kingdoms' people it sees (see geography).");
        add("retreat", "optional radius 4–32 (default 16). Moves away from the nearest hostile creature, to its bed or\n"
            + "  the claim center when that lies away from the threat. Succeeds when none is within radius or home is reached.");
        add("follow", "target=king, citizen:<uuid> (own kingdom) or player:<name>, distance 2-16 (default 3), steps 10-120 (default 60).\n"
            + "  Keeps within distance of a loaded target within 48 blocks; succeeds when the steps end (loop to keep following,\n"
            + "  e.g. a scout party behind its leader). Fails when the target is lost or unreachable.");
        add("escort", "like follow, plus radius 4-24 (default 12): engages permitted hostiles it can see near the escorted target.");
        add("pursue", "name (e.g. Zombie or a player), range 16-64 (default 48). Chases one permitted hostile first seen in sight\n"
            + "  beyond attack's 24 blocks and strikes when close; succeeds when a blow fells it, fails if it escapes range.");
        add("climb", "remembered position or x,y,z of any ladder/vine block; direction=up (default) or down. Walks to the foot (or top)\n"
            + "  and climbs the column by vanilla ladder physics to a landing; vanilla pathing never routes up ladders.");
        add("bridge", "direction=north/south/east/west, length 1-16 (server may lower), item=<full block, e.g. cobblestone>. Walks a\n"
            + "  level line, placing a carried block under each step whose floor is air, water or plants; refuses lava, blocked\n"
            + "  steps and places you may not edit. Only when the server allows navigation building.");
        add("scaffold", "height 1-12 (server may lower), item=<full block>. Pillars straight up from the ground with carried blocks\n"
            + "  (needs that many and headroom); same permissions as bridge.");
        add("dismantle", "takes down this citizen's own bridge/scaffold blocks within reach, paced like mining, real drops (hold a\n"
            + "  tool that harvests stone-like blocks). On its scaffold it breaks the block underfoot one at a time. Succeeds when\n"
            + "  nothing more is reachable; blocks out of reach stay remembered.");
        add("mount", "vehicle=boat, minecart or horse (tamed and saddled), radius 1-16 (default 8): gets into the nearest free one\n"
            + "  standing where you may edit (or that this citizen placed). Or item=<boat/raft or minecart item> with x,y,z or the\n"
            + "  remembered position (water surface with air above, or a rail): places the carried item there and gets in.");
        add("dismount", "gets out of the vehicle; pickup=true then picks up the boat or minecart this citizen placed (real item back).");
        add("ride", "boat: paddles straight to x,z (up to 256 blocks), failing when a shore blocks it. Minecart: rides the rails (slopes\n"
            + "  and powered rails move it) until it stops or comes within 3 blocks of optional x,z. Horses: use travel/move_to.");
        add("assess_threat", "radius 4-32 (default 16), at_least 1-200 (default 1). Succeeds when the hostiles it can see score at least\n"
            + "  that: 2 per monster, 3 per player, +1 each if armed, at full player health or more, or within half the radius.");
        add("fell_tree", "explicit x,y,z log, else remembered log, else nearest log within radius 1-16 (default 8).\n"
            + "  Fells up to 64 connected logs of a natural tree (leaves attached) from its base, one paced log per step;\n"
            + "  real drops go to inventory, overflow falls. clear_leaves=true then breaks up to 128 of its natural leaves for\n"
            + "  their real drops (saplings, sticks, apples). replant=true then plants the matching sapling from inventory.\n"
            + "  site=<active site> credits each log to that extraction site (e.g. a tree farm).");
        add("plant_sapling", "item (sapling ID) and remembered position or x,y,z; plants on top of soil. Needs a real sapling and valid ground.");
        add("select_tool", "block ID, or the block at the remembered position/x,y,z. Holds the fastest suitable inventory tool\n"
            + "  (Efficiency counts), preferring any tool with more than 5 uses left, putting the held item away. Fails if no\n"
            + "  inventory tool can harvest or speed up that block.");
        add("harvest_plant", "remembered position or x,y,z. Picks ripe sweet berries, replants mature cocoa or nether wart from drops,\n"
            + "  cuts sugar cane, bamboo or cactus above the base, breaks a melon or pumpkin off its stem, picks glow berries. Real drops.");
        add("breed", "species entity ID (e.g. cow), optional radius 1-16. Feeds two adults their real breeding food from inventory;\n"
            + "  succeeds when two are in love. Eggs: collect_items item=egg, blue_egg or brown_egg.");
        add("shear", "optional radius 1-16. Shears the nearest woolly sheep with held shears (wears them); wool drops beside it.");
        add("milk", "optional radius 1-16. Fills one empty inventory bucket from the nearest adult cow or mooshroom.");
        add("claim_task", "claim your highest-priority open task, or a free slot of a group task (own department or none, assignee you\n"
            + "  or none, dependencies done). Read it as ${task.id}, ${task.description}, ${task.<arg>}. Keeps a task you already hold. Switches to the task's template if it names one. Fails when nothing is claimable;\n"
            + "  like any failure this can prompt an early royal review, so avoid tight claim loops on an empty board.");
        add("finish_task", "outcome=done or failed, optional note; closes the task you hold. In a group task (slots>1) done ends your\n"
            + "  part and the task closes when its last holder finishes; failed fails the whole task.");
        add("call", "template ID plus values for its declared parameters. Runs that template as a subroutine (fresh variables)\n"
            + "  until STOP, then this state succeeds if it ended through a success, else fails. At most 4 nested calls, no recursion.");
        add("shoot", "optional name, range 4-24 (default 16). Held bow or crossbow; draws (1s, crossbow 1.25s) then looses one real\n"
            + "  arrow from inventory at the nearest visible permitted target in range. Holds fire if anyone else is in the line.");
        add("guard", "optional x,y,z post (default where it stands), radius 4-24 (default 12), watch 10-120 steps (default 60).\n"
            + "  Engages permitted hostiles within radius of the post (bow at range when carrying arrows), then returns to it.\n"
            + "  Succeeds when the watch ends; loop the state to keep guarding.");
        add("patrol", "route=x,z;x,z;... or places=a,b,... (2-16 waypoints, legs up to 64 blocks, loop closes back to the first),\n"
            + "  radius 4-16 (default 8). Walks one lap engaging permitted hostiles it sees; succeeds when the lap is done.");
        add("rally", "walk to your squad's rally point (within 48 blocks; see the military decision field).");
        add("manage_department", "officers (or members whose role grants permissions), own department only. operation=round (default):\n"
            + "  hand open department tasks to idle members (assign_tasks), staff idle members with the current shift's or default\n"
            + "  template up to workerQuota (assign_idle), reopen tasks held by dead citizens (release_missing), and record a report\n"
            + "  of counts, stuck/stopped/hungry/unloaded members, storage shortages and budget use (report). distribute: give\n"
            + "  members their role's template. request_assistance (optional department, note): ask the King, and that department.\n"
            + "  respond_emergency / stand_down: switch members to and from the department's emergencyTemplate.");
        add("follow_leader", "distance 2-8 (default 3). Takes your slot of the squad formation behind your squad leader (without a\n"
            + "  formation: that far straight behind); a squad leader in a platoon lines up behind the platoon officer. Succeeds\n"
            + "  once in place; fails if the one to follow is not loaded within 24 blocks.");
        add("hold_formation", "x,y,z, optional facing north/south/east/west (default north), radius 4-24 (default 8), watch 10-120\n"
            + "  (default 60). Each squad member holds its slot of the squad formation (default circle) around the point, engaging\n"
            + "  permitted hostiles within radius; succeeds when the watch ends.");
        add("scout", "radius 8-24 (default 16). Counts what it can see from here: other kingdoms' people and how many carry a weapon,\n"
            + "  a foreign King in sight, players, monsters and, inside a foreign claim, containers and beds within 8 blocks. Feeds the\n"
            + "  military observation's intel and the dated per-kingdom reconnaissance reports.");
        add("request_reinforcement", "radius 4-24 (default 16). Raises the kingdom's alert here with the visible threat count for 5 minutes;\n"
            + "  others test it with check_condition condition=alert (optional radius) and go with answer_alert.");
        add("answer_alert", "walk to the newest live alert (same dimension, within 64 blocks); succeeds on arrival, fails if none.");
        add("drink", "optional effect=<id> (e.g. healing). Drinks one carried potion with vanilla effects; the bottle returns.");
        add("throw_potion", "optional effect=<id>, target=self (beneficial only) or the nearest visible permitted enemy within range 5-10\n"
            + "  (default 8, optional name). Throws one carried splash or lingering potion; holds if anyone else is in the splash.");
        add("hand_over", "to=<citizen UUID of your kingdom or your King's>, item, count 1-64. Walks over (within 48 blocks) and moves\n"
            + "  real items from inventory to theirs (equipment, arrows, potions, food).");
        add("raze", "x,y,z (or remembered block) inside the claim of a King you declared war on; breaks one block at survival speed\n"
            + "  and keeps its drops. Only if the server allows war destruction; never containers or protected areas.");
        add("plunder", "x,y,z of a container inside the claim of a King you declared war on, optional item, count 1-64 (default 64).\n"
            + "  Takes real items into inventory. Only if the server allows plunder; logged in both kingdoms.");
        add("besiege", "x,y,z inside the claim of a King you declared war on, radius 4-24 (default 12), watch 10-120 (default 60).\n"
            + "  Holds the position (engaging permitted hostiles); keeps your siege of that kingdom alive; standing within 8 blocks\n"
            + "  of its claim center with no defender in sight occupies its seat. Both Kings see sieges and occupations.");
        add("capture", "radius 4-16 (default 12). Takes the nearest visible citizen (not a King) of a kingdom you declared war on\n"
            + "  prisoner: strikes only non-lethal blows until it yields at low health, then it walks beside the captor. Server option.");
        add("build_project", "project ID. Places the project's missing blocks one per step from inventory, reserving each position\n"
            + "  so builders never collide, lowest layer first; fetches missing items (up to 16) from the project's storage. Places doors\n"
            + "  and beds with both halves. Optional scaffold=<full block item>: builds a temporary ramp from carried blocks to reach\n"
            + "  high positions (capped per project by the server) and mines it again once the project is complete.");
        add("prepare_site", "project ID, optional fill=<full block item>. Mines blocks standing in the design's positions and\n"
            + "  wrong blocks in its columns (real drops; needs a suitable tool), then fills empty foundation columns under the lowest\n"
            + "  layer (every column for path projects) from carried fill blocks, one block per step. Beds and containers are left.\n"
            + "  Succeeds when the site is clear (and, with fill, supported); without fill it reports the gaps left.");
        add("demolish_project", "project ID of a project ordered demolished (projects.demolish). Mines its placed blocks top-down\n"
            + "  into inventory (real drops; containers are left standing), removes its scaffolding, then removes the project.");
        add("operate", "x,y,z or remembered position of a lever, button, trapdoor, fence gate or door; operation=toggle,\n"
            + "  on, off or press (buttons). Hand-operated components only (not iron doors/trapdoors). Needs edit rights there.");
        add("repair_project", "project ID of a completed project; re-places blocks that were removed, like build_project.");
        add("hunt_player", "player=Name. Closes in on a player you can see (48 blocks) or walks to where your people last saw them\n"
            + "  (past 10 min, within 64 blocks); succeeds within 2.5 blocks. Only if the server allows it and the player may be harmed.");
        add("harm_pet", "player=Name, radius 1-16. Strikes the nearest visible tamed animal that online player owns until it dies.");
        add("entomb", "player=Name, item=<carried block>. Walls in a visible player within 6 blocks (sides and above) with your blocks.");
        add("seize_from_container", "player=Name (online), x,y,z or remembered container, optional item, count 1-64. Takes their goods.\n"
            + "  Retaliations (harm_pet, entomb, seize) are each switchable by the server and limited per player per day.");
        add("fetch", "storage=<registered storage>, item, count 1-64 (default 1). Walks there and takes items until it carries that many\n"
            + "  (at least one); succeeds at once when it already does. The way to get a stored tool, seeds or materials.");
        add("store", "storage=<registered storage>, optional item=ID (only that), optional keep=ID,ID (kept back). Walks there and puts\n"
            + "  carried items in: everything except tools, weapons and armor unless item is given. Stores what fits; fails when full.");
        add("haul", "from=<storage>, to=<storage> or project:<id>, item, count 1-64, optional route=<name>. Walks to the source, takes\n"
            + "  the items (reserved against other workers), carries them to the target (following the route first when the target is\n"
            + "  over 64 blocks away) and deposits. Fails if the target is full. Treasury storage obeys department budgets.");
        add("deliver_request", "optional id=<request> (default: highest priority), optional route=<name>. Hauls one load (up to 64)\n"
            + "  of an open material request from its source (or the counted storage holding most) and records the delivery.");
        add("follow_route", "route=<name>, optional reverse=true. Walks your named transport route from the stop nearest the\n"
            + "  actor to its end through loaded chunks, like travel.");
        add("collect_wages", "optional storage=<treasury storage>. Walks to treasury storage and takes the whole days of wages\n"
            + "  owed to the actor's department (see economy.wages); a short treasury pays what it can and is reported.");
        add("deliver_to_king", "deal=<proposer:id> (or your own deal id). Walks to the other party's King (loaded, within 48 blocks)\n"
            + "  and makes one delivery of an accepted deal: the carrier hands over your side and receives theirs, all or nothing.");
        add("inventory_storage", "name=<storage>. Walks to the registered storage and records its contents for the storage section.");
        add("light_portal", "remembered position or x,y,z inside (or a frame block of) a complete empty obsidian frame, overworld or nether.\n"
            + "  Carried flint_and_steel loses one durability (else one fire_charge is used); invalid frames cost nothing. Needs edit rights.");
        add("use_portal", "optional x,y,z of a lit portal block, else nearest within radius 1-16 (default 8). Walks in and waits for\n"
            + "  vanilla to carry the actor to the other dimension; succeeds on arrival. Recorded in the portals observation.");
        add("mine_tunnel", "direction north/south/east/west (default facing), length 1-64 (default 16), height 2-3. Digs forward from\n"
            + "  its feet one paced block per step under survival tool rules and breaking time; drops (Fortune/Silk Touch apply) go to\n"
            + "  inventory. Stops at liquids, open drops/caves, unbreakable or protected blocks, full inventory. Options for all\n"
            + "  shafts: light=true places carried torches every light_spacing 4-16 (default 8) dark blocks; ores=true also takes\n"
            + "  ores exposed in the walls; seal=<block item> walls off lava/water; site=<active site> records the yield there.");
        add("mine_staircase", "direction, depth 1-48 (default 16). Like mine_tunnel but one block down per block forward, 3 blocks of headroom.");
        add("branch_mine", "direction, length 1-64 (default 32), spacing 2-8 (default 3), branch 1-32 (default 8), height 2-3. A main\n"
            + "  tunnel with side branches both ways every spacing blocks, like mine_tunnel (same options). Up to 4096 blocks.");
        add("explore_cave", "hops 1-32 (default 8). Underground: walks to open sky-hidden spots it can see through connected air,\n"
            + "  farthest from where it has been, recording caves, exposed ores and hazards in geography. Fails if no cave is visible.");
        add("survey_site", "site=<name> (stand within 48 blocks). Counts visible (exposed) resource blocks within 8 blocks;\n"
            + "  none marks the site depleted, some reactivates a depleted site. See the sites decision field.");

        add("fish", "held fishing_rod beside open water (within 4 blocks): waits 5-30 s, then one vanilla fishing catch; the rod wears.");
        add("field_cell", "field=<name from the fields decision>, need=untilled|empty|mature|dry; remembers the nearest such column.");
        add("find_entity", "species entity ID, radius 1-32 (default 16), optional young=true|false; remembers where the nearest visible one stands.");
        add("lure", "species and destination (remembered position or x,y,z), radius 2-16; held food they eat makes up to 4 follow you there.");
        add("leash", "operation=leash (species, radius; uses a carried lead), tie (fence position; ties animals you lead) or unleash\n"
            + "  (animals you lead, or those at the fence x,y,z); leads return to inventory. Leashes snap beyond 12 blocks.");
        add("feed_animal", "species, optional radius 1-16; feeds carried food to the nearest young animal so it grows up sooner.");
        add("hunt", "species, optional radius 1-16, keep=N spares N adults for breeding; only if the server allows hunting. Melee blows at the nearest visible adult\n"
            + "  (never pets, named or player-led animals, or animals in another claim); real drops when it dies.");
        add("treat", "item (food, potion or golden apple carried), optional citizen=<UUID> else nearest injured member within\n"
            + "  radius 1-16; gives it to them with vanilla effects plus food healing. See the injured observation.");
        add("alarm", "operation=raise (reason, minutes 1-10) or clear; every citizen sees it with check_condition condition=alarm.");
        add("anvil", "item (carried) plus addition (repair material, same item or enchanted book) and/or name=<text> at an anvil within 3 blocks;\n"
            + "  vanilla repair/combine/rename costs in levels from the worker's experience (cap 39), may damage the anvil. Needs edit rights.");
        add("grindstone", "item at a grindstone within 3 blocks; removes non-curse enchantments and drops their experience as orbs.\n"
            + "  combine=true merges two carried copies of a damaged item (+5% durability).");
        add("enchant", "item (unenchanted enchantable, or book) and option 1-3 (default 3) at an enchanting table within 3 blocks;\n"
            + "  bookshelves set power; spends option lapis_lazuli and option levels, needs the rolled cost in levels. Result is random.");
        add("collect_experience", "optional radius 1-8 (default 4). Absorbs nearby experience orbs into the worker's store (max level 40).\n"
            + "  Orbs come from mining ores, furnace collection, grindstones and fights.");
        add("brew", "operation=bottle (item potion/splash_potion/lingering_potion, optional potion=water|awkward|...), ingredient,\n"
            + "  fuel (item, e.g. blaze_powder) or collect, at a brewing stand within 3 blocks. One item per step; vanilla brew time.\n"
            + "  Collect waits while the ingredient still brews a bottle, then takes all bottles.");
        add("fill_bottle", "fills one carried glass_bottle into a water bottle from a water source within 3 blocks.");
        add("loom", "banner, dye and pattern (banner pattern ID such as stripe_top) at a loom within 3 blocks; adds one layer (max 6).\n"
            + "  Patterns like creeper or globe need the carried banner pattern item, which is kept.");
        add("cartography", "operation=clone (+map), extend (+paper) or lock (+glass_pane) on a carried filled_map at a cartography table within 3 blocks.");
        add("compost", "operation=fill (item, compostable) or collect at a composter within 3 blocks; collect pops bone meal for collect_items.");
        add("campfire", "item (raw food) onto a lit campfire within 3 blocks; it cooks and drops beside the fire for collect_items.");
        add("equip_offhand", "item ID; moves one carried item (shield, torch, totem) into the empty off hand.");
        add("unequip_offhand", "returns the off-hand item to inventory.");
        add("raise_shield", "optional steps 1-120 (default 20). Holds the off-hand shield up so vanilla blocking applies, then lowers it.");
        add("arrest", "optional name, radius 4-24 (default 16); walks up to a visible wanted, exiled or accused survival player in your claim\n"
            + "  and arrests them (a record and a summons to trial; never force). Server must allow arrests; offices with the arrest power restrict who may.");
        add("escort_prisoner", "optional name; leads an arrested player within 16 blocks to the prison on foot, waiting while they lag; succeeds when both are inside.");
        add("pay_tribute", "treaty=<proposer>:<id>. Beside the recipient King, hands over this period's items your kingdom owes under\n"
            + "  that treaty's typed terms from the actor's own inventory; records the payment. Succeeds if already paid this period.");
        add("throw_eye", "throws one carried ender_eye like a player; the ender eye bearings observation records the compass bearing it flew\n"
            + "  (degrees clockwise from north, or that it sank close by), never a distance. The real eye shatters or drops (collect_items). One throw per kingdom per 5s.");
        add("fill_end_portal", "x,y,z (or remembered=true) of an empty end_portal_frame, else nearest within radius 1-8 (default 6). Sets one carried\n"
            + "  ender_eye via vanilla; the portal opens when the ring is full. Frames outside your claim are allowed if dimensions.json permits.");
        add("use_bucket", "operation=fill (empty bucket from a water/lava source) or empty (item water_bucket default, or lava_bucket) at x,y,z or\n"
            + "  remembered position. Vanilla rules: water evaporates in the nether; flowing water onto a lava source makes obsidian;\n"
            + "  farmland within 4 blocks of water stays hydrated. Needs edit rights.");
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

    /** Full reference text of one primitive, or null for an unknown name. */
    public static String reference(String name) {
        return PRIMITIVES.get(name);
    }

    /** Full reference, one bullet per primitive; served on demand and in docs, not in the system prompt. */
    public static String reference() {
        StringBuilder text = new StringBuilder();
        PRIMITIVES.forEach((name, reference) -> text.append("- ").append(name).append(": ").append(reference).append('\n'));
        return text.toString();
    }
}
