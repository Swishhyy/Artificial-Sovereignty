# Implementation tracker

Status: `[ ]` pending · `[~]` in progress · `[x]` implemented and verified · `[!]` blocked externally · `[?]` implemented, awaiting live verification.

Rebuilt on 2026-12-19 from a requirement-by-requirement audit of `integration/wave-2` (abdcadb) against the directive. Code that exists, is reachable at runtime and has unit tests is `[?]`: nothing new has been played in a client or run long with a real model yet. `[~]` items were partial or missing in the audit and are being implemented in wave 3 (branches `feature/w3-*`).

Order of work (per the user, 2026-12-19): finish all code first, then one comprehensive test pass (smoke scenarios, live model sessions, client checks, benchmarks).

## 1. Foundation and reliability

- [?] Inventory dup/deletion, transactions for physical transfers, trading exploits
- [?] Broken assignments, invalid state machine recovery, infinite behavior loops
- [?] Broken movement, unbounded path retries
- [?] Corrupted saves, save format versioning + migration, rotating backups, corruption recovery from valid backups, never overwrite corrupt save with empty
- [?] Dimension transitions; unloaded entities never treated as dead
- [?] Stale async responses, races, invalid model responses
- [?] Provider budget accounting, outage must not reset civ
- [?] Config reloads, shutdown handling, singleplayer world switching, dedicated server, client reconnect
- [~] Resource accounting, block placement dup, crafting/furnace exploits — wave 3: No systematic audit artifact or regression tests per crafting/furnace/smith path proving no dup on failed insert (e.g. output produced when inventory full). Add tests in CraftingKnowledgeTest for full-inventory outcomes
- [~] Entity dup, invalid entity refs, duplicate Kings, duplicate citizen identities — wave 3: No detection of a second King entity (e.g. after backup restore an orphaned tagged King remains while state spawns another) and no check that the same citizen UUID is not listed in two kingdoms/twice in workers. indexEnt
- [~] Diagnostics explaining recovery — wave 3: Not shown in admin panel (world/admin has no recovery field) or in /sovereignty status; when the mod goes inactive because no backup loads, status() does not say so. Add a recovery/inactive line to status() and an AdminS
- [~] Save/reload inconsistency, interrupted actions recover safely — wave 3: Timeout/retry/cooldown counters, journeys, felling plans, combat state and Block/Item/Bed reservations are transient (documented); a mid-haul or mid-build worker restarts the step without reconciling items already taken.
- [~] Excessive disk ops, main-thread blocking — wave 3: appendEvent does a synchronous Files.writeString (EventJournal.append) on the server thread for every event, and journals grow without bound; full pretty-printed serialize on every save() call. Route journal appends thro
- [~] Failed decision cannot partially apply — wave 3: After 'validated=true' DecisionExecutor mutates offers, blueprints, membership, objective, template publish, assignments, government, recruit, then runs appliers; an applier or recruit throwing at that point leaves earli

## 2. State machine engine

- [?] Named states; success/failure/conditional/timed transitions; retry limits; cooldowns; failure recovery
- [?] Interruptible actions; priority interrupts
- [?] Blackboard variables; local worker memory
- [?] Conditions: health, hunger, inventory, enemy
- [?] Parameterized templates (crop, field, storage, reserve, working hours, retreat location)
- [?] Template versioning; rollback
- [?] Deletion/retirement without invalid states
- [?] Protections: circular task deps, oversized graphs, unbounded variables, excessive action rates
- [?] Operations: create, save, name, revise, replace, assign, retire, delegate
- [~] Bounded resource queries; entity/location/item/task references — wave 3: No primitive to query or bind a task/storage count into a variable (e.g. count of item in a registered storage, the held task's id/args), and no generic entity reference beyond hostiles/king/nearest_player. Add check_con
- [~] Compare success/failure rates, completion times, resource consumption/production, idle time, nav failures, death rates, bottlenecks — wave 3: No item consumed/produced counters, no navigation-failure counter, no deaths per template, no true idle time, only one prior revision kept and no side-by-side comparison of two templates/versions. Add WorkReport fields i
- [~] Protection: duplicate work assignments — wave 3: No detection when templates make several workers target the same remembered block/crop/furnace (harvest, mine_block, furnace, fell_tree are unreserved). Extend BlockReservations to mine_block/harvest/fell_tree/furnace ta
- [~] Protection: invalid references/arguments — wave 3: Primitive arguments (item IDs, block IDs, required keys, numeric ranges, template IDs in delegate) are not validated at publish time; errors surface only as runtime FAILURE. Add a per-primitive argument schema in Primiti
- [~] Structured validation feedback detailed enough to self-correct — wave 3: Runtime action failures lose their reason: WorldActions.perform and ActionRegistry dispatch catch IllegalArgumentException and return bare FAILURE; action_failure event only lists action+args. Carry the exception message
- [~] Nested behavior; reusable subroutines — wave 3: Add a 'call' primitive (template=<id>, args) that pushes the current template/state onto a bounded per-citizen call stack (depth <=4) and runs the subtemplate until STOP, then resumes with SUCCESS/FAILURE; validate at pu
- [~] Shared department memory; kingdom-wide shared knowledge — wave 3: Add scope to set_var/var condition (scope=self|department|kingdom) backed by bounded Blackboards on Department and KingdomState (e.g. 32 vars each), persisted; ${dept.name}/${kingdom.name} references; King-visible in obs
- [~] Conditions: time, weather, equipment, supply, construction progress, nearby citizens, territory, diplomatic, emergency — wave 3: Add check_condition cases: time (from/to day ticks), weather (clear/rain/thunder), equipped (item/slot incl. armor), storage_has (storage,item,count), project_complete / project_progress (project,at_least percent), citiz
- [~] Protection: recursive delegation loops — wave 3: Track per-citizen delegatedBy/lastDelegatedTick; reject delegate that targets the citizen who delegated to the actor within N ticks, limit delegations per citizen per minute, and record delegate_rejected notices
- [~] Operations: duplicate, share, compare, inherit — wave 3: Extend TemplatesField with copy {"new_id":"source_id"}, share {"king":id,"templates":[...]} (delivered as correspondence/treaty attachment the receiver may adopt), compare [idA, idB] (returns WorkReport summaries into kn
- [x] Protection: infinite subroutine recursion

## 3. Tasks, management and delegation

- [?] Persistent tasks: create, assign, ownership, priorities, requirements, dependencies, deadlines, cancel, complete, fail, reassign, report
- [?] Departments and management roles (officers)
- [?] Never operator privileges
- [?] Worker quotas; group/squad membership
- [~] Task delegate — wave 3: Officers cannot create, assign or hand tasks to members. Add officer permission 'assign_tasks' and manage_department operation that sets assignee for open department tasks to idle members
- [~] Officer deterministic behaviors: assign templates, reassign idle, monitor citizens, report shortages/failures — wave 3: Monitoring is counts only (no stuck/stopped worker detection or per-member status); shortages compare against officer inventory only, not storage; distribute jobs uses one default template only
- [~] King-defined authority; role permissions — wave 3: Permissions are per department, not per role/officer; no ranks or role definitions. Add 'roles' {name:{permissions}} and per-member role mapping in DepartmentOrder
- [~] Permission boundaries between departments — wave 3: delegate primitive (SovereigntyGame.perform) lets any citizen reassign any other citizen regardless of department or officer status. Restrict delegate to officers of the target's department (or the King) and reject other
- [~] Task reserve — wave 3: Add task 'reserve':true causing ItemReservations against registered storage for requires on claim, released on finish/cancel; report unmet reservations
- [~] Group tasks — wave 3: Add Task.workers (max N) / 'slots' field so several claimants share one task, group completion rules, and finish by last member; officer coordination via manage_department
- [~] Officer behaviors: distribute jobs, coordinate group tasks, request assistance, respond to emergencies within delegated authority — wave 3: Add permissions/operations: distribute (map task->member or role templates), request_assistance (posts a help request to King inbox / another department, triggers early review), respond_emergency (switch members to a Kin
- [~] Department budgets; resource quotas — wave 3: Add Department.budget {item:count} and resourceQuota enforced by haul/transfer_items from registered storage (deny withdrawals beyond quota per day), reported in department summary
- [~] Work shifts — wave 3: Add Department.shifts [{from,to,template}] applied by manage_department, plus check_condition time so templates can model hours
- [~] Emergency overrides — wave 3: Add 'emergency' decision field (on/off, emergencyTemplate per department) and an automatic trigger (raid/hostiles in claim), which preempts assigned templates and restores them afterwards; expose check_condition emergenc

## 4. Navigation and exploration

- [?] Recalculation, stuck detection, timeouts, alternative routes, obstacle avoidance
- [?] Lava/fire/cactus avoidance, dangerous terrain
- [?] Return home / storage
- [?] Persistent geography: forests, water, ore deposits, farmland, villages, dangerous regions
- [~] Long-distance travel — wave 3: Capped at 512 blocks and only through already entity-ticking chunks (Terrain.active); aims at surface column only (ignores y, wrong under roofs/in Nether). Needs either chained multi-leg travel beyond 512 or a documented
- [~] Waypoints and multi-stage planning — wave 3: travel accepts only a single destination (List.of(destination)). Add route=x,z;x,z;... / places=a,b,c to travel (reuse PatrolRoute parsing and Journey legs) so non-military citizens can follow multi-stage routes; no plan
- [~] Door/gate routing — wave 3: Citizens do not open/close doors or fence gates while pathing. Add a navigation hook in WaypointDriver/navigate that opens a door/fence_gate the current path node crosses (mayEdit or own-claim/permitted check) and closes
- [~] Ladders, stairs, water traversal, swimming — wave 3: No ladder climbing; with the brain tick cancelled, villagers likely do not float/swim (vanilla Swim behaviour lives in the brain). Need a per-tick float/jump-in-water step for controlled citizens, ladder-aware movement (
- [~] Safe drops, cliff detection — wave 3: No explicit cliff/drop-height check of waypoint candidates or between hops, no fall-damage evaluation, no 'cliff' FeatureKind. Add drop-height check in WaypointDriver candidate filtering and record cliffs as DANGER featu
- [~] Mob threat evaluation — wave 3: Binary presence only: no threat scoring (count, type, health, armed, distance) available to templates or the King. Add check_condition condition=threat_level / hostile_count with at_least, and summarize nearby threats in
- [~] Follow, escort, pursue, retreat — wave 3: No generic follow/escort of an arbitrary citizen, King or player over time (follow_leader is squad-only and one-shot; move_to targets are single navigations, 64-block limit). Add follow target=citizen:<uuid>|king|player:
- [~] Persistent geography: caves, structures, routes, extraction sites, construction sites, storage, neighbouring civs, portals — wave 3: No CAVE, STRUCTURE (village/ruin/temple blocks), ROUTE or EXTRACTION_SITE FeatureKinds; no record of successful travel routes; neighbouring civ settlements not recorded from sight of their King/citizens. Add FeatureKind
- [~] Geography only from legitimate observation/communication; no omniscient scanning; aging/invalidation — wave 3: Communication path missing: send_message/Correspondence/treaties never transfer geography between kingdoms. Add a share_geography option (e.g. in send_message or treaty terms) that copies selected features with source='r
- [~] Scouts / exploration parties — wave 3: No party movement for non-military groups and no scout report back flow beyond the shared geography memory. Could be satisfied by allowing follow_leader for department/party leaders or a generic follow (see follow item);
- [~] Safe bridge building and temporary scaffolding (when permitted) — wave 3: Add primitives e.g. bridge (direction/length, item=block, requires mayEdit and carried blocks, places one block per step over air/water, reports refusal on lava) and scaffold (pillar up/down with carried blocks, removes
- [~] Boats, horses, minecarts via legitimate mechanics — wave 3: Add primitives mount (nearest owned/unclaimed boat, minecart or tamed saddled horse within radius; place carried boat/minecart item on water/rail), dismount, and travel mode=boat|rail|horse using vanilla vehicle control;

## 5. Resource gathering and survival

- [?] Tree identification, harvesting, replanting
- [?] Ore extraction
- [?] Transport and storage delivery
- [?] Real tool requirements, hardness, correct drops, durability
- [?] Inventory capacity
- [?] Protected areas and claims
- [?] Registry-driven gathering of dirt, sand, gravel, clay, stone, wood, wool, coal, iron, copper, gold, redstone, lapis, diamonds, emeralds, others
- [~] Sapling collection — wave 3: No leaf clearing/waiting for decay; saplings only obtained if leaves decay near the actor within collect range. Add optional clear_leaves=true to fell_tree (breaks attached natural leaves with real loot table) or a dedic
- [~] Tree farm management — wave 3: No notion of a managed plot (sapling grid, growth checks, bonemeal). Acceptable as King-composed behavior, but no check_condition for sapling/tree growth (e.g. condition=block with tag) and no 'tree farm' site record.
- [~] Depletion recognition and alternative resource selection — wave 3: No per-site depletion counters or 'depleted' state visible to the King; alternatives rely on King re-deciding. Add extraction-site records with yield/remaining-estimate and a depleted flag in the geography section.
- [~] Tool selection, replacement and durability — wave 3: Durability is invisible: WorldActions.describe and observations report only item counts (no getDamageValue/getMaxDamage use anywhere). Add durability to citizen inventory reports, check_condition condition=tool_durabilit
- [~] Mining lighting (torches) — wave 3: No automatic lighting in mining primitives and no light-level check. Add light=true option to tunnel/staircase primitives placing carried torches every N blocks, and check_condition condition=dark (light level below N).
- [~] Real mining speed — wave 3: mine_block ignores tool speed and caps at 15 attempts (obsidian is far too fast, shovel vs hand identical). Switch WorldActions.mine to GatheringSupport.breakAttempts.
- [~] Enchantments — wave 3: Efficiency not applied to break timing (select_tool doc says ignored); smith refuses enchanted inputs; no enchanting primitive.
- [~] Underground mining: safe staircase mining, tunnels, branch mining — wave 3: Add primitives mine_tunnel (direction, length 1-64, height 2, one block per step, collects drops), mine_staircase (direction, depth, 1-down-per-1-forward with headroom), branch_mine (main length, branch spacing/length),
- [~] Cave exploration — wave 3: Add explore mode=cave (move_to-based hops along air pockets below the surface within loaded chunks) and record CAVE/ORE features underground.
- [~] Mining hazard handling — wave 3: Before breaking, check adjacent lava/water/falling gravel/sand above and refuse or report (and optionally place a carried block to seal). Add to mine_block and future tunnel primitives.
- [~] Site abandonment — wave 3: Add extraction sites (e.g. a 'sites' decision field or FeatureKind with status active/depleted/abandoned) so the King can mark/abandon sites and templates can reference them.

## 6. Farming and livestock

- [?] Field creation and soil prep (hoe tilling)
- [?] Food delivery
- [?] Shortage detection
- [?] Crops: wheat, carrots, potatoes, beetroot
- [?] Collect eggs, milk, shear, wool, animal products
- [~] Seed management, replanting, seed reserves — wave 3: No kingdom-level seed reserve tracking or reporting (seeds not separated in food/storage sections); add a seed line to FoodSection (wheat_seeds, beetroot_seeds, carrot, potato, melon/pumpkin seeds carried + last storage
- [~] Growth monitoring and harvest scheduling — wave 3: mature filter only covers CropBlock (not cocoa, berries, nether wart, stems); no crop-age/maturity count per field; add check_condition condition=mature (any ageable plant) and a field ripeness count
- [~] Crop rotation, multiple fields — wave 3: Add a 'fields' decision field (named boxes with crop) + observation 'fields' (tilled/planted/mature/empty counts per field), enabling rotation and multi-field management by template argument
- [~] Crops: sugar cane, pumpkins, melons, cocoa, bamboo, cactus, sweet berries, mushrooms, others — wave 3: No explicit support/testing for mushroom farming conditions, glow berries, kelp, torchflower/pitcher, chorus; place_block planting not documented as the crop-planting path; find_block mature only for CropBlock
- [~] Livestock: locate animals — wave 3: Add find_entity (species, radius) storing a target, and/or record animal herds in geography FeatureScanner
- [~] Livestock: build enclosures — wave 3: interact open/close must accept FenceGateBlock; no pen awareness
- [~] Livestock: feed, breed — wave 3: No feeding babies to speed growth or general feeding; add operation to breed or 'feed_animal' primitive
- [~] Configurable food/nutrition systems while default bread economy stays — wave 3: Add optional nutrition config (e.g. food.json: acceptedUpkeepFoods with nutrition values, default bread-only) and let eat item=<food> and reconcileUpkeep pay with other foods when enabled
- [~] Track reserves, consumption, runway, future shortages — wave 3: Excludes storage chest food; no measured consumption history or projected shortage date accounting for production
- [~] Hydration evaluation — wave 3: Add check_condition condition=hydrated (x,y,z farmland; reads FarmlandBlock MOISTURE>0 or water within 4) and/or interact till reporting 'unhydrated'
- [~] Irrigation planning, bucket use, water placement — wave 3: New primitive use_bucket operation=fill|empty at remembered x,y,z (fill from water source, place water into air/farmland-adjacent hole, respect mayEdit, swap bucket<->water_bucket physically); optional knowledge of 9x9 h
- [~] Production reporting and historical yields — wave 3: Record per-day harvest output (item->count) in KingdomState from harvest/harvest_plant/shear/milk/collect egg successes; render 'production' observation with last N days and averages
- [~] Crop destruction recovery — wave 3: With a fields registry, the periodic check reports destroyed/untilled cells and raises an early review (like housing_lost); templates re-till/replant
- [~] Livestock: attract with items, lead with leads — wave 3: Primitives 'lure' (holds breeding food, steers target animal's navigation toward actor within range) and 'leash'/'unleash' (consumes/returns a real lead, attaches to actor, tie to fence)
- [~] Livestock population management — wave 3: 'livestock' observation section (counts by species near claim/places, adults/babies) and culling via permitted hunting
- [~] Hunting when permitted — wave 3: Admin rule (e.g. rules.allowHunting / world flag) and mayAttack extension for Animal inside own claim or unowned; attack name=species or new 'hunt species=' primitive; meat/leather drops via real kill
- [~] Fishing with rods — wave 3: 'fish' primitive: held fishing_rod, near water, timed wait then roll vanilla fishing loot table (BuiltInLootTables.FISHING) with rod wear

## 7. Population and housing

- [?] Recruitment: 5 bread, dedicated bed, safe sleeping location, bed light >=5, capacity
- [?] Bed validation: both halves, dimension, reachable, support, unobstructed, lit, unassigned, unoccupied, hazard-free
- [?] Optional roof, enclosure, interior space
- [?] Bed reservation, reassignment, damage detection, homeless status
- [?] Fatigue and sleep recovery
- [?] Optional characteristics: experience, skill, proficiency, morale
- [~] Housing shortage reporting, replacement housing requests — wave 3: No explicit shortage metric vs. planned population or 'request housing' channel (e.g. auto task on board); could add shortage count and auto-create a task in TasksField board
- [~] Sleeping schedules — wave 3: No time-of-day condition; add check_condition condition=night (or time_between) so templates can schedule sleep
- [~] Emergency shelter behavior — wave 3: No designated shelter place or kingdom-wide alarm; could add retreat place=<named place> and a military/civic alarm flag
- [~] Optional entrance and hazard distance — wave 3: housing.json: requireEntrance (door/opening reachable from room interior air to outside) and hazardRadius (1-8) passed through BedRequirements
- [~] Injured citizen treatment, basic medical assistance — wave 3: 'treat' primitive (approach injured own citizen, consume real food/potion/golden apple to heal) and injured list in 'citizen condition' section; check_condition health_below already exists for self
- [~] Optional characteristics: loyalty, preferences, personal history, aging, natural mortality — wave 3: Add optional CitizenState fields (bornDay, loyalty, preferences, short history) behind housing.json flags; aging-based natural mortality setting (lifespanDays, default off); render in 'citizen condition'

## 8. Crafting and technology

- [?] Real recipe system: shaped, shapeless, item tags, substitutions, wood variants
- [?] Physical crafting table, furnace, blast furnace, smoker
- [?] Stonecutter and smithing table
- [?] Armor crafting/equip, weapons
- [?] Upgrades, netherite
- [?] Knowledge queries: materials for X, tools to harvest X, recipes using X, workstation required
- [~] Multi-stage recipes, dependency/availability queries — wave 3: No recursive dependency tree or 'craftable now with these inventories' query; add 'requires:ITEM' (expanded tree) and 'craftable:' against King/storage inventory
- [~] Shields, bows, arrows — wave 3: No off-hand equip so shields cannot be used; add equip slot=offhand and blocking in Engagement
- [~] Knowledge query: equipment available — wave 3: No kingdom-wide equipment summary for non-squad citizens; add 'equipment:' query or section listing tools/armor/weapons across loaded citizens and storage
- [~] Recipe discovery — wave 3: Optional per-kingdom known-recipes set (unlocked on obtaining ingredient, like vanilla recipe book) gating craft; or document as not applicable
- [~] Remainders, containers, damaged equipment, components — wave 3: Return remainders (buckets, bottles) to inventory; allow component/damaged inputs by slot-exact stack transfer instead of ordinary-only counts
- [~] Anvil, grindstone, enchanting table, brewing stand, loom, cartography table, composter, others (campfire) — wave 3: Primitives: anvil (repair/combine/rename), grindstone (repair/disenchant), enchant (lapis + levels source needed), brew (brewing stand container like FurnaceWork), loom, cartography, compost (composter level/bonemeal), c
- [~] Repair, enchanting, potion brewing — wave 3: See station primitives above; repair via grid special recipe support or anvil

## 9. Construction and settlement

- [?] Rotation and mirroring
- [?] Estimation and requirement lists
- [?] Multi-worker construction
- [?] Material delivery
- [?] Progress tracking
- [?] Interruption recovery
- [?] Repair
- [?] Prevent building inside entities / suffocation
- [?] Prevent destroying protected structures
- [?] Prevent duplicating materials
- [~] Parameterized blueprints — wave 3: Blueprints are fixed block lists with no parameters (e.g. width/height/material slots). Add optional blueprint 'params' (named integer/material variables) that the 'projects.create' and 'build' args fill in, expanded dur
- [~] Site reservation — wave 3: No footprint reservation: two projects may overlap or a project may cover storage/beds. Reject projects.create whose footprint overlaps another project's footprint or a registered storage/housing bed in ProjectsHandler.
- [~] Build order and structural support checks — wave 3: Order is implicit (whatever is supportable, list order); canSurvive does not cover gravity blocks (sand/gravel) or floating blocks. Prefer lowest-y open positions and treat FallingBlock items as needing a solid block bel
- [~] Revision — wave 3: No in-place revision of a running project. Add projects 'revise':{id, blueprint} that swaps the design while keeping site, storage and placed blocks counted by survey.
- [~] Demolition — wave 3: Add a 'demolish_project' primitive (or projects 'demolish') that mines the project's placed blocks top-down with real drops into inventory/storage, respecting mayEdit.
- [~] Expansion (structure and settlement) — wave 3: No notion of extending an existing structure (adding a wing to a project) or settlement growth plans; covered only by new projects/radius changes.
- [~] Structure ownership and purpose assignment — wave 3: No purpose/owner on projects. Add optional 'purpose' (text label e.g. barracks/market) and 'owner' (citizen UUID or department) to projects.create, shown in the construction section.
- [~] Building types: houses, farms, storage, workshops, roads, bridges, walls, towers, gates, mines, barracks, markets, government buildings, palaces, custom — wave 3: Blueprint size limits make roads, long walls, bridges and palaces impossible as one project; doors/beds/gates (two-part blocks) are excluded from projects (Sites.singleBlockItem); no mine/tunnel primitive. Add a line/pat
- [~] Prevent unsupported blocks / impossible structures — wave 3: Gravity blocks and positions that can never be supported or reached are not detected up front; add a static support check at project creation (every non-ground placement must connect to another placement or existing soli
- [~] Redstone interactions (levers, buttons, doors, etc.) — wave 3: Levers, buttons, trapdoors, fence gates, pressure plates are not supported. Extend interact with operation=toggle for LeverBlock/TrapDoorBlock/FenceGateBlock and press for ButtonBlock, with mayEdit check.
- [~] Scaling — wave 3: Add an integer 'scale' (1-3) on projects.create/build that repeats each placement as a cube, re-checked against the 256-block and claim limits.
- [~] Composition (combining blueprints) — wave 3: Allow a blueprint to include other blueprints with offset+orientation ('parts':[{blueprint,x,y,z,rotation}]) flattened at publish time with the existing caps, or let projects group several sub-projects.
- [~] Material substitution — wave 3: Add optional 'substitute':{"oak_planks":"spruce_planks"} on projects.create (validated as single placeable blocks) applied when copying the blueprint into ConstructionProject.
- [~] Foundation planning, terrain analysis, terrain leveling — wave 3: Add a site survey in the 'construction' observation (ground height range, obstructing/air-below counts over the footprint) and a 'clear_site'/'level_site' primitive that mines obstructing blocks and fills gaps under the
- [~] Scaffolding (incl. preventing infinite scaffolding) — wave 3: High positions out of reach simply stall. Add bounded temporary scaffolding: builder places carried scaffolding/dirt pillar (max N per project, tracked in ConstructionProject.temporary) and removes it on completion.
- [~] Settlement planning: districts, zones, roads, lots, infrastructure connections, construction boundaries — wave 3: Add a 'zones' decision field (named rectangles with a purpose: district/lot/road/no_build) stored per kingdom, rendered in observation, and enforced in ProjectsHandler (projects must fall in a build-permitted zone; no_bu
- [~] Multiple settlements, outposts, extraction camps — wave 3: Add secondary claims ('outposts' field: named center+small radius, counted against an admin cap like maxOutposts in config) and make Sites.inClaim/mayEdit check any of the kingdom's claims.
- [~] Prevent blocking exits — wave 3: Reject placements that fill the air in front of a door or a bed's standing space, or that enclose a citizen (path check from builder to claim center) in BlockPlacer.

## 10. Inventory, logistics and economy

- [?] Storage locations, ownership, container categories
- [?] Inventory index, invalidation, distributed storage
- [?] Reservations (incl. invalid reservations)
- [?] Handle destroyed containers, unloaded containers
- [?] Handle dead haulers, interrupted transfers, full inventories
- [?] Trade: dynamic offers, buying/selling
- [~] Material requests, delivery/pickup tasks, hauling jobs — wave 3: No structured material request object. Add task kinds or a 'requests' field (item, count, destination storage/project) that auto-surface as claimable haul tasks.
- [~] Shortages/surpluses — wave 3: No comparison of indexed storage totals versus open project/contract needs. Add a 'shortages' line in the storage section: per item, needed by projects minus indexed totals.
- [~] Handle stolen resources / player-modified inventories — wave 3: No detection/attribution: a drop between visits is not flagged. Compare new count to expected (last count plus logged transfers) and append a 'storage' event when items vanish unexpectedly.
- [~] Handle cancelled projects — wave 3: Materials already hauled for the project stay wherever they are; no hand-back. Acceptable but undocumented; optionally release reservations for the cancelled project.
- [~] Negotiated rates — wave 3: No structured counter-offer. Add a 'propose_trade' in diplomacy/treaties with give/receive quantities that the other King accepts, executing a Barter on acceptance.
- [~] Trade history — wave 3: Events record offer ID only (no quantities/partner totals) and there is no trade history section. Log full exchange and render a 'recent trades' observation.
- [~] Supply/demand observations — wave 3: No demand signals (unfilled offers, contract completions counts across kingdoms). Add offer acceptance counts to the offers listing.
- [~] Trade contracts and delivery contracts — wave 3: King-to-King contracts with delivery terms do not exist. Extend contracts with an 'for':'king:<id>' audience fulfilled via the trade/haul path.
- [~] Resource currencies / optional money — wave 3: No money. Add an optional admin-enabled currency item (config 'currencyItem') used by offers/tax/contracts; keep physical items, no virtual balance.
- [~] Sanctions — wave 3: No non-hostile embargo. Add relationships stance or offers option 'embargo' list that refuses trades without declaring hostility.
- [~] Capacity reporting — wave 3: Record free slots (empty slot count) in StorageSite at each visit and show 'N free slots' in the storage summary.
- [~] Transaction tracking — wave 3: Append a bounded 'logistics' event (who moved what from where to where) in HaulAction/StorageAccess.take, and keep a small per-storage in/out ledger.
- [~] Transport routes — wave 3: Add named routes (reuse places waypoints) and let haul use travel through waypoints for long-distance delivery between distant storages.
- [~] Supply chains and production dependencies — wave 3: Expose recipe inputs per wanted output in observation (from knowledge catalogue/recipes) or a 'production' section linking project shortages to required raw materials.
- [~] Production/consumption statistics and historical reports — wave 3: Keep a bounded daily snapshot of indexed totals (e.g. last 7 days) per kingdom and render daily deltas in observation/admin view.
- [~] Caravans and trade routes — wave 3: Add a 'deliver_to_king' primitive: citizen travels to another kingdom carrying goods and executes a named offer or contract with that King.
- [~] Import/export stats — wave 3: Aggregate trade events into per-partner in/out totals in KingdomState and render in observation.
- [~] Worker compensation — wave 3: Add a 'wages' setting in departments (item+count per day) paid from a treasury storage into citizens' inventories by a daily server task, with shortfalls reported.
- [~] Government reserves and department budgets — wave 3: Add storage category 'treasury' semantics plus Department 'budget' (item limits per day) enforced in StorageAccess.take for members of that department.
- [~] Tribute — wave 3: Add a tribute agreement (treaty with structured 'tribute':{item:count,everyDays}) paid by a messenger/haul to the receiving King and logged; missed payments recorded as treaty breaches.

## 11. Government, culture and law

- [?] Official roles and departments
- [?] Succession preferences
- [?] Structured laws: name, description, repeal
- [?] Enforceable events: entering/leaving territory, breaking blocks, attacking citizens/King, drawing weapons, sprinting, blocking, trespassing
- [?] Criminal records, warnings, fines, wanted status, punishment expiry, pardons
- [?] Never grant op, commands, bans, kicks, unrestricted inventories, console, filesystem, network, admin perms
- [?] Player taxes/transfers need consent policy; server overrides for disruptive mechanics
- [~] King-defined government structure, constitution and ideology — wave 3: Only free-text name/constitution exist. No structured government type/ideology field (e.g. government.form, government.ideology) that is shown to citizens/players or affects anything; ideology lives only in the constitut
- [~] Citizen rights, player rights and membership rules — wave 3: No declarative rights lists (government.citizenRights / playerRights) or membership criteria (e.g. min reputation, fee, no wanted status) that the join handler checks. Membership is keyed by player name, not UUID (state.
- [~] Taxation policy — wave 3: Only a single flat bread tax paid voluntarily by member players. No citizen (villager) tax, no other currencies/rates, no arrears tracking or consequences (ROADMAP lists automatic tax arrears as remaining).
- [~] Punishments (King-defined) — wave 3: No exile, restitution, detention, confiscation-by-consent or citizen (villager) punishments; one response per law.
- [~] Cultural identity and religion — wave 3: Cultural identity exists cosmetically; religion has no field at all. Add identity.religion / identity.customs text fields (record-keeping, shown in /kingdom info and observation).
- [~] Structured laws: jurisdiction — wave 3: No per-law jurisdiction (whole claim only). Add enforcement.zone referencing a named place/area or radius.
- [~] Structured laws: triggers, exceptions, severity, warnings, penalties — wave 3: Only one trigger and one response per law; the only exception is membersExempt (no exceptions for allies, titled players, treaty partners). No escalation from warning to penalty. KingPrompt text lists only warn/report/ho
- [~] Exile — wave 3: No exile status that bars entry (an automatic law event on entry for exiled players) or physical escort out.
- [~] Citizenship applications and revocation — wave 3: No recorded application queue; the application is just a chat message. Add pending applications list shown in observation and answered via membership.
- [~] Government appointments — wave 3: Cannot appoint players to offices; offices map is role->description with no holder. Add offices holder (citizen or player UUID) with appointment events.
- [~] Ownership policies — wave 3: Add government.ownership policy (e.g. communal/private/king-owned per storage or plot) consulted by haul/transfer_items and container-open law triggers.
- [~] Military authority and diplomatic authority (who may command / negotiate) — wave 3: Add department permissions such as 'command_squad' and 'diplomacy' (officer may run send_message king=... / sign treaties on King's behalf) checked by rally/guard orders and send_message; or government.authority map role
- [~] Structured laws: enforcement authority, expiration, revisions history — wave 3: Add enforcement.authority (department/office responsible), law expiresDay swept daily in PlayerPolicies.dailyRecords, and bounded per-law revision history (revision number + day).
- [~] Enforceable events: placing blocks, opening containers, removing resources, restricted items, restricted equipment, restricted buildings/zones, unauthorized trading, curfews, repeat offenses — wave 3: Add events block_place, container_open, item_taken (container diff), carrying:<item>, wearing:<item>, zone_entry:<place>, unauthorized_trade, curfew (time window) and a repeat threshold (e.g. enforcement.repeatAfter N es
- [~] Restitution — wave 3: Add response 'restitution' with items owed back to the victim/King, payable via '@king pay restitution' like fines.
- [~] Bounties — wave 3: Add bounty contract type (target player UUID, reward) completed on verified kill/arrest event, gated by allowPlayerHostility.
- [~] Arrest behavior, physical prisons, detention/release, trials — wave 3: Add primitives arrest/escort (citizen follows/leads a wanted player only if admin allows), a prison area registered via places, detention records with release day in Justice, and a 'trial' decision field (verdict/sentenc
- [~] Political factions, loyalty conflicts, rebellions, leadership challenges — wave 3: Add citizen loyalty/faction state, deterministic rebellion/challenge triggers (e.g. starvation, unpaid upkeep), and succession-style crowning of a challenger.

## 12. Player interaction

- [?] Direct King chat
- [?] Invitations, threats, warnings, public announcements
- [?] Persistent UUID reputation from attacks, trading, donations, membership, law violations
- [~] Trade negotiation — wave 3: No counter-offer protocol; negotiation is only free chat plus the King re-posting offers. Add '@king propose <give> for <want>' recorded as a pending player offer the King answers via a field.
- [~] Citizenship applications and appointments (player side) — wave 3: No player appointment to offices; see P11 appointments/applications.
- [~] Player employment, contracts, delivery requests — wave 3: Only item-delivery contracts exist; no employment (recurring wage for player service) or time/labour contracts.
- [~] Diplomatic requests and peace negotiations with players — wave 3: No structured player-King agreements (peace/alliance records with players); treaties are King-King only.
- [~] Reputation from assistance, theft, betrayal, contract fulfilment, military cooperation, diplomatic agreements — wave 3: Add ledger kinds assisted (player killed a hostile near citizens / helped build), stole (container/item removal in claim), betrayed (broke player agreement), contract_fulfilled (distinct kind), fought_alongside, agreemen
- [~] Player-facing GUI: identity, ruler, laws, standing, citizenship, trade offers, contracts, taxes, warnings, diplomatic status, conversation history — wave 3: No graphical player screen; text output lacks identity details, tax amount, warnings list and conversation history. Add a redacted player payload + client KingdomScreen, and keep a per-player bounded conversation log.
- [~] Admin can disable/restrict AI-player interaction — wave 3: No switch to disable '@king' chat requests to the provider (SovereigntyGame CHAT_MESSAGE always calls request). Add players.json allowKingChat (and optionally per-player cooldown).
- [~] Deterministic citizen dialogue and officer conversations — wave 3: Add right-click/@citizen interaction returning deterministic info (title, department, current task, kingdom laws) and officer replies from department state; no LLM per citizen.
- [~] Mercenary work, construction requests, bounties, King-generated quests — wave 3: Extend contracts with kinds: build (blueprint/project at location, verified by ConstructionProject completion), kill/bounty (verified death event), escort/guard (presence over time), explore (reach place). Quests can reu

## 13. Diplomacy

- [?] Multiple Kings on different providers
- [?] Persistent relationships and diplomatic history
- [?] Formal declarations, declare war, make peace
- [?] Treaty expiry
- [?] Kings may lie, refuse, accept, break, reconsider, change goals, support others, isolate
- [?] Diplomatic messages are untrusted data
- [~] Meetings, messenger jobs, ambassadors — wave 3: Messenger jobs work; no ambassador role (resident envoy that can deliver/receive on the King's behalf) and no meeting construct. Add an 'ambassador' office whose presence near the other King satisfies Envoys.canCorrespon
- [~] Trade proposals/agreements, non-aggression, peace treaties, defense pacts, territorial agreements, tribute, vassalage, alliances, ultimatums, conditional treaties — wave 3: All treaty types are free text only; nothing mechanical. Add optional typed terms (type=non_aggression|defense|trade|tribute|vassalage|territory|alliance, plus e.g. tribute items/period, border radius) with deterministic
- [~] Violations and betrayal — wave 3: Violations are only self-declared breaks; no detection (e.g. attack on a non-aggression partner's citizen marks a violation event to both Kings).
- [~] Sanctions — wave 3: No explicit sanction/embargo list distinct from hostility; add government.sanctions (king ids/players) checked by trade, contracts and offers.
- [~] Information boundaries: only observed/told knowledge; no automatic reveal of others' resources/population/plans/strength — wave 3: SovereigntyGame observation auto-lists every other kingdom's claim center coordinates and dimension ('other kingdoms') and all their standing offers, without scouting. Gate these on GeographyMemory CLAIM features or rece
- [~] Reconnaissance via physical scouts — wave 3: Scouts record claims/settlements but not observed foreign citizens, soldiers, walls or stockpiles. Add a 'scout' observation that records counts of foreign villagers/armed squads seen, with day stamps.
- [~] Tribute — wave 3: Add tribute terms with items and period, executed via haul/transfer to the other King's storage and recorded as paid/missed.

## 14. Military and warfare

- [?] Soldiers and squads (squad leader as basic officer)
- [?] Guard, patrol routes, defensive positions, settlement defense
- [?] Pursuit
- [?] Retreat, regroup, rally points
- [?] Weapons: swords, axes, spears, bows, crossbows, arrows
- [?] Armor
- [?] Respect cooldowns, damage, armor, ammo, line of sight, durability
- [?] Respect friendly relations, protected regions, creative/spectator, hostility config
- [?] War declarations
- [?] No teleporting, no infinite equipment, no world-wide tracking
- [~] Officers and platoons (military hierarchy above squads) — wave 3: No platoon/company grouping or officer-over-squads relation. Add optional `platoons:{name:{squads:[...],officer:UUID}}` to the military field, an observation line per platoon, and let rally/follow_leader resolve platoon
- [~] Group objectives for military units — wave 3: Squads have no objective field. Add `objective` (bounded text + optional target place/king) per squad in military field, shown in the military observation and readable via check_condition/var so templates can branch on i
- [~] Escort — wave 3: No escort of an arbitrary entity (King, envoy, trader). Add `escort target=king|<citizen uuid> distance` primitive that follows and engages permitted hostiles near the escorted entity, failing when it is unloaded.
- [~] Reconnaissance — wave 3: Scouts do not report enemy positions/strength. Add a `scout` primitive (or extend observe) that records visible foreign citizens/players/monsters with counts into a bounded `intel` list shown in the military observation.
- [~] Raiding parties and assault groups — wave 3: No offensive target abstraction or anything to do on arrival (no seizure/destruction, see below). Add squad objective with target king/place and the seizure/destruction primitives gated by config.
- [~] Reinforcement requests — wave 3: No structured request reaching squads. Add `request_reinforcement` primitive that posts a bounded alert (position, threat count) to the military observation and sets a kingdom var/flag squads can poll via check_condition
- [~] Formation movement and defensive formations — wave 3: All members stack on the same slot; no line/wedge/circle. Add `formation` per squad (line|column|wedge|circle, spacing) in the military field and compute per-member slot index in follow_leader; add `hold_formation` aroun
- [~] Equipment distribution and military supply logistics — wave 3: No citizen-to-citizen handover or squad resupply. Add `transfer_items target=<citizen uuid>` (adjacent, real inventories) or a `resupply from=<storage> item count` primitive; observation of squad ammo shortfalls.
- [~] Shields (citizens blocking) — wave 3: Citizens cannot hold a shield in offhand or block. Add `equip slot=offhand` and a blocking behaviour (raise shield while target in reach between blows) in Engagement.
- [~] Friendly fire settings — wave 3: No configurable setting. Add a rules flag (e.g. `allowFriendlyFire`/`friendlyFireAllies`) in ModConfiguration Rules feeding FriendlyFire, exposed in config command and admin GUI.
- [~] Peace negotiation — wave 3: No peace treaty type binding both sides or conditions. Add a `peace` treaty kind in TreatyBook that ends both declarations on mutual acceptance.
- [~] Potions — wave 3: Add `drink item=<potion id>` primitive (consumes real potion, applies vanilla effects, returns glass bottle) and optionally `throw_potion` for splash/lingering at a permitted target with friendly-fire check.
- [~] War objectives and territory disputes — wave 3: Add `war.objectives` (bounded list: claim area, resource, tribute text) to declarations shown to both Kings, and claim-overlap dispute records in governance observation when claims touch.
- [~] Raids, sieges — wave 3: Needs the seizure/destruction primitives plus a siege state: e.g. a kingdom-level `siege` record (attacker, target claim, start tick) created when hostile squads hold positions inside a foreign claim, surfaced in both ob
- [~] Infrastructure destruction when allowed — wave 3: Add config flag `allowWarDestruction` (default false) and a mayEdit exception for claims of a King at declared war, used by mine_block/a new `break_block` with protected areas still refused.
- [~] Resource seizure when allowed — wave 3: Add flag `allowWarPlunder` and allow transfer_items direction=take from containers in a warring kingdom's claim (real items, no duplication), logged in both histories.
- [~] Prisoners and surrender — wave 3: Add `war.surrender:[king_id]` and `war.terms` in military field; prisoner = foreign citizen at low health who yields (non-lethal attack mode) and is escorted/held; recorded per kingdom with release order.
- [~] Occupation, territory transfer, collapse from war — wave 3: Add treaty/surrender term `cedeClaim` that moves claim area between kingdoms, an occupation record when the enemy King's seat is held, and collapse when a kingdom loses its King with no citizens (already) or surrenders e

## 15. Succession and evolution

- [?] Death policies: permanent collapse and succession
- [?] Candidate selection config: designated heir, officer succession, random
- [?] Memory, government and template inheritance; reset sovereign memory when configured
- [?] Successor keeps entity, inventory, history; royal appearance; own ideals
- [?] Safe with unloaded candidates; never duplicate sovereigns
- [~] New model selection vs previous model reuse — wave 3: Add succession.json `successorModel` (reuse|<admin-listed model id>) or a list of admin-configured models to pick from, applied at promote.
- [~] Election, leadership contest, dynasty modes — wave 3: Add modes `election` (citizens' votes from a deterministic rule or the dying King's/government's stated preference), `contest` (bounded contest e.g. most completed tasks/reputation), `dynasty` (prefer citizens flagged as
- [~] Optional instability, competing claimants, civil wars — wave 3: Add succession.json `instability` options; during interregnum let officer/titled citizens become claimants recorded in kingdom state, splitting followers and making them mutually hostile until one prevails.
- [~] Secession, settlement independence, new civs from former citizens — wave 3: Add a mechanism to create a new KingdomState from a subset of citizens (crowning one, new king id, claim around a named settlement), gated by config, with no duplication of entities.
- [~] Reunification and mergers — wave 3: Add treaty kind `merge` that moves workers/templates/claims of one kingdom into another on mutual acceptance and retires the absorbed King to citizen.

## 16. Dimensions

- [?] Portal construction, activation, discovery and memory
- [?] Nether travel and return
- [?] No automatic knowledge of undiscovered portals/structures
- [~] Obsidian collection, flint and steel — wave 3: Mining only within home claim in home dimension; no help forming obsidian from lava+water (needs bucket placement of water/lava). Works when obsidian is in claim.
- [~] Cross-dimension task tracking and resource transport — wave 3: Named places, remembered blocks and storages lack a dimension; add dimension to places/blueprint anchors/storage and to task board entries so templates can target nether locations.
- [~] Nether gathering — wave 3: Allow mining/harvesting in non-home dimensions (config flag e.g. `allowForeignDimensionEdits` or per-dimension outpost claims).
- [~] Fortress exploration, blaze rods, ender pearls — wave 3: Make explore/travel dimension-aware (cave/ceiling-safe pathing in nether), add structure recognition (nether bricks) to FeatureScanner; piglin bartering needs a `barter_piglin` primitive.
- [~] End-game equipment; dragon not mandatory — wave 3: Ancient debris mining requires nether edits (blocked); elytra/End items unreachable without End support.
- [~] Modded dimensions via abstraction — wave 3: Portal detection is hardcoded to Blocks.NETHER_PORTAL and light_portal to OVERWORLD/NETHER; add a portal-block tag/config list for modded portals.
- [~] Dimension threat evaluation — wave 3: Add observation of dimension hazards (ghast/piglin/lava counts near citizens) and check_condition conditions e.g. `lava_nearby`, `piglin_gold` (wearing gold).
- [~] Stronghold discovery, End portal activation, End travel/exploration — wave 3: Add `throw_eye` primitive (consumes eye of ender, records bearing), `fill_end_portal` (place eyes in frames with edit check), use_portal support for END_PORTAL blocks, and dimension-aware explore in the End.

## 17. Appearance and identity

- [?] Royal premade texture preserved with crown
- [?] Procedural citizen skins stable by identity: skin tone, hair, face, clothing
- [?] Officer clothing, uniforms, royal clothing, crowns, civ colors
- [?] Promotion changes appearance
- [?] Original assets only
- [?] Civ names, national colors from King as bounded data
- [?] Texture caching and eviction
- [?] Multiplayer, reconnect and restart consistency
- [~] Profession clothing — wave 3: No per-occupation outfit (farmer, smith, miner). Add a bounded `profession` hint to the appearance payload (from title keywords or department) and garment variants per profession.
- [~] Equipment rendering, visible tools/armor — wave 3: Worn armor is invisible. Add a HumanoidArmorLayer-like render layer for managed villagers in src/client.
- [~] Flags, banners, symbols, emblems, insignia — wave 3: Add bounded `banner` pattern data (base color + up to 6 vanilla pattern layers) to identity, a `place_banner` primitive crafting/placing a real banner, and an insignia mark on officer/soldier skins.
- [~] Settlement/district names and naming conventions — wave 3: No district names; citizen names follow fixed format. Use settlementNames in place/claim displays, add `districts`, and let names tags include a King-assigned citizen name field (bounded).

## 18. Memory and knowledge

- [?] Retrieval by requested topic
- [?] Memory layers: immediate observations, recent events, short-term working, long-term personal, civilization history
- [?] Memory layers: geographical, player relationship, diplomatic, behavior performance
- [?] Bounded compaction that preserves important events
- [?] King can ask for details of a past event
- [~] Searchable factual reference built from live registries/recipes (blocks, items, tools, recipes, crafting, mining, smelting, modded content) — wave 3: Live lookup covers only recipe:, uses:, tool:, workstation: plus bare ID matches. Nothing reads block properties (hardness, light emission, drops), item properties (food, durability, max stack) or tags. Add KnowledgeQuer
- [~] Knowledge topics: farming, animals, food, equipment, construction, lighting — wave 3: These are static facts, not read from the registries, and animals are missing (no breeding foods, drops or shearing/milking). Add an animal:<entity> query that reads EntityType plus the breeding-food tag (ItemTags *_food
- [~] Knowledge topics: hostile/neutral mobs, biomes, dimensions, weather, day/night, enchantments, brewing, transport, redstone, portals, structures — wave 3: Add KnowledgeQuery kinds mob:<entity> (MobCategory, hostility, attributes), biome:<id>, enchantment:<id> (registryAccess Registries.ENCHANTMENT), potion:/brewing:<item> (server PotionBrewing mixes), structure:<id>, and d
- [~] Automatic retrieval based on observations, active tasks, failures, materials, discoveries and events — wave 3: Add a knowledge/KnowledgeRetrieval that builds up to N terms from recent action_failure/shortage events, missing blueprint materials, open task item needs and new GeographyMemory discoveries, answers them with RecipeKnow
- [~] Memory layer: knowledge discovery — wave 3: Add a bounded KnowledgeLedger in KingdomState (for example 32 entries, LRU) holding answered queries and discovered recipes/resources, keep it across reviews, and render it as an observation section 'known facts'. Decide

## 19. Providers

- [?] Providers: Ollama, OpenAI, OpenAI-compatible, Anthropic, Gemini, CLI
- [?] Per-King provider configuration
- [?] Connection testing
- [?] Model selection
- [?] Timeouts, retry, exponential backoff
- [?] Health monitoring and fallback providers
- [?] Global and per-King limits; daily request and token budgets
- [?] Robust handling of invalid or markdown-wrapped JSON, missing fields, unknown actions/fields, unsupported items, broken transitions, oversized responses
- [?] Handling connection/auth failures, rate limits, model unavailability, CLI timeouts and termination
- [?] Bounded correction request
- [?] No credentials sent to clients or logs
- [~] Provider and global concurrency limits — wave 3: Global concurrency is not configurable and there is no per-provider (or per-endpoint) concurrency. Add maxConcurrentRequests to Limits (or providers.json), plus providerConcurrency: {"ollama":1,...} checked in acquireReq
- [~] Context budgets and response token limits — wave 3: Make maxResponseTokens and maxContextCharacters (or tokens) configurable in providers.json, per King with a global default. Send max_tokens/max_completion_tokens for openai and openai_compatible. Trim the observation to
- [~] Token usage history — wave 3: Keep a bounded per-day ring (for example 30 days of requests, tokens, failures and cost) in ProviderUsage and show it in inspect and the panel
- [~] Per-request diagnostics, failure stats, latency — wave 3: No per-request record. Add a bounded ring (for example 20) of {time, route, provider/model, latencyMs, tokens in/out, outcome/errorClass, rejected reason, wasCorrection} per King, shown in inspect and the panel. Add late
- [~] Structured output where available — wave 3: Send response_format {"type":"json_object"} for openai, optionally for openai_compatible behind a per-King flag. For Anthropic, prefill or use a tool schema
- [~] Model discovery — wave 3: Add InferenceClient.listModels(king) per provider format (admin endpoint only, response bounded), a /sovereignty provider <king> models command, and a panel picker that feeds 'configure <id> model'
- [~] Optional monetary budgets with pricing — wave 3: Add pricing to providers.json (per-model inputPerMillion/outputPerMillion) and dailyCostBudget to KingPolicy. Accumulate estimated cost in ProviderUsage and gate it in dailyBudgetAllows

## 20. Performance and simulation

- [?] No unlimited chunk force-loading
- [~] Simulation tiers 0-3, including unloaded abstract simulation with deferred reconciliation — wave 3: No abstract tier: unloaded citizens do nothing. Build an ABSTRACT tier and an offline/AbstractSimulator that, on a long interval, credits estimated output per template from its WorkReport rates into a pending ledger (not
- [~] Never duplicate or invent resources; distinguish physical inventories, cached observations, reservations, pending transactions, estimated vs confirmed production — wave 3: No pending-transaction or estimated-production model. Add a Transaction record {id, kind, items, state PENDING/CONFIRMED/ROLLED_BACK} and label estimated production separately in observations
- [~] Bounded catch-up, offline upkeep, timestamps — wave 3: Catch-up covers only bread upkeep, and only when the citizen loads again, so a citizen that never reloads never pays. Extend it with lastSimulatedDay per citizen for abstract production
- [~] AI, behavior, pathfinding, scan, construction and block-update budgets — wave 3: No separately configurable pathfinding, scan, construction-placement or block-update budgets. Add pathfindsPerTick, blockScansPerTick and blockPlacementsPerTick to performance.json, enforced by a shared per-tick WorkBudg
- [~] Event batching and work distribution — wave 3: Journal appends are a synchronous file write per event (EventJournal.append in appendEvent). Batch them through the async writer
- [~] Idle sleep scheduling, adaptive frequencies, TPS-aware throttling, tick monitoring — wave 3: No idle sleep: idle or STOPped citizens are still scheduled at their tier interval. Have CitizenScheduler.ran take a longer interval when the interpreter is idle, waiting or completed
- [~] Memory diagnostics — wave 3: No per-subsystem sizes (journal, memory, templates, reservations). Add counts to the report
- [~] Hardware recommendation from measured CPU, heap, load, MSPT, population, settlements, pathfinding, inference concurrency — wave 3: CPU count and load, settlement count, pathfinding cost and inference concurrency are not used. Add OperatingSystemMXBean load and availableProcessors, kingdom count and request concurrency to the inputs of the recommenda
- [~] Dirty-state tracking, idempotent transaction ids, rollback when reconciliation fails — wave 3: Add per-kingdom dirty flags so only changed kingdoms are serialized, plus an idempotent transaction log keyed by UUID so a replayed reconciliation does nothing, and rollback of PENDING entries when a check fails (for exa
- [~] Offline population changes; configurable unloaded simulation; infrastructure validity checks — wave 3: Add performance.json unloadedSimulation {enabled, maxCatchUpDays, productionScale} and offline recruitment/attrition gated by the bed and bread checks of the last confirmed survey
- [x] Benchmarks (later, measured)

## 21. Administration GUI

- [?] King management: create, enable/disable, edit, provider, model, starting population/resources, death policy
- [?] Performance monitor page
- [?] Bounded auto-refresh; operators only; server-side permission checks; no credentials
- [~] Dashboard page — wave 3: The 'latest events' rows read KingdomState.history, which is never written any more (only declared at KingdomState:22 and cleared in Succession), so they are empty on current saves. Read state.eventMemory().events() inst
- [~] King management: succession, location, objective, generation, request review, inspect memory/performance — wave 3: Add a per-King review command and button (/sovereignty review <king>), a succession settings view, and an inspect view on the panel showing KingdomMemory long-term events, recall note, state.memory and WorkReports
- [~] Provider management page: selection, model, endpoint, connection test, auth status, limits, failures, latency, cost, fallbacks — wave 3: Add AdminPage.PROVIDERS with per-King rows: route health, fallback, daily budgets and usage, auth status (only 'key variable set: yes/no', never the name), a Test button running 'provider <king> test', and cost once pric
- [~] Citizen inspector (name, UUID, appearance, occupation, rank, manager, template, state, action, target, inventory, equipment, health, hunger, housing, task/failure history) — wave 3: Add the appearance/identity name, role and rank from Roster/Management, manager, current action and target, equipment, health, bed/housing record, and recent failures from WorkReport.failedStates
- [~] State machine inspector (templates, revision, workers, success/failure rates, durations, graph visualization, active states, failed transitions, previous revisions, validation diagnostics) — wave 3: No graph view, no per-state active-worker counts, no stored previous template definitions, no validation diagnostics. Add a row-detail screen listing states and transitions as text plus active-state counts, and keep the
- [~] World management (spawning, territory, protected regions, population limits, budgets, combat, player interaction, economy, unloaded simulation, dimension permissions) — wave 3: protectedAreas (non-scalar) and the other settings files (providers, performance, players, housing, succession, governance) cannot be edited in the GUI, and no dimension-permission setting exists. Add settings scopes for
- [~] Event journal (search; filters by King, citizen, type, date; important, diplomacy, combat, economy, construction, decisions, rejections, provider failures) — wave 3: Read the KingdomMemory events and/or the EventJournal tail (as Recall does), and add day-range, importance (EventImportance) and citizen-UUID filters to AdminRequest
- [~] Civilization inspector (government, laws, population, officers, citizens, buildings, storage, food, resources, construction, tasks, diplomacy, military, history) — wave 3: Add AdminPage.CIVILIZATION whose rows reuse the existing renderers (laws(), ObservationSections renderers for food/storage/construction/tasks and departments/military/treaties/housing, plus the long-term memory digest),

## 22. Configuration

- [?] config/artificial-sovereignty/ modular files with global defaults
- [~] Per-King overrides — wave 3: No per-King override for succession, housing, performance or player settings. Add an optional kings:{id:{...}} map to those settings records, read through one helper
- [~] Validation, safe reload, invalid value reporting — wave 3: /sovereignty reload shows only 'Invalid configuration; previous settings kept.' and does not log the cause (SovereigntyCommands:30). Include the file name and exception message. governance.json is loaded lazily once (Pla
- [~] Example configs: single Ollama, two local Kings, multiple providers, peaceful, warfare, low-resource, dedicated server, large population, player-protected — wave 3: Add example sets for multiple providers (providers.json with a fallback), peaceful (hostility and warfare off), warfare, low-resource (performance.json), dedicated server, large population, and player-protected (protecte
- [~] Per-world settings — wave 3: On server start, load an optional <world>/serverconfig/artificial-sovereignty/ overlay that overrides the global files
- [~] Config versioning, migration, backup before migration — wave 3: Add configVersion to each SettingsFile and config.json, a migration step in SettingsFile.load that copies the old file to <name>.v<N>.bak before rewriting, and a refusal to load files from a newer version

## Release and verification

- [ ] Full documentation set (README hub, INSTALLATION, CONFIGURATION, PROVIDERS, COMMANDS, PLAYER_GUIDE, ADMIN_GUIDE, ARCHITECTURE, …)
- [ ] Example configurations
- [ ] Comprehensive test pass: all smoke scenarios, new scenarios for wave 3, real-model sessions, client checks
- [ ] Measured benchmarks (1/10 … 8/500 scenarios)
- [ ] Release JAR and release notes
