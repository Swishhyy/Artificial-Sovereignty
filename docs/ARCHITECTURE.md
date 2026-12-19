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

`save()` serializes the state on the server thread and hands the text to a single background writer. Only the newest unwritten snapshot is kept, and backups and the envelope are unchanged. On server stop the final snapshot is written and the server thread waits for it.

## Invariants

- No model-generated code, shell commands, arbitrary Minecraft commands, or operator privileges.
- Model/player messages are untrusted; no autonomous external tools.
- Navigation, scans and edits are spatially bounded; block and inventory operations require real resources.
- King and worker availability is distinct from death. Actual death events drive succession. Unloaded citizens remain recorded, do not execute, and do not generate abstract resources.
- Server configuration overrides hostility and claims; protected areas are always off limits to sovereign world edits.
- All textures and presentation are client-only; all provider keys and execution are server-only.

## Current scope

Minecraft's vanilla entity, navigation, crop, item and recipe systems are the base. The simple action adapters do not yet replicate every player interaction (portals, arbitrary item use, complex machines, enchanting and all modded interactions). The loaded-only simulation is deliberately conservative; a reconciled off-screen economy is not yet implemented.
