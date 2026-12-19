# Implementation roadmap

Mark items complete only after code and tests demonstrate the feature.

## Phase 1 — Foundation
- [x] Review Fabric template, replace CC0 license with MIT and project metadata
- [x] Document design requirements and architecture
- [x] Load validated server-owned configuration with example King
- [x] Create bounded behavior-machine parser/interpreter and economy calculator
- [x] Add server-side LLM connector transports (no automatic model calls)
- [x] Add JUnit unit tests and GitHub Actions build workflow (CI results must be checked)
- [ ] Define tool/primitive-specific schemas and error reporting

## Phase 2 — First playable King
- [ ] Register physical King and villager entities with persistence and a premade King skin
- [ ] Automatically spawn configured Kings on new-world generation without duplication
- [ ] Read actual inventory/bed safety/light requirements, enforce recruitment and upkeep
- [ ] Wire asynchronous King decisions into a server-thread validated tool dispatcher
- [ ] Observe and execute one generated behavior from a King (not a predefined profession)
- [ ] Implement failure-event batching, per-King budget and unavailable-LLM behavior

## Phase 3 — Independent civilization
- [ ] Generated and synchronized villager appearances with deterministic texture cache
- [ ] Dynamic template creation/reassignment and delegated managers
- [ ] Crafting, mining, farming, building, storage/transport adapters
- [ ] Searchable beginner's knowledge reference and curiosity/exploration loop
- [ ] Persistent world-scoped event history, compacted memory and plan revision
- [ ] Housing, starvation/productivity, succession with fresh ideals
- [ ] Physical resource reconciliation in unloaded chunks

## Phase 4 — Multiplayer and polish
- [ ] Territorial laws, player-facing rule notices, and LLM-created self-governance with enforced admin safeguards
- [ ] Chat with Kings and configurable membership modes
- [ ] Independent King-to-King messages, alliances and war
- [ ] Server protection options for player property
- [ ] In-game admin settings, status and cost/TPS UI
- [ ] Benchmarks for recommended population based on measured server TPS
- [ ] Compatibility tests: integrated/dedicated servers, Nether/End and modded dimensions

Development must use logical commits; never sign commits as a co-author.
