# Architecture

```text
Fabric dedicated or integrated server
  ├─ server-only config and provider registry
  │    ├─ Ollama / API connectors / operator-configured CLI
  │    └─ per-King model, memory, events, budget, policy
  ├─ event scheduler (planned)
  │    ├─ significant events (player, war, supply failure, etc.)
  │    ├─ periodic strategic reviews
  │    └─ bounded async LLM requests → validated decisions
  ├─ action registry (planned)
  │    ├─ Minecraft primitives / world observation
  │    └─ atomic resources, recruitment and protections
  ├─ deterministic behavior interpreter (foundation implemented)
  │    └─ LLM-authored templates → assigned villager workers
  ├─ simulation (planned)
  │    ├─ loaded: physical mobs, inventories and builds
  │    └─ unloaded: conservative reconciled abstraction
  └─ persistence (planned world-scoped storage, JSONL journal prototype)
```

## Rules versus instructions

The mod describes **what actions exist**, preconditions, costs, observed outcomes, item/block facts and recipes. It does not tell a King what to build, which professions to create, when to attack or how to win. The LLM can search knowledge as it discovers needs and can save optimized templates. Village managers execute deterministic state machines, not independent LLM sessions.

## Decision pipeline

1. Java gathers a concise world report and relevant remembered events.
2. Scheduler queues a strategic decision if a review is due or an event requires attention.
3. A connector submits context off-thread within the request budget.
4. The model returns structured declarative tool calls (NOT Java, shell or Minecraft commands).
5. Java validates and applies permitted actions on the server thread.
6. A separate worker runtime executes villager state machines with bounded tick budgets.
7. State, actual inventory changes and failures are journaled. King decides if/when to revise strategies.

## Foundation boundaries

Implemented: config generation/validation, pure Java economy calculations, a declarative behavior schema/interpreter, append-only events, provider transport clients.

Not yet implemented: world or player perception, active King requests, decision tool schema, Minecraft entity integration, village creation, beds, real item accounting, persistence migration, unloaded-chunk simulation, chat, diplomacy, in-game settings, or autoscaling limits. Do not confuse an infrastructure skeleton with a functioning mod.
