# Implementation tracker

Status: `[ ]` pending · `[~]` in progress · `[x]` implemented and verified · `[!]` blocked externally · `[?]` implemented, awaiting live verification.

Rebuilt on 2026-12-19 from a requirement-by-requirement audit of `integration/wave-2` (abdcadb) against the directive. Code that exists, is reachable at runtime and has unit tests is `[?]`: nothing new has been played in a client or run long with a real model yet. Items marked "(wave 3)" were partial or missing in that audit and were implemented in waves 3 and 3b, now merged on `integration/wave-3`. WAVE3_REPORTS.md and WAVE3B_REPORTS.md record what each cluster delivered and the limits it stated, such as citizens only riding horses that players tamed, because taming is player-only in vanilla.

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
- [?] Resource accounting, block placement dup, crafting/furnace exploits (wave 3)
- [?] Entity dup, invalid entity refs, duplicate Kings, duplicate citizen identities (wave 3)
- [?] Diagnostics explaining recovery (wave 3)
- [?] Save/reload inconsistency, interrupted actions recover safely (wave 3)
- [?] Excessive disk ops, main-thread blocking (wave 3)
- [?] Failed decision cannot partially apply (wave 3)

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
- [?] Bounded resource queries; entity/location/item/task references (wave 3)
- [?] Compare success/failure rates, completion times, resource consumption/production, idle time, nav failures, death rates, bottlenecks (wave 3)
- [?] Protection: duplicate work assignments (wave 3)
- [?] Protection: invalid references/arguments (wave 3)
- [?] Structured validation feedback detailed enough to self-correct (wave 3)
- [?] Nested behavior; reusable subroutines (wave 3)
- [?] Shared department memory; kingdom-wide shared knowledge (wave 3)
- [?] Conditions: time, weather, equipment, supply, construction progress, nearby citizens, territory, diplomatic, emergency (wave 3)
- [?] Protection: recursive delegation loops (wave 3)
- [?] Operations: duplicate, share, compare, inherit (wave 3)
- [x] Protection: infinite subroutine recursion

## 3. Tasks, management and delegation

- [?] Persistent tasks: create, assign, ownership, priorities, requirements, dependencies, deadlines, cancel, complete, fail, reassign, report
- [?] Departments and management roles (officers)
- [?] Never operator privileges
- [?] Worker quotas; group/squad membership
- [?] Task delegate (wave 3)
- [?] Officer deterministic behaviors: assign templates, reassign idle, monitor citizens, report shortages/failures (wave 3)
- [?] King-defined authority; role permissions (wave 3)
- [?] Permission boundaries between departments (wave 3)
- [?] Task reserve (wave 3)
- [?] Group tasks (wave 3)
- [?] Officer behaviors: distribute jobs, coordinate group tasks, request assistance, respond to emergencies within delegated authority (wave 3)
- [?] Department budgets; resource quotas (wave 3)
- [?] Work shifts (wave 3)
- [?] Emergency overrides (wave 3)

## 4. Navigation and exploration

- [?] Recalculation, stuck detection, timeouts, alternative routes, obstacle avoidance
- [?] Lava/fire/cactus avoidance, dangerous terrain
- [?] Return home / storage
- [?] Persistent geography: forests, water, ore deposits, farmland, villages, dangerous regions
- [?] Long-distance travel (wave 3)
- [?] Waypoints and multi-stage planning (wave 3)
- [?] Door/gate routing (wave 3)
- [?] Ladders, stairs, water traversal, swimming (wave 3)
- [?] Safe drops, cliff detection (wave 3)
- [?] Mob threat evaluation (wave 3)
- [?] Follow, escort, pursue, retreat (wave 3)
- [?] Persistent geography: caves, structures, routes, extraction sites, construction sites, storage, neighbouring civs, portals (wave 3)
- [?] Geography only from legitimate observation/communication; no omniscient scanning; aging/invalidation (wave 3)
- [?] Scouts / exploration parties (wave 3)
- [?] Safe bridge building and temporary scaffolding (when permitted) (wave 3)
- [?] Boats, horses, minecarts via legitimate mechanics (wave 3)

## 5. Resource gathering and survival

- [?] Tree identification, harvesting, replanting
- [?] Ore extraction
- [?] Transport and storage delivery
- [?] Real tool requirements, hardness, correct drops, durability
- [?] Inventory capacity
- [?] Protected areas and claims
- [?] Registry-driven gathering of dirt, sand, gravel, clay, stone, wood, wool, coal, iron, copper, gold, redstone, lapis, diamonds, emeralds, others
- [?] Sapling collection (wave 3)
- [?] Tree farm management (wave 3)
- [?] Depletion recognition and alternative resource selection (wave 3)
- [?] Tool selection, replacement and durability (wave 3)
- [?] Mining lighting (torches) (wave 3)
- [?] Real mining speed (wave 3)
- [?] Enchantments (wave 3)
- [?] Underground mining: safe staircase mining, tunnels, branch mining (wave 3)
- [?] Cave exploration (wave 3)
- [?] Mining hazard handling (wave 3)
- [?] Site abandonment (wave 3)

## 6. Farming and livestock

- [?] Field creation and soil prep (hoe tilling)
- [?] Food delivery
- [?] Shortage detection
- [?] Crops: wheat, carrots, potatoes, beetroot
- [?] Collect eggs, milk, shear, wool, animal products
- [?] Seed management, replanting, seed reserves (wave 3)
- [?] Growth monitoring and harvest scheduling (wave 3)
- [?] Crop rotation, multiple fields (wave 3)
- [?] Crops: sugar cane, pumpkins, melons, cocoa, bamboo, cactus, sweet berries, mushrooms, others (wave 3)
- [?] Livestock: locate animals (wave 3)
- [?] Livestock: build enclosures (wave 3)
- [?] Livestock: feed, breed (wave 3)
- [?] Configurable food/nutrition systems while default bread economy stays (wave 3)
- [?] Track reserves, consumption, runway, future shortages (wave 3)
- [?] Hydration evaluation (wave 3)
- [?] Irrigation planning, bucket use, water placement (wave 3)
- [?] Production reporting and historical yields (wave 3)
- [?] Crop destruction recovery (wave 3)
- [?] Livestock: attract with items, lead with leads (wave 3)
- [?] Livestock population management (wave 3)
- [?] Hunting when permitted (wave 3)
- [?] Fishing with rods (wave 3)

## 7. Population and housing

- [?] Recruitment: 5 bread, dedicated bed, safe sleeping location, bed light >=5, capacity
- [?] Bed validation: both halves, dimension, reachable, support, unobstructed, lit, unassigned, unoccupied, hazard-free
- [?] Optional roof, enclosure, interior space
- [?] Bed reservation, reassignment, damage detection, homeless status
- [?] Fatigue and sleep recovery
- [?] Optional characteristics: experience, skill, proficiency, morale
- [?] Housing shortage reporting, replacement housing requests (wave 3)
- [?] Sleeping schedules (wave 3)
- [?] Emergency shelter behavior (wave 3)
- [?] Optional entrance and hazard distance (wave 3)
- [?] Injured citizen treatment, basic medical assistance (wave 3)
- [?] Optional characteristics: loyalty, preferences, personal history, aging, natural mortality (wave 3)

## 8. Crafting and technology

- [?] Real recipe system: shaped, shapeless, item tags, substitutions, wood variants
- [?] Physical crafting table, furnace, blast furnace, smoker
- [?] Stonecutter and smithing table
- [?] Armor crafting/equip, weapons
- [?] Upgrades, netherite
- [?] Knowledge queries: materials for X, tools to harvest X, recipes using X, workstation required
- [?] Multi-stage recipes, dependency/availability queries (wave 3)
- [?] Shields, bows, arrows (wave 3)
- [?] Knowledge query: equipment available (wave 3)
- [?] Recipe discovery (wave 3)
- [?] Remainders, containers, damaged equipment, components (wave 3)
- [?] Anvil, grindstone, enchanting table, brewing stand, loom, cartography table, composter, others (campfire) (wave 3)
- [?] Repair, enchanting, potion brewing (wave 3)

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
- [?] Parameterized blueprints (wave 3)
- [?] Site reservation (wave 3)
- [?] Build order and structural support checks (wave 3)
- [?] Revision (wave 3)
- [?] Demolition (wave 3)
- [?] Expansion (structure and settlement) (wave 3)
- [?] Structure ownership and purpose assignment (wave 3)
- [?] Building types: houses, farms, storage, workshops, roads, bridges, walls, towers, gates, mines, barracks, markets, government buildings, palaces, custom (wave 3)
- [?] Prevent unsupported blocks / impossible structures (wave 3)
- [?] Redstone interactions (levers, buttons, doors, etc.) (wave 3)
- [?] Scaling (wave 3)
- [?] Composition (combining blueprints) (wave 3)
- [?] Material substitution (wave 3)
- [?] Foundation planning, terrain analysis, terrain leveling (wave 3)
- [?] Scaffolding (incl. preventing infinite scaffolding) (wave 3)
- [?] Settlement planning: districts, zones, roads, lots, infrastructure connections, construction boundaries (wave 3)
- [?] Multiple settlements, outposts, extraction camps (wave 3)
- [?] Prevent blocking exits (wave 3)

## 10. Inventory, logistics and economy

- [?] Storage locations, ownership, container categories
- [?] Inventory index, invalidation, distributed storage
- [?] Reservations (incl. invalid reservations)
- [?] Handle destroyed containers, unloaded containers
- [?] Handle dead haulers, interrupted transfers, full inventories
- [?] Trade: dynamic offers, buying/selling
- [?] Material requests, delivery/pickup tasks, hauling jobs (wave 3)
- [?] Shortages/surpluses (wave 3)
- [?] Handle stolen resources / player-modified inventories (wave 3)
- [?] Handle cancelled projects (wave 3)
- [?] Negotiated rates (wave 3)
- [?] Trade history (wave 3)
- [?] Supply/demand observations (wave 3)
- [?] Trade contracts and delivery contracts (wave 3)
- [?] Resource currencies / optional money (wave 3)
- [?] Sanctions (wave 3)
- [?] Capacity reporting (wave 3)
- [?] Transaction tracking (wave 3)
- [?] Transport routes (wave 3)
- [?] Supply chains and production dependencies (wave 3)
- [?] Production/consumption statistics and historical reports (wave 3)
- [?] Caravans and trade routes (wave 3)
- [?] Import/export stats (wave 3)
- [?] Worker compensation (wave 3)
- [?] Government reserves and department budgets (wave 3)
- [?] Tribute (wave 3)

## 11. Government, culture and law

- [?] Official roles and departments
- [?] Succession preferences
- [?] Structured laws: name, description, repeal
- [?] Enforceable events: entering/leaving territory, breaking blocks, attacking citizens/King, drawing weapons, sprinting, blocking, trespassing
- [?] Criminal records, warnings, fines, wanted status, punishment expiry, pardons
- [?] Never grant op, commands, bans, kicks, unrestricted inventories, console, filesystem, network, admin perms
- [?] Player taxes/transfers need consent policy; server overrides for disruptive mechanics
- [?] King-defined government structure, constitution and ideology (wave 3)
- [?] Citizen rights, player rights and membership rules (wave 3)
- [?] Taxation policy (wave 3)
- [?] Punishments (King-defined) (wave 3)
- [?] Cultural identity and religion (wave 3)
- [?] Structured laws: jurisdiction (wave 3)
- [?] Structured laws: triggers, exceptions, severity, warnings, penalties (wave 3)
- [?] Exile (wave 3)
- [?] Citizenship applications and revocation (wave 3)
- [?] Government appointments (wave 3)
- [?] Ownership policies (wave 3)
- [?] Military authority and diplomatic authority (who may command / negotiate) (wave 3)
- [?] Structured laws: enforcement authority, expiration, revisions history (wave 3)
- [?] Enforceable events: placing blocks, opening containers, removing resources, restricted items, restricted equipment, restricted buildings/zones, unauthorized trading, curfews, repeat offenses (wave 3)
- [?] Restitution (wave 3)
- [?] Bounties (wave 3)
- [?] Arrest behavior, physical prisons, detention/release, trials (wave 3)
- [?] Political factions, loyalty conflicts, rebellions, leadership challenges (wave 3)

## 12. Player interaction

- [?] Direct King chat
- [?] Invitations, threats, warnings, public announcements
- [?] Persistent UUID reputation from attacks, trading, donations, membership, law violations
- [?] Trade negotiation (wave 3)
- [?] Citizenship applications and appointments (player side) (wave 3)
- [?] Player employment, contracts, delivery requests (wave 3)
- [?] Diplomatic requests and peace negotiations with players (wave 3)
- [?] Reputation from assistance, theft, betrayal, contract fulfilment, military cooperation, diplomatic agreements (wave 3)
- [?] Player-facing GUI: identity, ruler, laws, standing, citizenship, trade offers, contracts, taxes, warnings, diplomatic status, conversation history (wave 3)
- [?] Admin can disable/restrict AI-player interaction (wave 3)
- [?] Deterministic citizen dialogue and officer conversations (wave 3)
- [?] Mercenary work, construction requests, bounties, King-generated quests (wave 3)

## 13. Diplomacy

- [?] Multiple Kings on different providers
- [?] Persistent relationships and diplomatic history
- [?] Formal declarations, declare war, make peace
- [?] Treaty expiry
- [?] Kings may lie, refuse, accept, break, reconsider, change goals, support others, isolate
- [?] Diplomatic messages are untrusted data
- [?] Meetings, messenger jobs, ambassadors (wave 3)
- [?] Trade proposals/agreements, non-aggression, peace treaties, defense pacts, territorial agreements, tribute, vassalage, alliances, ultimatums, conditional treaties (wave 3)
- [?] Violations and betrayal (wave 3)
- [?] Sanctions (wave 3)
- [?] Information boundaries: only observed/told knowledge; no automatic reveal of others' resources/population/plans/strength (wave 3)
- [?] Reconnaissance via physical scouts (wave 3)
- [?] Tribute (wave 3)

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
- [?] Officers and platoons (military hierarchy above squads) (wave 3)
- [?] Group objectives for military units (wave 3)
- [?] Escort (wave 3)
- [?] Reconnaissance (wave 3)
- [?] Raiding parties and assault groups (wave 3)
- [?] Reinforcement requests (wave 3)
- [?] Formation movement and defensive formations (wave 3)
- [?] Equipment distribution and military supply logistics (wave 3)
- [?] Shields (citizens blocking) (wave 3)
- [?] Friendly fire settings (wave 3)
- [?] Peace negotiation (wave 3)
- [?] Potions (wave 3)
- [?] War objectives and territory disputes (wave 3)
- [?] Raids, sieges (wave 3)
- [?] Infrastructure destruction when allowed (wave 3)
- [?] Resource seizure when allowed (wave 3)
- [?] Prisoners and surrender (wave 3)
- [?] Occupation, territory transfer, collapse from war (wave 3)

## 15. Succession and evolution

- [?] Death policies: permanent collapse and succession
- [?] Candidate selection config: designated heir, officer succession, random
- [?] Memory, government and template inheritance; reset sovereign memory when configured
- [?] Successor keeps entity, inventory, history; royal appearance; own ideals
- [?] Safe with unloaded candidates; never duplicate sovereigns
- [?] New model selection vs previous model reuse (wave 3)
- [?] Election, leadership contest, dynasty modes (wave 3)
- [?] Optional instability, competing claimants, civil wars (wave 3)
- [?] Secession, settlement independence, new civs from former citizens (wave 3)
- [?] Reunification and mergers (wave 3)

## 16. Dimensions

- [?] Portal construction, activation, discovery and memory
- [?] Nether travel and return
- [?] No automatic knowledge of undiscovered portals/structures
- [?] Obsidian collection, flint and steel (wave 3)
- [?] Cross-dimension task tracking and resource transport (wave 3)
- [?] Nether gathering (wave 3)
- [?] Fortress exploration, blaze rods, ender pearls (wave 3)
- [?] End-game equipment; dragon not mandatory (wave 3)
- [?] Modded dimensions via abstraction (wave 3)
- [?] Dimension threat evaluation (wave 3)
- [?] Stronghold discovery, End portal activation, End travel/exploration (wave 3)

## 17. Appearance and identity

- [?] Royal premade texture preserved with crown
- [?] Procedural citizen skins stable by identity: skin tone, hair, face, clothing
- [?] Officer clothing, uniforms, royal clothing, crowns, civ colors
- [?] Promotion changes appearance
- [?] Original assets only
- [?] Civ names, national colors from King as bounded data
- [?] Texture caching and eviction
- [?] Multiplayer, reconnect and restart consistency
- [?] Profession clothing (wave 3)
- [?] Equipment rendering, visible tools/armor (wave 3)
- [?] Flags, banners, symbols, emblems, insignia (wave 3)
- [?] Settlement/district names and naming conventions (wave 3)

## 18. Memory and knowledge

- [?] Retrieval by requested topic
- [?] Memory layers: immediate observations, recent events, short-term working, long-term personal, civilization history
- [?] Memory layers: geographical, player relationship, diplomatic, behavior performance
- [?] Bounded compaction that preserves important events
- [?] King can ask for details of a past event
- [?] Searchable factual reference built from live registries/recipes (blocks, items, tools, recipes, crafting, mining, smelting, modded content) (wave 3)
- [?] Knowledge topics: farming, animals, food, equipment, construction, lighting (wave 3)
- [?] Knowledge topics: hostile/neutral mobs, biomes, dimensions, weather, day/night, enchantments, brewing, transport, redstone, portals, structures (wave 3)
- [?] Automatic retrieval based on observations, active tasks, failures, materials, discoveries and events (wave 3)
- [?] Memory layer: knowledge discovery (wave 3)
- [x] Readable Markdown memory per kingdom in the world folder: short-term day files, long-term history, day summaries, crafting, places, relations, misc; old journals converted once (unit-tested; conversion checked on a real save copy)
- [x] Permanent recipe book from real crafts and lookups; jobs craft remembered items by name with no model call (unit-tested)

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
- [?] Provider and global concurrency limits (wave 3)
- [?] Context budgets and response token limits (wave 3)
- [?] Token usage history (wave 3)
- [?] Per-request diagnostics, failure stats, latency (wave 3)
- [?] Structured output where available (wave 3)
- [?] Model discovery (wave 3)
- [?] Optional monetary budgets with pricing (wave 3)

## 20. Performance and simulation

- [?] No unlimited chunk force-loading
- [?] Simulation tiers 0-3, including unloaded abstract simulation with deferred reconciliation (wave 3)
- [?] Never duplicate or invent resources; distinguish physical inventories, cached observations, reservations, pending transactions, estimated vs confirmed production (wave 3)
- [?] Bounded catch-up, offline upkeep, timestamps (wave 3)
- [?] AI, behavior, pathfinding, scan, construction and block-update budgets (wave 3)
- [?] Event batching and work distribution (wave 3)
- [?] Idle sleep scheduling, adaptive frequencies, TPS-aware throttling, tick monitoring (wave 3)
- [?] Memory diagnostics (wave 3)
- [?] Hardware recommendation from measured CPU, heap, load, MSPT, population, settlements, pathfinding, inference concurrency (wave 3)
- [?] Dirty-state tracking, idempotent transaction ids, rollback when reconciliation fails (wave 3)
- [?] Offline population changes; configurable unloaded simulation; infrastructure validity checks (wave 3)
- [x] Benchmarks (later, measured)

## 21. Administration GUI

- [?] King management: create, enable/disable, edit, provider, model, starting population/resources, death policy
- [?] Performance monitor page
- [?] Bounded auto-refresh; operators only; server-side permission checks; no credentials
- [?] Dashboard page (wave 3)
- [?] King management: succession, location, objective, generation, request review, inspect memory/performance (wave 3)
- [?] Provider management page: selection, model, endpoint, connection test, auth status, limits, failures, latency, cost, fallbacks (wave 3)
- [?] Citizen inspector (name, UUID, appearance, occupation, rank, manager, template, state, action, target, inventory, equipment, health, hunger, housing, task/failure history) (wave 3)
- [?] State machine inspector (templates, revision, workers, success/failure rates, durations, graph visualization, active states, failed transitions, previous revisions, validation diagnostics) (wave 3)
- [?] World management (spawning, territory, protected regions, population limits, budgets, combat, player interaction, economy, unloaded simulation, dimension permissions) (wave 3)
- [?] Event journal (search; filters by King, citizen, type, date; important, diplomacy, combat, economy, construction, decisions, rejections, provider failures) (wave 3)
- [?] Civilization inspector (government, laws, population, officers, citizens, buildings, storage, food, resources, construction, tasks, diplomacy, military, history) (wave 3)

- [?] Optional Discord webhook feed (`discord.json`) of important events, player speech and errors (unit-tested; never posted to a real webhook)

## 22. Configuration

- [?] config/artificial-sovereignty/ modular files with global defaults
- [?] Per-King overrides (wave 3)
- [?] Validation, safe reload, invalid value reporting (wave 3)
- [?] Example configs: single Ollama, two local Kings, multiple providers, peaceful, warfare, low-resource, dedicated server, large population, player-protected (wave 3)
- [?] Per-world settings (wave 3)
- [?] Config versioning, migration, backup before migration (wave 3)

## Release and verification

- [?] Full documentation set (README hub, INSTALLATION, CONFIGURATION, PROVIDERS, COMMANDS, PLAYER_GUIDE, ADMIN_GUIDE, ARCHITECTURE, …)
- [?] Example configurations
- [~] Comprehensive test pass: all smoke scenarios, new scenarios for wave 3, real-model sessions, client checks
- [ ] Measured benchmarks (1/10 … 8/500 scenarios)
- [ ] Release JAR and release notes
