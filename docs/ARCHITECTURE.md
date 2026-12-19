# Architecture

```text
Fabric integrated/dedicated server
  ├─ config/ModConfiguration: validated settings and atomic writes
  ├─ llm/InferenceClient: asynchronous transport adapters
  │    ├─ RequestBudget: rolling shared rate/concurrency budget
  │    ├─ KingPrompt: mechanical knowledge and capability reference
  │    └─ KingDecision: bounded model-output schema
  ├─ world/SovereigntyGame: lifecycle, commands, event scheduling, coordination
  │    ├─ KingdomState / CitizenState: separate world-scoped state
  │    ├─ WorldStateStore: persistent atomic snapshots
  │    └─ performance/: staggered citizen scheduler, simulation tiers, MSPT throttle, async state writer
  │    └─ WorldActions: actual bounded Minecraft primitives
  ├─ behavior/: declarative state machine, interpreter, building blueprint
  ├─ economy/: physical inventory transactions, survival recipe knowledge
  ├─ governance/Government: laws, relationships, offices, claims
  ├─ memory/EventJournal: append-only structured events
  ├─ network/: redacted admin view
  ├─ update/: opt-in GitHub release check, validated download, staging and shutdown-time jar replacement
  └─ client/: admin screen and procedural citizen textures
```

## Decision flow

1. A significant world event or scheduled review marks a King ready to think.
2. The server gathers local world facts, inventory, recent events, templates, correspondence and laws.
3. Inference runs off-thread through an admin-selected provider. Limits prevent request floods.
4. Decision JSON is validated, then applied on the server thread only if the world session and sovereign are still current.
5. Assigned citizens run local state machines. A state may succeed, fail or remain running. STOP is terminal until reassigned.
6. Resource effects occur in the actual Minecraft world. Templates, citizen identities and history are persisted separately from vanilla entity inventories.

## Tick scheduling and saves

Every 20 ticks the kingdom pass handles spawning, succession, Kings, territory, reviews and the periodic save. Every tick, the citizen scheduler steps the workers that are due, oldest first, up to `citizenUpdatesPerTick`. Each worker's next due tick comes from its tier (distance to the nearest player), hunger and the MSPT throttle. Entity lookups try the dimension an entity was last found in first; a miss falls back to scanning all levels, and a total miss only means the entity is unloaded.

An explicit `save()` (after deaths, recruitment, decisions, player actions) builds JSON trees of every kingdom on the server thread. The periodic save every 1200 ticks rebuilds only kingdoms marked changed (by an event, a citizen step, upkeep or a provider answer) and reuses the other kingdoms' last trees; every fifth periodic save is full. The background writer turns the trees into text and writes them. Only the newest unwritten snapshot is kept, and backups and the envelope are unchanged. On server stop a full snapshot is written and the server thread waits for it. King journal events are queued and appended by one background thread, one write per journal per batch, and flushed on stop.

## Invariants

- No model-generated code, shell commands, arbitrary Minecraft commands, or operator privileges.
- Model/player messages are untrusted; no autonomous external tools.
- Navigation, scans and edits are spatially bounded; block and inventory operations require real resources.
- King and worker availability is distinct from death. Actual death events drive succession. A managed villager removed for good without dying (for example struck by lightning and turned into a witch, or discarded) is handled like a death; unloading, changing dimension or a server stop never is. On death or such removal its 8-slot inventory and remaining equipment drop as item entities (taken out of the entity first, so nothing is duplicated; Curse of Vanishing items vanish). Not yet tested in game. Unloaded citizens remain recorded and do not execute. With `unloadedSimulation` enabled they accrue only pending estimates, which enter an inventory only through a loaded, physical confirmation.
- Server configuration overrides hostility and claims; protected areas are always off limits to sovereign world edits.
- All textures and presentation are client-only; all provider keys and execution are server-only.

## Current scope

Minecraft's vanilla entity, navigation, crop, item and recipe systems are the base. The simple action adapters do not yet replicate every player interaction (portals, arbitrary item use, complex machines, enchanting and all modded interactions). Off-screen production is an optional, conservative estimate reconciled on return (see [PERFORMANCE.md](PERFORMANCE.md)); there is no off-screen trade, construction or combat.
