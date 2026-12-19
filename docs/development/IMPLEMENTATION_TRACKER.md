# Implementation tracker

Status: `[ ]` pending · `[~]` in progress · `[x]` implemented and verified · `[!]` blocked externally · `[?]` implemented, awaiting live verification.

`[x]` means: reachable from a King decision field, behavior primitive, command or config; described to the King in `KingPrompt` where relevant; covered by a unit test; and covered by a dedicated-server smoke assertion if it changes the world. Anything less is `[?]` or `[ ]`.

## 0. Baseline (inherited at 87c6005)

- [x] Fabric 26.4 / Java 25 build, JUnit tests, CI build + dedicated-server smoke test
- [x] Per-King provider config (Ollama, OpenAI, OpenAI-compatible, Anthropic, Gemini, CLI)
- [x] Async strategic requests, rate/concurrency budget, stale-response rejection (session + king UUID)
- [x] Validated declarative behavior graphs (22 primitives), revision reports
- [x] Physical recruitment (5 bread + safe lit dedicated bed), upkeep, starvation
- [x] Physical craft / smelt / harvest / plant / barter / doors / building (smoke-tested)
- [x] Government, laws with enforcement events, claims, diplomacy inbox
- [x] Succession and collapse (smoke-tested)
- [?] Royal skin and procedural citizen skins (client-only; not live-tested)
- [?] Admin panel and diagnostics screen (client-only; not live-tested)

## 1. Foundation and reliability

- [ ] Save envelope with format version; loads legacy bare-map saves
- [ ] Rotating backups of mod state; restore from newest valid backup on corruption; never overwrite a corrupt file
- [ ] Decision application is validate-all-then-apply (no partial mutation)
- [ ] Audit: duplication paths (place/collect/craft/furnace/trade/transfer), duplicate kings, stale UUIDs
- [ ] Unloaded entity never treated as dead (audit)
- [ ] Smoke test runnable on Windows and Linux

## 2. Extension seams (enables parallel work)

- [ ] Action registry: one class per primitive with name, argument spec and prompt line
- [ ] Decision-field handlers: validate phase + apply phase
- [ ] Per-subsystem state objects inside KingdomState

## 3. State machine engine

- [ ] Timed transitions, retry limits, cooldowns
- [ ] Conditional transitions / priority interrupts
- [ ] Blackboard variables (worker, department, kingdom)
- [ ] Parameterized templates with per-assignment arguments
- [ ] Subroutines (bounded nesting, recursion guard)
- [ ] Template versions kept; rollback; retirement without stranding workers
- [ ] Per-template metrics: completion time, idle time, navigation failures, deaths
- [ ] Structured validation feedback returned to the King

## 4. Tasks, departments, delegation

- [ ] Persistent task board (create/assign/priority/dependency/deadline/cancel/complete/fail)
- [ ] Departments with permissions and worker quotas
- [ ] Officer management primitives (assign template, reassign idle, report)

## 5. Navigation and exploration

- [ ] Long-distance waypoint navigation with stuck detection and timeouts
- [ ] Hazard-aware movement (lava, fire, drops)
- [ ] Persistent geographic memory from legitimate observation, with aging
- [ ] Scout/explore primitive

## 6–8. Gathering, farming, crafting

- [ ] Tree felling + replanting, tool selection, durability awareness
- [ ] Mining helpers (staircase / tunnel) under real tool rules
- [ ] Additional crops (sugar cane, melon, pumpkin, berries, etc.)
- [ ] Livestock: breed, shear, milk, collect eggs
- [ ] Workstations beyond crafting table/furnace (smoker, blast furnace, stonecutter …)
- [ ] Recipe queries ("what makes X", "what uses X") from the live recipe manager
- [ ] Food reserve / runway reporting to the King

## 9–10. Construction, logistics, economy

- [ ] Blueprint rotation / mirroring, material estimate
- [ ] Construction progress tracking
- [ ] Registered storage, resource index referencing real containers, reservations
- [ ] Trade history, contracts

## 11–13. Government, players, diplomacy

- [ ] Structured laws (severity, penalties, expiry, revisions)
- [ ] Criminal records, fines, wanted status, pardons
- [ ] Player reputation by UUID (observed actions)
- [ ] Treaties with terms and expiry; diplomatic history

## 14–16. Military, succession, dimensions

- [ ] Equipment-aware combat (weapon damage, cooldowns, armor equip)
- [ ] Squads / patrol / guard primitives
- [x] Succession modes (heir, officer, longest serving, random; see docs/GOVERNMENT.md). Elections, civil war and secession not implemented
- [ ] Portal travel and cross-dimension tasks

## 17–18. Identity, memory, knowledge

- [ ] Civilization identity (name, colors, settlement names) as bounded data
- [ ] Layered memory with compaction and retrieval
- [ ] Knowledge retrieval from live registries / recipes

## 19–20. Providers and performance

- [?] Retry with exponential backoff, fallback provider, provider health (unit-tested with mock transports; not live-tested)
- [?] Per-King daily request / token budgets (unit-tested; not smoke-tested)
- [?] Bounded correction request on invalid output (unit-tested bound; not smoke-tested)
- [ ] Tick budgets, simulation tiers, TPS-aware throttling
- [ ] Measured benchmarks

## 21–23. Admin GUI, configuration, testing, release

- [ ] Admin pages (dashboard, kings, providers, journal, performance)
- [ ] Example configurations
- [ ] Integration scenarios for new mechanics
- [ ] Release JAR and notes
