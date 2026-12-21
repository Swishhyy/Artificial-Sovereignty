# LLM-authored villager behaviors

The King defines roles and programs; Java supplies validated deterministic primitives. This example is illustrative, not a predefined occupation.

```json
{
  "id": "collect_wood_v1",
  "initialState": "find",
  "states": {
    "find": {
      "action": "find_block",
      "arguments": { "block": "oak_log", "radius": "12" },
      "onSuccess": "harvest",
      "onFailure": "STOP"
    },
    "harvest": {
      "action": "mine_block",
      "arguments": { "block": "oak_log" },
      "onSuccess": "collect",
      "onFailure": "STOP"
    },
    "collect": {
      "action": "collect_items",
      "arguments": { "item": "oak_log" },
      "onSuccess": "find",
      "onFailure": "find"
    }
  }
}
```

One state invokes one allowed primitive. All arguments are strings. States must have valid transitions. A failed action follows onFailure; a running action retains its state. STOP terminates until reassignment. The runtime runs a bounded number of steps once per second per citizen (maximum eight), slower under hunger.

| Action | Arguments / effect |
|---|---|
| observe | Scan nearby blocks and inventory |
| find_block | block ID, radius 1–16, mature=true for crops; remembers position |
| move_to | target=king/nearest_player/bed/block/king:other_id, or x,y,z |
| mine_block | remembered target or x,y,z; optional block filter; correct tools, survival breaking time, real drops; refuses next to lava/water |
| collect_items | optional item ID; picks up nearby physical drops anywhere except protected areas, other kingdoms' claims and dimensions the administrator closed (no claim of its own needed) and never takes stacks still under their pickup delay (it keeps running until they can be picked up) |
| place_block | item, remembered position or x,y,z; actual item consumed |
| craft | item; basic recipe reference, or grid (comma-separated row-major IDs / '-' for empty), size 2/3 and optional expected item |
| interact | operation=till/plant_wheat/plant_carrot/plant_potato/plant_beetroot/open/close (doors and fence gates), remembered position or x,y,z |
| transfer_items | target=king/chest, direction=take/give, item, count; chest position optional; either half of a double chest opens the whole 54-slot chest when both halves are loaded |
| equip / unequip | item for equip; empty hand required |
| stonecut | item (input) and output; stonecutter within 3 blocks; live stonecutting recipes, one input per step |
| smith | base, template, addition; smithing table within 3 blocks; live smithing recipes on real carried stacks (upgrades keep enchantments and damage, trims apply) |
| anvil, grindstone, enchant, brew, fill_bottle, loom, cartography, compost, campfire, collect_experience | station work with real items and the citizen's stored experience; see [CRAFTING.md](CRAFTING.md) |
| equip_offhand / unequip_offhand / raise_shield | off-hand item (shield, torch, totem); raise_shield blocks with the off-hand shield for 1–120 steps |
| equip_armor / unequip_armor | item for equip_armor; optional slot=head/chest/legs/feet for unequip_armor (default all) |
| eat / sleep | optional item (default bread): eat one carried food (bread and server-listed upkeep foods also end hunger); or travel to assigned bed and sleep |
| attack | optional name; one melee blow at the nearest visible permitted target within 24 blocks, with the held weapon's real damage and cooldown (see [WARFARE.md](WARFARE.md)) |
| shoot | optional name, range 4–24; held bow or crossbow, one real arrow from inventory per shot |
| guard | optional x,y,z post, radius 4–24, watch 10–120 steps; engages permitted hostiles near the post, then returns |
| patrol | route=x,z;x,z;... or places=a,b,...; walks one lap engaging permitted hostiles it sees |
| rally / follow_leader | squad rally point within 48 blocks / formation distance 2–8 behind the squad leader |
| check_condition | condition=inventory/hungry/has_bed/block, relevant item/count/block; also tool_durability_below, dark, block_tag, site_status (see [MINING.md](MINING.md)) |
| check_condition | condition=inventory/hungry/has_bed/health_below/hostile_nearby/block, or hydrated/mature (position), night, time_between (from,to), alarm |
| hold_formation, escort, scout, request_reinforcement, answer_alert, equip_offhand, drink, throw_potion, hand_over, raze, plunder, besiege, capture | squad formations, escorts, scouting, reinforcement alerts, shields, potions, equipment hand-over and the war-only acts; see [WARFARE.md](WARFARE.md#primitives) |
| check_condition | condition=inventory/hungry/has_bed/block, relevant item/count/block; also alert (optional radius) and objective (optional place/king) for military orders |
| check_condition | condition=inventory/hungry/has_bed/block, relevant item/count/block; also lava_nearby, mob_nearby (entity) and in_dimension (dimension), see [DIMENSIONS.md](DIMENSIONS.md) |
| delegate | citizen UUID and template ID |
| check_condition | condition plus its arguments; see [Conditions](#conditions) |
| delegate | citizen UUID and template ID; only the King or an officer of that citizen's department (see [Delegation](#delegation)) |
| call | template ID plus values for the callee's declared parameters; runs it as a subroutine (see [Subroutines](#subroutines)) |
| send_message | text, optional king destination |
| wait | ticks (20–2400) |
| build | blueprint ID and anchor x,y,z, optional rotation 0/90/180/270 and mirror none/x/z; one block at a time, actual inventory (see [CONSTRUCTION.md](CONSTRUCTION.md)) |
| build_project / repair_project | project ID; places (or re-places) a project's missing blocks with per-position reservations, fetching from the project's storage (see [CONSTRUCTION.md](CONSTRUCTION.md)) |
| haul | from, to (storage or project:ID), item, count 1–64, optional route; walks real items between registered storage (see [ECONOMY.md](ECONOMY.md#logistics)) |
| build | blueprint ID and anchor x,y,z, optional rotation 0/90/180/270, mirror none/x/z, scale 1-3, params and substitute; one block at a time, actual inventory; a retry of the same build resumes where it stopped, a build with other arguments or another anchor starts at its first block (see [CONSTRUCTION.md](CONSTRUCTION.md)) |
| build_project / repair_project | project ID, optional scaffold item; places (or re-places) a project's missing blocks lowest first with per-position reservations, fetching from the project's storage (see [CONSTRUCTION.md](CONSTRUCTION.md)) |
| prepare_site | project ID, optional fill item; clears wrong blocks from the footprint and fills foundation gaps (see [CONSTRUCTION.md](CONSTRUCTION.md)) |
| demolish_project | project ID of a project ordered demolished; mines it top-down with real drops, then removes it |
| operate | lever, button, wooden trapdoor, fence gate or door position; operation toggle/on/off, or press for buttons |
| haul | from, to (storage or project:ID), item, count 1–64; walks real items between registered storage (see [ECONOMY.md](ECONOMY.md#logistics)) |
| inventory_storage | name; counts a registered storage's real contents |
| deliver_request | optional id, optional route; hauls one load of an open material request (see [ECONOMY.md](ECONOMY.md#material-requests)) |
| follow_route | route, optional reverse=true; walks a named transport route through loaded chunks |
| collect_wages | optional storage; takes the actor's owed department wages from treasury storage (see [ECONOMY.md](ECONOMY.md#money-wages-and-budgets)) |
| deliver_to_king | deal; makes one physical delivery of an accepted deal at the other King (see [ECONOMY.md](ECONOMY.md#deals-between-kings)) |
| set_var | name plus value (text) or add (integer -1000..1000); the worker's own variables |
| set_var | name plus value (text) or add (integer -1000..1000); optional scope=self (default), department or kingdom |
| travel | x,z or place=<named place>; walks up to 512 blocks to the surface there in short hops |
| explore | direction (north, southeast, ...) or spiral, distance 16–256; remembers what it sees |
| retreat | optional radius 4–32; moves away from the nearest hostile creature, home if that is away from it |
| fell_tree | explicit x,y,z log, else remembered log, else nearest log (radius 1–16); optional clear_leaves=true and replant=true |
| travel | x,z, place, route=x,z;... or places=a,b,...; up to 16 stops and 2048 blocks in short hops; optional arrive=exact |
| explore | direction (north, southeast, ...) or spiral, distance 16–256; remembers what it sees |
| retreat | optional radius 4–32; moves away from the nearest hostile creature, home if that is away from it |
| follow / escort | target=king, citizen:<uuid> or player:<name>, distance 2–16, steps 10–120; escort adds radius 4–24 and engages hostiles near the target |
| pursue | name, range 16–64; chases one permitted hostile first seen in sight |
| assess_threat | radius 4–32, at_least 1–200; succeeds when visible hostiles score at least that |
| climb | ladder/vine x,y,z or remembered position, direction up/down |
| bridge / scaffold / dismantle | direction, length, item / height, item / none; temporary blocks from inventory, when the server allows |
| mount / dismount / ride | vehicle=boat/minecart/horse or item=<boat/minecart> with a position / optional pickup=true / x,z |
| fell_tree | explicit x,y,z log, else remembered log, else nearest log (radius 1–16); optional replant=true |
| plant_sapling | item (sapling ID), remembered position or x,y,z; plants on top of soil |
| select_tool | block ID or the block at the remembered position/x,y,z; holds the fastest suitable inventory tool (Efficiency counted), sparing nearly broken ones |
| harvest_plant | remembered position or x,y,z; berries, cocoa, nether wart, sugar cane, bamboo, cactus, melon, pumpkin |
| select_tool | block ID or the block at the remembered position/x,y,z; holds the fastest suitable inventory tool |
| harvest_plant | remembered position or x,y,z; sweet or glow berries, cocoa, nether wart, sugar cane, bamboo, cactus, melon, pumpkin |
| breed | species entity ID, optional radius 1–16; feeds two adults real breeding food |
| shear | optional radius 1–16; held shears, nearest woolly sheep |
| milk | optional radius 1–16; empty bucket from inventory, nearest adult cow or mooshroom |
| light_portal | remembered position or x,y,z in or beside an empty obsidian frame; flint_and_steel durability or one fire_charge; see [DIMENSIONS.md](DIMENSIONS.md) |
| use_bucket / fish / field_cell | water and lava buckets; fishing with a held rod; a named field's next column to work (see [FARMING.md](FARMING.md)) |
| find_entity / lure / leash / feed_animal / hunt | locate, tempt, lead or tie, feed young and (if allowed) hunt animals (see [FARMING.md](FARMING.md)) |
| treat / alarm | give an injured member real food or a potion; raise or clear the kingdom alarm (see [FARMING.md](FARMING.md)) |
| use_portal | optional x,y,z of a portal block, else nearest within radius 1–16; walks in and waits for vanilla's transition |
| mine_tunnel / mine_staircase / branch_mine | direction, length/depth (branch_mine: spacing, branch), height; optional light, ores, seal, site (see [MINING.md](MINING.md)) |
| explore_cave | hops 1–32; walks open underground space it can see and records caves and ores |
| survey_site | site; counts visible resource blocks and marks the site depleted when none remain |
| arrest | optional name, radius 4–24; walks up to a visible wanted, exiled or accused player in the claim and arrests them (a record and a summons, never force); needs `allowArrests` (see [GOVERNMENT.md](GOVERNMENT.md#law-and-civic-life)) |
| escort_prisoner | optional name; leads an arrested player within 16 blocks to the prison on foot, waiting while they lag; succeeds when both stand inside |
| pay_tribute | treaty=<proposer>:<id>; beside the recipient King, hands over this period's owed items; see [DIPLOMACY.md](DIPLOMACY.md#tribute) |
| throw_eye | throws one carried ender_eye; records only its flight bearing (or that it sank nearby) in the `ender eye bearings` observation; see [DIMENSIONS.md](DIMENSIONS.md) |
| fill_end_portal | x,y,z, remembered=true or nearest empty end_portal_frame within radius 1–8; sets one carried ender_eye through vanilla |
| use_bucket | operation=fill (empty bucket from a fluid source) or empty (item water_bucket/lava_bucket) at a position; vanilla bucket rules |
| barter_piglin | optional radius 1–16; tosses one carried gold_ingot to the nearest visible adult piglin; loot drops nearby |
| loom_banner | at a loom, adds one layer (pattern+color, or the next layer of the identity banner) to a carried banner using one carried dye; see [APPEARANCE.md](APPEARANCE.md#banners) |
| place_banner | x,y,z or remembered; places one carried banner (the finished identity banner unless any=true) on a floor or wall; needs edit rights |

A blueprint is a reusable relative block list (max 256 positions), each with an optional facing. Blueprints may also declare params and include other blueprints as parts (see [CONSTRUCTION.md](CONSTRUCTION.md#parameters-parts-scale-and-substitution)). Example:

```json
{"id":"wall","blocks":[{"x":0,"y":0,"z":0,"item":"oak_planks"},{"x":0,"y":1,"z":0,"item":"oak_planks"}]}
```

The King chooses whether to use, revise or discard any design. The runtime bounds distances, checks resource costs and returns failure instead of inventing materials.

## Rejected decisions

Every field of a decision is checked before anything changes. When a check fails and removing one top-level field (a
malformed `government`, a job with a bad state) makes the rest valid, the rest is applied straight away and the journal
notes which field was dropped, so the King can send it again next time. Only when no single field explains the failure
is the whole decision rejected and the King asked once to correct it.

## Advanced state machine options

Every field below is optional, so older templates still work. Times are game ticks. The scheduler runs every 20 ticks, or every 60 when the citizen is hungry, so timing is accurate only to that interval.

| Field | Where | Meaning |
|---|---|---|
| timeoutTicks (20-2400), onTimeout | state | Leave the state when it has run this long. Goes to onTimeout, or to onFailure if onTimeout is not set. |
| maxRetries (1-10) | state | Repeat a failed state at most this many times, one attempt per scheduler tick, before following onFailure. |
| cooldownTicks (20-24000) | state | After leaving the state, wait this long before it can run again. |
| transitions | state | Up to 8 `{"when":{condition},"to":"state"}` entries, checked in order after a success. The first that holds wins; if none holds, onSuccess applies. |
| interrupts, interruptEveryTicks (20-2400, default 100) | behavior | Up to 8 `{"when":{condition},"to":"state"}` entries, checked in list order at most once per interval. The first that holds wins. If its target is already the current state, the worker stays there and lower interrupts are not checked. |
| parameters | behavior | Up to 16 `{"name":"default"}` entries, used as `${name}` in arguments and conditions. |
| extends | behavior | Another template's id. The new graph inherits that template's states, parameters and interrupts; its own states and parameters override same-named ones and its interrupts come first (8 at most). Omitted options (initialState, interruptEveryTicks) come from the parent. The merged graph is validated and published as a normal version; later changes to the parent do not flow into it. |

A condition takes the same arguments as `check_condition`. `{"condition":"var","name":"n","equals":"x"}` or `"at_least":"3"` tests the worker's own variables without a world check; add `"scope":"department"` or `"kingdom"` to test shared ones. `set_var` writes those variables: at most 16 per worker, 128 characters each. In `${name}`, a variable takes precedence over a parameter of the same name. A `${name}` is accepted only when it names a declared parameter or a literal `set_var` target. A reference with no value at runtime fails the state, and the King sees a notice.

Shared memory: `set_var` with `scope=department` writes variables shared by the citizen's department (32 per department) and `scope=kingdom` writes the kingdom's (32). Read them as `${dept.name}` and `${kingdom.name}`. A claimed task is readable as `${task.id}`, `${task.description}` and `${task.<arg>}` for each of the task's args. Shared variables are saved with the world and listed in the King's "tasks and departments" observation. A citizen outside any department cannot use `scope=department`.

### Subroutines

`call` with `{"template":"fetch_bread","item":"bread"}` suspends the current template and runs the named one with fresh variables; the remaining arguments fill the callee's declared parameters. When the callee reaches STOP, the caller resumes the same `call` state, which succeeds if the callee ended on a success and fails otherwise, so `onSuccess`/`onFailure` branch on the result. The caller's state, arguments and variables are saved with the citizen, so calls survive restarts. Calls nest at most 4 deep and a template already on the chain cannot be called again. Publishing rejects a literal `call` or `delegate` target that does not exist and any call cycle (`a -> b -> a`); a `${...}` target is checked when it runs. Retiring a callee returns its callers with a failure, republishing it keeps the chain, and an `assignments` change abandons the chain.

### Conditions

| condition | Arguments | True when |
|---|---|---|
| inventory | item, count (default 1) | the citizen carries that many |
| hungry, has_bed | none | the citizen missed bread upkeep / has an assigned bed |
| health_below | health | health is below the value |
| hostile_nearby | radius 1-32, optional name | a permitted target is within radius |
| block | block, position | the remembered block or x,y,z is that block |
| var | name, equals or at_least, optional scope | see above |
| time | from, to (day ticks 0-23999, 0 = sunrise) | the overworld day time is in [from, to), wrapping past midnight when to < from |
| weather | is=clear, rain or thunder | the citizen's dimension has that weather |
| equipped | item, optional slot mainhand/offhand/head/chest/legs/feet | the item is held or worn (in that slot) |
| storage_has | storage, item, count | the storage's last counted contents hold that many (inventory_storage and haul recount it) |
| project_complete | project | the project was complete at a survey |
| project_progress | project, at_least 0-100 | that percentage was placed at the last survey (0 before the first) |
| citizens_nearby | radius 1-32 (default 8), count (default 1) | that many other loaded citizens of the kingdom are within radius |
| in_territory | which=own, foreign or none | the citizen stands in its own claim, another kingdom's, or neither |
| at_war | optional king | your kingdom declared war (on that King) |
| relation | king, status=neutral/peaceful/allied/hostile | your stance toward that King is that status |
| emergency | none | the kingdom, or the citizen's department, is in an emergency |
| has_task | none | the citizen holds a claimed task |
| hurt_recently | seconds 1-60 (default 10) | the citizen took damage from anything within that many seconds (not saved; a restart forgets it) |

Publishing checks each primitive's and condition's arguments: required keys, whole-number ranges, closed choices, coordinates given together, and that literal item, block and entity IDs exist in the running game. Values containing `${...}` are checked when they run. A rejected template is reported with the state, the field, the broken rule and a corrected example. Templates already saved are only re-checked for structure at load, so rules added later never remove them.

Each action and each world condition check costs one step of the per-tick budget (maximum eight). Transition checks cut short by the budget resume on the next tick without repeating the action. A cycle of states that fail on their first attempt makes no progress. When the engine detects one, it slows the cycle to one attempt per scheduler tick. If the cycle lasts 6000 game ticks (5 minutes), the engine stops the citizen and records a `behavior_stopped` event. A cooldown, a wait, a timeout, or any successful or running action resets the detection. Polling loops from older templates, such as `trade` with onFailure set to the same state, therefore run more slowly than before, and stop if they never succeed.

Decision fields:

- `"assign":{"<citizen uuid>":{"template":"id","args":{"param":"value"}}}`: args must be declared parameters. The template must exist before this decision; a template created in the same decision can be assigned with `assignments` instead. Restating a citizen's current template in `assignments` keeps its args, and its progress while the template still runs.
- `"templates":{"rollback":{"id":2},"retire":["id"]}`: the last 5 versions of each template are kept. A rollback republishes the chosen version as a new revision with fresh metrics. Retiring deletes the template, its report and its history. Its workers, and the King if assigned, become idle, and a `template_retired` event lists them. A worker running a retired template as a subroutine returns to its caller with a failure instead.
- `"templates":{"copy":{"new_id":"source_id"}}` publishes a duplicate under a new id (the id must be free).
- `"templates":{"share":{"king":"king_2","templates":["id"]}}` offers designs to another standing kingdom. The receiver gets a letter and sees the offers (8 at most, oldest dropped first) in its observation; nothing runs until it adopts one with `"templates":{"adopt":{"king_1:id":"local_id"}}`, which re-checks the design against its own templates and the game's registries. In `messenger` communication mode the two Kings must stand side by side to share.
- `"templates":{"compare":["id","id@2"]}` writes each template's live report, or a kept version's final totals, into the King's knowledge notes (up to 4 entries).

A republished template that differs from the live one restarts its actors. They keep any per-assignment args that are still declared, and their variables are cleared. Work reports add `done` (successes that reach STOP or return to the initial state), `avg` (ticks per completion), `timeouts` and `waited` (ticks in cooldowns or `wait`) when these are nonzero. They also add `idle` (ticks an actor stayed assigned after its template finished), `navFailures` (failed `move_to` and `travel` steps), `deaths` (citizens who died while assigned to it), `produced` and `consumed` (net carried, held and worn item changes of each action, 12 items tracked then summed as `other`) and `last error`, the newest failure reason. When a changed graph replaces a version, that version keeps its final totals in history for `compare`.

Failure reasons: an action that rejects its arguments or situation (an unknown item, no remembered target, a block another worker holds, an exhausted budget) fails with a reason. The reason appears in the `action_failure` event and the work report, so the King can correct the template. Actions that simply do not succeed (no path, nothing found) still fail without one.

Limits: an interrupt handler that spans several states is re-entered at its first state each interval while its condition holds, unless the interrupt targets the current state. When the step budget is smaller than the number of world-check interrupts, the last interrupts in the list are never checked. Timeout, retry, cooldown and loop counters are not saved, so after a restart a worker resumes its saved state with fresh counters. Variables and args are saved. A template that disappears while still assigned is unassigned on its next tick, and an event is recorded.

## Harvesting and barter

Use `find_block` with a mature wheat, carrot, potato or beetroot crop and then `harvest`. The actor uses the crop's real drops, replants one seed and carries the surplus. Overflow stays in the world.

A King can publish a complete replacement list of offers with a decision such as
`{"offers":{"lunch":{"give":"bread","quantity":1,"receive":"wheat","price":3}}}`.
An empty list expressed as `{"offers":{}}` closes the market. Citizens can approach a King and run `trade` with arguments `king` and `offer`. Players can type `@king_1 offers` and then `@king_1 trade lunch` within four blocks. Both parties need stock and space for the incoming goods. Only ordinary stacks are supported.

## Smelting

Target a nearby furnace, smoker or blast furnace and use `furnace` with `operation` set to `input`, `fuel` or `collect` and `item` set to the corresponding item ID. Each successful action transfers one item. For example, load raw iron, supply coal, then collect an iron ingot. Minecraft handles processing time and fuel. Collection waits for output and fails if the product differs.

## Workstations and armor

`stonecut` and `smith` require the station within three blocks of the citizen (walk there first with `find_block` and `move_to`). Both look up the server's live recipe manager, so data packs and mods apply, consume real carried inputs and store the result only if it fits. `stonecut` handles plain stacks only. `smith` takes one real stack per input slot, so a netherite upgrade keeps the base's enchantments, damage and name, and armor trims apply; when both a plain and a modified copy of the base are carried, the plain one is used. The other stations (anvil, grindstone, enchanting table, brewing stand, loom, cartography table, composter, campfire) are described in [CRAFTING.md](CRAFTING.md).

`equip_armor` moves one carried piece into its empty armor slot and marks that slot to always drop on death, so worn armor is not lost with the citizen. Armor attributes apply through vanilla equipment handling. Whether villager armor renders on clients is untested; the vanilla villager model has no armor layer, so it most likely does not show.

## Live recipe and tool knowledge

The `knowledge` decision field accepts prefixed queries answered from live game data, each capped at 600 characters; longer answers end with a count of omitted lines:

- `recipe:ITEM`: recipes producing the item with station, inputs and output count. Shaped recipes are given as `size=N grid=...`, padded with `-` to the square grid `craft` expects; where a cell lists alternatives (`a|b|+3 more`) the King picks one. Ingredient tags show up to three alternatives.
- `uses:ITEM`: recipes that consume the item, as station and output.
- `tool:BLOCK`: hardness, whether a correct tool is needed for drops, and the tools that harvest it (or speed it up), ordered by speed.
- `workstation:ITEM`: which stations produce the item.
- `requires:ITEM`: a multi-stage plan down to raw materials, steps in dependency order (`station: Nx -> M item from ...`), ignoring stock. Recipes that only pack or unpack the item (ingot from block) are used only when nothing else makes it; cycles and plans deeper than six stages stop at a raw requirement.
- `craftable:ITEM`: the same plan against what the kingdom legitimately knows it has: the King's carried items plus the last counted contents of registered storage (stale counts are used as they are). It says `craftable now` or lists the missing raw items, and which stock it would use. The first four recipes and ingredient alternatives are tried against the stock, so held birch logs yield a birch-plank path; a `missing` answer still shows only one path and does not prove the item cannot be made another way. Citizens' inventories are not included.
- `block:ID`: hardness, blast resistance, tool requirement, light, friction, flammability, random ticking, item form, one sampled by-hand drop at the King's position and tags.
- `item:ID`: stack size, durability, food, tool speed, wear slot, shield, enchantable, anvil repair material, brewing fuel and tags.
- `food:ITEM`: hunger and saturation from the item's food component.
- `animal:ENTITY` / `mob:ENTITY`: category (hostile, passive, ...), size, fire immunity, base health, attack, armor and speed, and breeding food from the `<entity>_food` item tag.
- `biome:ID`: temperature, precipitation and tags. `structure:ID`: type, biomes and placement step (never a location). `dimension:ID`: sky, ceiling, fixed time, height range and coordinate scale of a loaded dimension.
- `enchantment:ID`: description, maximum level, table cost, anvil cost, applicable items, incompatibilities, curse and whether the table offers it.
- `brewing:POTION` or `brewing:ITEM`: the server's brewing recipes that make or use a potion, or that use an item as reagent.

Every successful answer is also kept in the kingdom's knowledge ledger and shown as `known facts` (see [MEMORY.md](MEMORY.md)). Answers never reveal where anything is in the world.

Special recipes (dyeing, map copying, trims) are not listed. An invalid or unknown ID returns a short reason in the notes instead of rejecting the decision.

## Territorial laws

Use `@king_1 laws` or `@king_1 status` for laws, membership and diplomatic standing without a model request. A King can choose any law text. Automatic enforcement requires a supported event and a matching law ID.

```json
{"government":{"laws":{"peace":"Sheathe weapons within town."},"enforcement":{"peace":{"event":"armed","response":"warn","membersExempt":true}}}}
```

Supported events include entry, exit, block_break, harm, sprint, armed and blocking, plus the structured events, exceptions, escalation and sentences described in [GOVERNMENT.md](GOVERNMENT.md#law-and-civic-life). Held conditions are sampled once per second and fire when observed to start. Repeated starts and block breaks are limited per visitor and event to once every five seconds during a visit. Hostile responses require server permission. Leaving a claim removes the visit record.

## Justice, reputation and treaties

Each kingdom keeps three bounded records, shown to its King at review (`reputation`, `justice`, `treaties` observation sections) and to operators in `/sovereignty inspect`:

- **Reputation ledger**, keyed by player UUID with the last-known name: facts the kingdom observed (entered/left the claim, broke a block in the claim, harmed a citizen or the King, traded, donated, joined/left, paid tax, law violation, fine paid, pardoned) with day stamps. Totals per kind are never trimmed; only the latest 12 facts per player and the 256 most recently active players are kept. There is no like/dislike score: the King reads the facts. Facts are recorded after the existing per-visitor throttles, so repeated breaks within five seconds count once.
- **Criminal records**: every triggered enforcement rule records an offense (law, event, severity, response) with per-law repeat counts. Two responses join warn/report/hostile:
  - `"response":"fine","fineBread":1-64` demands bread. By default the player chooses whether to pay with `@king_1 pay fine` within four blocks of the King. If `rules/governance.json` sets `allowForcedFines` to true, the whole owed fine moves from the player's inventory to the King's when the King is loaded within 16 blocks and the player has enough bread; otherwise it stays a demand. Owed fines accumulate up to 256 bread.
  - `"response":"wanted","wantedDays":1-30` marks the player as wanted until that day. It is a record only: it grants no attack rights (hostility still needs a `hostile` stance and server permission).
  - Optional `"severity":1-5` (default 1) is stored with each offense.
  - `{"justice":{"pardon":["Name or UUID"],"clear":["Name or UUID"]}}`: pardon lifts wanted status, fines, restitution, exile, arrest and detention; clear erases the criminal record. Reputation facts are never erased.
- **Treaties**: `{"treaties":{"propose":[{"id":"pact_1","with":"king_2","terms":"...","expiresDay":40}],"accept":["king_1:pact_1"],"reject":[...],"break":[...]}}`. Treaty keys are `proposer:id`. A proposal reaches the other King as correspondence and becomes active only when that King accepts. Unanswered proposals lapse after seven days; active treaties end after `expiresDay` (checked once per game day). Either party may break an active treaty, which is recorded in both kingdoms' history. The mod never enforces terms. In `messenger` mode, proposals and answers need the two Kings within four blocks of each other; a break is always recorded. Each book holds 32 treaties (ended ones are dropped first) and at most three unanswered proposals per pair of Kings.
  - `{"justice":{"pardon":["Name or UUID"],"clear":["Name or UUID"]}}`: pardon lifts wanted status and owed fines; clear erases the criminal record. Reputation facts are never erased.
- **Treaties**: `{"treaties":{"propose":[{"id":"pact_1","with":"king_2","terms":"...","expiresDay":40}],"accept":["king_1:pact_1"],"reject":[...],"break":[...]}}`. Treaty keys are `proposer:id`. A proposal reaches the other King as correspondence and becomes active only when that King accepts. Unanswered proposals lapse after seven days; active treaties end after `expiresDay` (checked once per game day). Either party may break an active treaty, which is recorded in both kingdoms' history. The free-text terms are never enforced; optional typed terms sent in the `foreign` field are checked by the server (see [DIPLOMACY.md](DIPLOMACY.md)). In `messenger` mode, proposals and answers need the two Kings within four blocks of each other; a break is always recorded. Each book holds 32 treaties (ended ones are dropped first) and at most three unanswered proposals per pair of Kings.

Players can also `@king_1 donate` near the King to give the plain (component-free) item stack in their main hand.

Relationships accept `player:<uuid>` as well as `player:Name`; when both exist the UUID entry decides, and a `hostile` law response writes the UUID entry. Records are kept across succession even when `inheritHistory` is false. Treaty summaries repeat only the first 160 characters of terms; the full text arrives once as correspondence. Limits: wanted status does not change citizen behaviour by itself (it makes a player arrestable where the server allows arrests; see [GOVERNMENT.md](GOVERNMENT.md#law-and-civic-life)); records hold only what this world observed, and names are last-known display names.

## Reviewing work

Each template records successful and failed actions across the King and workers. A running action counts only when it resolves. The King receives a bounded summary at strategic review, including the most frequently failed state and the previous revision's totals. Operators can read it via `/sovereignty inspect king_1`.

A King may request its own saved designs with `{"knowledge":["template:harvester","blueprint:cottage"]}`. Results share the 5,000-character notes limit; an answer that no longer fits is not cut but listed as "Not answered for length" so the King can ask again next review.

### Jobs and blueprints

Jobs are the King's behavior templates: the King invents, names, edits, retires and assigns them through validated decisions (`behavior`, `templates`, `assignments`, `assign`); no job list is built in. Building blueprints are separate designs used by `build` and projects. The King's observation has a `jobs` section (each job with its state count, how many citizens hold it and which state they are in, and how many citizens have no job) next to the `blueprint materials` section, and the operator panel has separate Jobs and Blueprints pages (see [ADMIN_GUIDE.md](ADMIN_GUIDE.md)).

### Reference queries

The system prompt lists every primitive, condition and decision field by name with a short summary only. The full text is one knowledge query away and arrives in the next review's knowledge notes:

- `primitive:NAME`: the full reference of a primitive plus its publish-time checks (required keys, ranges, choices, ID formats) and an example.
- `field:NAME`: the full JSON shape and meaning of an optional decision field (case-insensitive name).
- `condition:NAME`: a condition's arguments and an example.
- `section:LABEL`: one observation section in full, for sections the observation budget left out (see [PROVIDERS.md](PROVIDERS.md)).

Reference answers are not recorded as known facts. Long field references (up to about 2,300 characters) mean only two or three fit in one review's 5,000-character notes. Rejected decisions still name the field, the broken rule and a corrected example; the correction request also suggests these queries. Submitting a changed graph under the same ID restarts assigned actors. An identical graph preserves progress unless the King explicitly reassigns an actor.

## Local actions

After `find_block`, use optional string offsets `dx`, `dy` and `dz` (each from -16 to 16) relative to the remembered block. Explicit x,y,z coordinates take priority. A worker can now till soil then plant directly on that same position with `interact` operations plant_wheat, plant_carrot, plant_potato or plant_beetroot.

Use `place_block` with a door or bed item and optional cardinal `facing`; `facing` also turns stairs, furnaces and other blocks with a horizontal facing. Hand-operated doors support `interact` with open or close. Both halves must be editable. Construction projects also place doors and beds, and `operate` toggles levers, buttons, trapdoors and fence gates.

Guards can branch on `check_condition` with health_below (health threshold) or hostile_nearby (radius and optional name). A `move_to` target of `hostile:PlayerName` tracks an eligible player within 64 blocks. Use `attack` with the name as a separate action; `attack`, `shoot`, `guard` and `patrol` only choose targets they can see within 24 blocks. Permissions are checked during pursuit and on every blow or shot. Squads, war declarations and combat details are in [WARFARE.md](WARFARE.md).

The King also receives daily counts of events such as recruitment, losses and diplomatic messages. Up to 14 active simulation days are retained in the world save. Review prompts include the newest complete days that fit the character budget. Disabling history inheritance resets the counts, recent events and template statistics on succession. Recent events are a bounded digest of important events plus routine counts, and `"recall"` searches older events on demand; see [MEMORY.md](MEMORY.md).

A proposed government is validated against a copy of the existing laws before changes take effect. A rule referencing a missing law invalidates the proposal. A blank office description removes that office. Tax rates and claim radii must be whole numbers.

## Travel, exploration and geography

`travel` crosses distances beyond vanilla pathfinding by walking hops of 8–24 blocks toward the destination. It takes one destination (`x,z` or `place=`) or a route of up to 16 stops (`route=x,z;x,z;...` or `places=a,b,...`). The whole trip may be up to 2048 blocks; stretches longer than 512 blocks are split into chained legs. If the citizen gets no closer for 8 attempts, it tries headings 40, 80 and 120 degrees to either side, and fails once every heading has failed without progress or after 900 attempts per leg. Real progress resets the runtime's 130-attempt cap, so a long journey is bounded by travel's own timeout.

Each hop ends on a standing spot of its column: in the Overworld and End the highest motion-blocking block (ignoring leaves), and under a ceiling (the Nether) the free spot nearest the traveller's own height, within 16 blocks up or down. The column must be loaded with entities ticking, and the feet, head and floor there must not be lava, fire, cactus, magma or a similar hazard. The destination gets the same check once its chunk is loaded. With `arrive=exact` and `x,y,z` (or a place, whose `y` is used) the citizen finishes with a local path into that block, for example indoors or in a cave. When a trip completes, the kingdom remembers a `route` feature from roughly where it started (16-block grid) to where it arrived.

Safety along the way:

- Before a hop is taken, the straight line to it is sampled block by block. If it crosses a drop deeper than 3 blocks (vanilla's no-damage fall), the hop is skipped and the cliff edge is remembered as a `danger cliff` feature. Vanilla pathfinding also keeps calm villagers to drops of at most 3 blocks.
- Managed citizens float in water and lava as vanilla swimmers do (their vanilla brain is replaced, so the mod does this step itself). Water columns are valid hops, so travel can swim across lakes.
- Wooden doors on the citizen's current path are opened and closed again behind it, but only where the kingdom may edit. A stalled traveller opens a closed fence gate beside it that lies toward its goal, again only where it may edit. Iron doors are never opened.
- A citizen sitting on a tamed, saddled horse steers the horse with `travel` and `move_to`, because in vanilla a mob rider's navigation is its mount's.

Limits:

- Villagers do not load chunks, and the mod never force-loads them, so a citizen can only travel through areas that players keep loaded. At the edge of that area travel fails with a report that says so. The 2048-block cap does not change this.
- Cliff sampling looks at a straight line, so a hop over a ravine is skipped even when a walkable way around exists; the alternative headings usually find it.
- There is no planner across dimensions. Use `use_portal` between legs.
- Hops are surface or ceiling-relative; travel does not navigate cave systems. Use `move_to`, `climb` and `arrive=exact` for the last stretch underground.

`climb` handles ladders and vines (anything in vanilla's climbable tag), which vanilla pathfinding never routes up. Given any block of the column, the citizen walks to its foot, presses into it and jumps each tick: vanilla's own rule then lifts it 0.2 blocks per tick. At the top it steps onto the first free standing spot above or beside the top rung. `direction=down` walks to the top, steps in and slides down slowly, which vanilla makes free of fall damage. A column is at most 48 blocks; a climb fails if it takes longer than about a second per rung plus three seconds.

`bridge` and `scaffold` place temporary blocks, only when `gameplay/navigation.json` allows building and only where the kingdom may edit (`allowWorldEdits`, own claim, outside protected areas). The item must be a carried, full, non-falling block without a block entity, such as dirt, cobblestone or planks; sand, gravel, slabs and chests are refused. `bridge direction=east length=6 item=cobblestone` walks a level line one block per step. Where the floor ahead is air, water or a replaceable plant it places a block there first; it refuses lava, a blocked step and anything not editable. `scaffold height=5 item=dirt` pillars straight up the way a player does: jump, then place a block underfoot at the top of the jump. It needs that many blocks and headroom. Every placed block is remembered per citizen (up to 128, same dimension). Replaced water or plants are not restored.

`dismantle` takes those blocks down again from where the citizen stands, with survival breaking time for the held tool and real drops into its inventory. Blocks that need a tool for drops, such as cobblestone, are refused rather than lost if the citizen holds no suitable tool. Standing on its own scaffold, it breaks the block underfoot when the block below can catch the one-block drop, so it comes down one block at a time. Otherwise it breaks the farthest remembered block within 4.5 blocks that nobody stands on. Blocks out of reach (for example the middle of a long bridge seen from a shore) stay remembered and are reported; walk to them and run `dismantle` again. Blocks someone else broke or replaced are forgotten.

`follow` and `escort` keep within `distance` of the citizen's own King, a citizen of its own kingdom (`citizen:<uuid>`) or a player (`player:<name>`, never a spectator). The target must be loaded in the same dimension within 48 blocks. The watch lasts `steps` attempts and then succeeds, so loop the state to keep going. A scout party is a leader running `explore` and others running `follow target=citizen:<leader uuid>`. `escort` also engages permitted hostiles it can see within `radius` of the escorted target, through the `attack` primitive. `pursue name=Zombie` chases one permitted hostile first seen in line of sight within `range` (up to 64), past `attack`'s 24-block reach, and strikes once close and visible. It rechecks attack permission every step and fails if the quarry escapes the range or unloads. It is still bounded by the runtime's 130-attempt cap.

`assess_threat radius=16 at_least=6` scores the hostiles the citizen can see: 2 per monster and 3 per player, plus 1 each if it holds something, has at least a player's full health (20) or is within half the radius. Templates can use it to choose between fighting, retreating and carrying on. The King's observation has a `threats` line counting monsters in its own line of sight within 24 blocks.

Vehicles, when `gameplay/navigation.json` allows them:

- `mount vehicle=boat|minecart|horse` gets into the nearest free plain boat or raft, rideable minecart, or tamed, saddled adult horse within `radius`. The vehicle must stand where the kingdom may edit, or be the one this citizen placed. Chest boats are not used.
- `mount item=oak_boat x,y,z` (or the remembered position) places a carried boat or raft item on a water surface block with air above, or a `minecart` item on a rail, consuming the real item, then gets in.
- `ride x=..,z=..` in a boat paddles straight there (up to 256 blocks). Vanilla only reads paddle input from a player's client, so the citizen applies the same forward push a player's forward key gives (0.04 per tick), turning at most 5 degrees per tick; the server's normal boat physics do the rest. It fails when it makes no progress for 5 seconds (a shore or obstacle). In a minecart, `ride` waits while vanilla rail physics move the cart (slopes, powered rails) and succeeds when the cart stops or comes within 3 blocks of the optional `x,z`. A cart that never moves fails, since a mob rider cannot push it.
- `dismount` gets out; `pickup=true` then turns the boat or minecart this citizen placed back into its item in the inventory. Other vehicles are never picked up.
- Horses are not tamed or saddled by citizens: taming is a player-only interaction in vanilla. Citizens only ride horses players tamed and saddled and left inside the kingdom's editable area.

`explore` follows a compass direction or a square spiral, with legs 16 blocks apart. Each second it looks at the loaded blocks within 6 blocks horizontally and 3 below to 4 above, and keeps only blocks with an exposed face. It records logs, water, ores, farmland, beds and bells, hazards, and structure blocks only generated structures contain (spawners, trial spawners, vaults, end portal frames, suspicious sand and gravel). It records a `cave` when at least 24 air blocks in that box are out of the sky and more than 4 blocks under the surface (not in the Nether, which is all cave). It records another kingdom's claim, but only when the explorer stands inside it, and a `civilization` feature where it sees another kingdom's citizen or King in line of sight within 24 blocks. Remembered block features in that box that are gone, such as mined ore, are forgotten. A vanished ore or log leaves an `extraction depleted <block>` feature. Caves, routes, cliffs, depleted sites, claims and sightings of people are not rechecked by looking; they only age.

Each kingdom's geography memory holds up to 96 features, merged when the same kind is seen nearby again. When it is full, the oldest and least-seen feature is evicted. Entries not seen for over 7 days are marked stale. The King names places separately, up to 32, and discoveries never evict them:

```json
{"places":{"granary":{"x":120,"y":64,"z":-40,"note":"wheat store"},"old_camp":""}}
```

`""` forgets a place, and forgetting an unknown name rejects the whole decision. The King sees named places and features, with their age, in the `geography` section of its observation. That section is capped at 1500 characters, with places first and then the freshest features.

Kings can tell each other what their own citizens saw:

```json
{"share_geography":{"king":"king_2","kinds":["ore","water","cave"],"limit":16}}
```

Up to 32 of the sender's own sightings of those kinds, freshest first, are copied into the other kingdom's memory as `reported by king_1`, keeping the reporter's age of each sighting. A report never overrides something the receiver saw more recently, and reported features are never passed on again. In messenger mode the two Kings must stand together, as for treaties. The receiver gets an inbox note; both chronicles record it. The sender chooses only kinds and a count, never positions, so a King cannot invent geography; it can, however, decline to share or share selectively.

Self-protection is behavior the King writes: for example an interrupt on `hurt_recently` or `health_below` that runs `retreat`, `eat`, `treat` or `travel` to a remembered shelter, without a strategic request per hit. The only involuntary reflexes are in [SETTLEMENT.md](SETTLEMENT.md#survival-reflexes-survivaljson): stepping out of lava or fire and eating carried food when badly hurt.

`retreat` treats monsters, and any creature the kingdom may attack under server rules and diplomacy, as threats. It goes to the citizen's bed, or else the claim center, when that is loaded, safe, within 48 blocks and away from the threat. Otherwise it uses vanilla's flee-position search. It fails after 60 attempts if it cannot get clear.
## Starter library (optional)

The mod ships ready-made jobs and buildings a King may adopt instead of writing its own:

- Jobs: `farmer`, `field_maker`, `woodcutter`, `miner`, `scout`, `herder`, `hunter`, `shepherd`, `fisher`, `hauler`,
  `guard`, `get_home`, `settle_in`, `crafter` (makes an item for storage), `seed_gatherer`, `rancher` (find two animals, lure them to a pen, breed them), `hold_court`. Most end with the `store` action and sleep at night.
- Buildings: `small_house`, `storage_shed`, `animal_pen`, `farm_plot`, `wall_section`.

`{"adopt":{"farmer":{"crop":"carrots","storage":"granary"},"small_house":{"as":"stone_house","wall":"cobblestone"}}}`
copies entries into the kingdom with the King's values for their parameters; `as` renames the copy. Copies are
validated like the King's own designs, storage values must name a registered storage (or one registered in the same
decision), and hunting jobs need hunting allowed. The King sees a one-line catalog while it has few jobs of its
own and can query `library:NAME` for the full design. Admins edit the library under
`config/artificial-sovereignty/library/` (see [CONFIGURATION.md](CONFIGURATION.md)).

**Plans.** The `plan` field keeps a goal and up to 8 steps across reviews:
`{"plan":{"goal":"bolster defences","steps":["wall","two guards","iron gear"]}}`, then `{"plan":{"done":[1]}}` as steps
finish, `{"plan":{"clear":true}}` to drop it. The King sees it every review with the next open step marked, and sets up
the jobs, assignments and buildings that step needs. A King without a plan is shown two example plans. New and finished
plans are kept in long-term memory.

**Lessons.** `{"lessons":["sheep: lure with wheat, pen first, keep 4"]}` adds up to 3 one-line lessons per decision.
The last 30 are shown at every later review, saved with the kingdom (so a successor inherits them) and written to
long-term memory. This is how a kingdom gets better over days without any training.

**Kings lead, citizens labour.** A King with at least one citizen runs `hold_court` (guard his seat, sleep at night)
when idle, and a labour job (felling, mining, farming, building...) he names for himself is given to a citizen instead, idle ones first.
Server owners can allow it with `rules.kingLabours: true` in `config.json`. A King with no citizens still works.

**Getting past obstacles.** When no path leads to a target, a citizen works its way there like a player: it pillars
up with carried blocks (up to `maxScaffoldHeight`, default 20), digs down, digs through natural ground (never
anything placed by someone, never in another claim or a protected area; on unclaimed land only while `wildernessPaths` is on) with its best tool, and bridges small gaps.

**Default routine.** Anyone without a job (except a King with citizens, see above) runs `settle_in`: fell nearby trees with the
best axe carried, replant, pick up the drops, travel to a remembered forest when none are near, and sleep at night.
It keeps a new kingdom gathering wood between the King's reviews without any model calls. It stops as soon as the King
names a job in `kingBehavior` or `assignments`, and resumes a minute after that job stops. To change what idle bodies do, edit
`library/jobs/settle_in.json` (for example, to a single `wait` state); a deleted file is restored at startup.

`store storage=<name>` (optional `item`, `keep=ID,ID`) walks to a registered storage and puts carried items in,
keeping tools, weapons and armor. `travel nearest=forest` (or `water`, `ore:iron`, `cave`, `farmland`, `structure`,
`settlement`, `extraction`) walks to the closest place the kingdom's explorers have actually seen.

## Gathering, farming and livestock

- `fell_tree` walks to the base of a tree and fells up to 64 connected logs of the same block (8 blocks sideways, 32 up), farthest first and the base last. Each log takes as long as survival breaking with the held tool (hardness and tool speed, one attempt per second) and wears the tool. Real drops go into the inventory and overflow falls at the actor. Logs must touch natural (non-persistent) leaves or wart blocks, so log buildings are refused. The actor works from the base and does not climb, which is a simplification for tall trees. With `clear_leaves=true` it then breaks up to 128 of the tree's natural leaves (within 6 blocks of its logs, the same range vanilla leaves survive in), one paced block per step, for their real loot: saplings, sticks and apples. With `replant=true` it plants the matching sapling from inventory on the base block; the action fails if no sapling is carried or the ground is unsuitable. Crimson and warped stems are felled but not replanted. One sapling does not regrow 2x2 trees such as dark oak. Trees with more than 64 logs are felled only up to the 64 nearest the base, leaving the rest standing. Without coordinates the nearest log is used even if it belongs to a building or a bare stump, in which case the action fails; pass x,y,z or a remembered log to choose the tree.
- `plant_sapling` plants any item in the saplings tag (including azalea and mangrove propagule) where it can survive.
- `select_tool` compares the held item with every inventory stack for one block and holds the fastest one that can harvest it, or that is faster than a hand for blocks that need no tool. It fails if nothing is suitable or the held item cannot be put away. Efficiency counts (level² + 1 added to the tool speed, as vanilla does), and a tool with 5 or fewer uses left is only chosen when no healthier suitable tool is carried.
- `harvest_plant` picks sweet berries at age 2 or above using the vanilla harvest loot table and leaves the bush at age 1. It replants cocoa and nether wart from their own drops. It cuts sugar cane, bamboo or cactus one paced segment per step from the top down, keeping the bottom block, and breaks melons and pumpkins (the stem stays). Wheat, carrots, potatoes and beetroot still use `harvest`.
- `breed` feeds the nearest adults of a species that are ready to breed, consuming one real food item each from inventory (any item the animal accepts; the held item is not used), and succeeds once two are in love. Love lasts 30 seconds, so a slow second approach can let the first animal cool down. Vanilla AI then spawns the baby. It fails without enough food or two ready adults.
- `shear` needs shears in the main hand, shears one woolly sheep and wears the shears. Wool drops beside the sheep; follow with `collect_items item=white_wool` (or the colour).
- `milk` turns one empty bucket from inventory into a milk bucket at an adult cow or mooshroom. Goats are not supported.
- Eggs: chickens lay egg items on the ground, so use `collect_items` with `item=egg`, `blue_egg` or `brown_egg` (chicken variants). Leads, lures, feeding young animals and hunting are described in [FARMING.md](FARMING.md).
- `breed`, `shear`, `milk` and `feed_animal` only work on animals standing where the kingdom may edit. `lure`, `leash` and `hunt` also work on unclaimed land outside protected areas.

The King's observation includes a `food` section. It lists bread and other food (any item with food properties) carried by the King and loaded citizens, the daily bread upkeep for the whole population, and how many days the known bread would last if it were all shared. Upkeep is paid from each citizen's own bread or a nearby King, so the runway figure is an estimate. Unloaded citizens are counted as unknown, not as having no food.
## Tasks and departments (optional)

The King may keep a task board and define departments, or ignore both. Nothing is created by default.

- `"tasks"` decision field: a list of up to 32 orders. An upsert `{id, description, department?, priority 0-9 (default 5), requires?, dependsOn?, deadlineDay?, assignee?, template?, args?}` replaces the task with that id (a closed task reopens; a claimed one stays claimed unless reassigned to someone else). `{"op":"cancel","id":..}` and `{"op":"release","id":..}` cancel or unclaim. At most 128 open/claimed tasks; the 64 most recent closed tasks are kept unless an active task depends on them. Unknown dependencies and dependency cycles reject the whole decision. Statuses: open, claimed, done, failed, cancelled.
- Tasks also accept `slots` (1-8, default 1): that many citizens may hold the task at once, each finishing their own share; it closes when the last holder finishes and fails only if every holder failed. `reserve` names a registered storage: the task's `requires` items are held there for the claimant (renewed every kingdom pass, minus what the claimant already carries), so other workers' `haul` and build fetches leave them alone. Shortfalls are shown as the task's unmet items. A claimed task is readable in templates as `${task.id}`, `${task.description}` and `${task.<arg>}`.
- `"departments"` decision field: `{name: {members, officers?, permissions?, workerQuota?, defaultTemplate?, roles?, roleOf?, shifts?, budget?, emergencyTemplate?}}`, or `null` to dissolve. Members must be living citizens (never the King), a citizen belongs to at most one department, officers must be members. Permissions are a closed set: `assign_idle`, `release_missing`, `report`, `assign_tasks`, `distribute`, `request_assistance`, `respond_emergency`. They gate only `manage_department` and grant no server or operator power.
  - `roles`: up to 8 `{"name":{"permissions":[...],"template":"id"}}`; `roleOf` maps members to roles. A role's permissions are granted to its members for `manage_department`, as for officers; its template is what `distribute` assigns.
  - `shifts`: up to 4 `{"from":0,"to":12000,"template":"id"}` day-time windows (0 = sunrise, wrapping past midnight when to < from). The active shift's template replaces `defaultTemplate` for `assign_idle`, which also moves members still on another shift's template.
  - `budget`: up to 8 `{"item":count}` daily withdrawal limits. A member's `haul` from a registered storage, or `transfer_items direction=take` at a registered storage's position, fails with a reason once the department has taken that many of the item today. Only items actually gained count. Other ways of emptying a chest are not limited.
  - `emergencyTemplate`: what members switch to during an emergency (see below).

| Action | Arguments / effect |
|---|---|
| claim_task | Claims the highest-priority open task the actor may take: task department is the actor's or none, assignee is the actor or none, every dependency is done, and the named template exists. Ties go to the earlier deadline, then the lower id. Keeps a task already held (one per citizen). If the task names a different template, the actor switches to it and starts at its initial state on the next tick. Fails when nothing is claimable. |
| finish_task | outcome=done/failed, optional note (120 chars); closes the actor's task. Failures go to a short recent-failures list. |
| manage_department | The actor must be an officer (or hold a role granting the permission), and acts only on its own department. `operation` is `round` (default), `distribute`, `request_assistance`, `respond_emergency` or `stand_down`. A round runs each part its permissions allow: `assign_tasks` hands open department tasks to idle members (switching them to the task's template); `assign_idle` assigns the active shift's or default template to idle members (no template, or stopped), never the officer itself, until `workerQuota` members are running it; `release_missing` frees claimed tasks whose holder is no longer in the kingdom; `report` stores open, claimed, failed, overdue and idle counts, the items active tasks require that neither the officer nor the department's storage holds, and members with problems (hungry, homeless, stuck, failed, stopped). `distribute` gives each member its role's template. `request_assistance` (optional `department`, `note`) leaves a note in the King's inbox and that department's request list and brings the King's review forward; one request per department per 1200 ticks. `respond_emergency`/`stand_down` set the department's emergency. |

The King's observation gets a "tasks and departments" section: status counts, overdue tasks, tasks blocked by unfinished dependencies, tasks naming unknown templates, task holders and unmet reservations, recent failures, kingdom variables, emergencies, shared-template offers, and for each department its members, roles, idle count, quota, budget use, variables, assistance requests and last report.

### Emergencies

`"emergency":{"active":true,"reason":"raid"}` declares a kingdom-wide emergency and `{"active":false}` ends it. `{"auto":true}` lets the server start one by itself when a citizen is hurt by an attacker inside the claim; an automatic emergency ends after 2400 quiet ticks, a declared one only when the King or an officer ends it. An officer with `respond_emergency` can raise or stand down its own department's emergency with `manage_department`. While either applies, members of departments with an `emergencyTemplate` switch to it, and their previous template and arguments are restored when it ends, unless the King or an officer reassigned them meanwhile. Departments without one keep working; templates can still react with `check_condition condition=emergency`. Each switch and each start or end is logged as an `emergency` event.

### Delegation

`delegate` is accepted only from the King or from an officer of the target citizen's department, and the target must be a living citizen of the kingdom with a different template. A citizen delegated within the last 1200 ticks cannot delegate onward (loop guard), and an actor may delegate at most 4 times per 1200 ticks. Rejections fail the state with a reason starting `delegate rejected:`.

### Shared work targets

`mine_block`, `harvest`, `harvest_plant`, `fell_tree` and `furnace` claim their target block for 1200 ticks (renewed while working). Another worker aiming at a claimed block fails with a reason naming the holder, so templates can `find_block` again. Claims are released when the action finishes or the worker dies, and are not saved.

Limits:
- `requires` and `args` are planning notes. Nothing consumes them, and they are not substituted into template arguments.
- A failed or cancelled dependency blocks its dependents until the King replaces or cancels them.
- "Missing" means dead, that is, removed from the kingdom roster. An unloaded citizen keeps its claim.
- Reservations only stop other workers' `haul` and build fetches inside this mod. Players, hoppers and `transfer_items` can still take reserved items, and holds are kept in memory, so they are rebuilt on the first kingdom pass after a restart.
- Department budgets count withdrawals by `haul` and `transfer_items` only, and reset at the start of each in-game day.
- `at_war` reflects only this kingdom's own war declarations, and `storage_has` uses the last count, not a live scan.
- Reassigning a worker with `assignments` does not release its task; use the `release` op.
- Templates and departments are resolved when a task is claimed, so one decision can create a template, a department and tasks together.
- `claim_task` records the task id on the citizen (`taskId`) as a convenience mirror. The board's claimant is authoritative, and a King or officer release can leave the mirror stale.
- An empty board makes `claim_task` fail. Like any action failure, that logs an event and can bring the King's next review forward, at most once per 200 ticks per citizen and never sooner than 2400 ticks (two minutes) after the King's last model request. A finished behavior pulls the review forward under the same spacing. Templates that poll for tasks should wait between claims.
- The observation lists claimed tasks whose claimant has died. Tasks with no department can only be reopened by the King's `release` op.
