# Implementation roadmap

Implemented code is not the same as live gameplay verification.

## Implemented in the experimental runtime

- [x] Fabric server/client project, MIT license, provider adapters and validated configuration.
- [x] World generation and near-player spawning, persistent physical King/citizens, recruitment costs, bed/light checks and upkeep.
- [x] Strategic asynchronous reviews, event triggers, bounded decisions, rate/concurrency limits.
- [x] LLM-generated state machine templates, assignments, offices, delegation, reusable relative building blueprints.
- [x] Physical gathering/mining, block placement, crafting, wheat planting, crop harvesting, barter, furnace transfers, storage transfer, movement and combat primitives.
- [x] Government, claim notifications, laws, diplomatic relationships, membership records and messages.
- [x] King death policy, fresh succession, ordinary citizen death cleanup.
- [x] Premade royal skin, deterministic procedural citizen textures.
- [x] Admin commands and native operator panel, structured events, request/activity diagnostics.

## Remaining / verification required

- [ ] Live client/server integration testing with real providers and multi-King worlds (including skin rendering, navigation, succession and save reload).
- [ ] Fully generalized Minecraft interaction, path planning for multi-block structures, automatic door routing, modded content beyond configured portal blocks (see DIMENSIONS.md), advanced crafting and redstone.
- [ ] Reconciled unloaded-chunk simulation without item duplication. Current policy suspends actions while unloaded.
- [ ] Exhaustive Minecraft knowledge database (searchable starter facts; live recipe, tool, multi-stage plan, block, item, food, entity, biome, enchantment, brewing, structure and dimension queries; knowledge ledger and automatic retrieval implemented).
- [ ] Broader player-law triggers, economic trade contracts and automatic tax arrears (entry, exit, break, harm, weapons, sprinting, blocking and opt-in bread tax exist).
- [ ] Exhaustive Minecraft knowledge database (searchable starter facts, live registry lookup and live recipe/tool queries implemented).
- [ ] Live verification of structured laws, arrests, trials, bounties, citizenship applications, appointments, factions and rebellions (implemented and unit-tested; see GOVERNMENT.md).
- [ ] Protection integration with other claim mods and more sophisticated citizenship rules (chat join/leave implemented).
- [ ] More extensive admin GUI (automatic live refresh, complete journal and protected-region editing), exact monetary cost estimates and per-request usage reporting (provider-reported token totals available).
- [ ] Profiling with measured server TPS and large population benchmarks.

Keep the code modular and do not mark a feature verified solely because it compiles.
