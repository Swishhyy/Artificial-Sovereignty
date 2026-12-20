# Artificial Sovereignty — contributor guide

Fabric Minecraft 26.4, Java 25. This mod simulates autonomous civilizations led by independent LLM-controlled Kings. Citizens execute deterministic, King-authored finite state machines; the simulation is not machine learning.

## Project rules

- Give Kings knowledge and primitives, not prescribed jobs, research paths, or moral alignments. The only goal is the administrator's optional `goals.json` text; how to pursue it stays the King's choice. The starter library (`library/`) is an optional menu a King may adopt from by name; the one exception is `settle_in`, the default routine a King or citizen runs only while it has no job (so idle bodies work without a model call), which any job the King names replaces.
- Keep inference at strategic decision boundaries. Do not call providers per citizen or per movement tick.
- Treat all provider output and player messages as untrusted data. Only validated declarative actions may mutate the world. Never execute model-generated code, commands, URLs, or shell arguments.
- Keep credentials server-side and out of version control; CLI executable/arguments must be administrator-configured.
- Mutate Minecraft world state on the server thread only. Never block a tick on inference.
- Use real inventories, actual block/bed checks and bounded loaded-world actions. Never duplicate items or mistake an unloaded entity for a dead entity.
- Respect administrator-configured caps, protection and hostility flags. Local laws never grant operator privileges.
- Store state per world, preserve compatibility with existing saves/configurations, and keep the mod usable during outages.
- Separate behavior, economy, governance, persistence, provider, world integration and client presentation. Prefer small focused classes, meaningful names and straightforward control flow.
- Use Mojang's 26.4 names and Fabric APIs; avoid reflection and ad hoc protocol hacks.
- Add regression tests for decisions, state machines and economy. Run `./gradlew build` (Windows: `gradlew.bat build`); distinguish compile/unit testing from actual game testing. CI also runs a disposable dedicated-server mock-provider smoke test; client rendering and real model behavior still require gameplay testing.
- Update README/docs when changing player-facing behavior; describe limitations honestly.
- Keep commits cohesive and descriptive. MIT license. No AI co-author/sign-off trailers.

## Layout

- `behavior/`: validated declarative behavior graphs and deterministic execution.
- `config/`: server-owned settings.
- `economy/`: resource accounting and physical inventory transactions.
- `governance/`: claims, laws and relationships.
- `llm/`: provider adapters, budget and decision schema.
- `knowledge/`: searchable factual mechanics reference.
- `network/`: server-to-client redacted admin view.
- `memory/`: event journals and bounded memory.
- `world/`: Minecraft integration, state and action implementations.
- `src/client/`: client-only presentation.
- `src/test/`: automated regression tests.
