# Resume state

Update after each milestone. Read this and IMPLEMENTATION_TRACKER.md first when resuming. Updated 2026-12-19.

## Where things are

- `main` = 7083365 (foundation + wave 1, PR #6). CI green.
- `integration/wave-2` (pushed, worktree `../as-wave2`): wave 2 plus the user's client-mixin fix d1e89b2. Superseded by wave 3.
- `integration/wave-3` (pushed, worktree `../as-wave3`): wave 2 + all 14 wave-3 clusters + `feature/w3b-updater` (#14) + `feature/w3b-client-smoke` (CI client start under Xvfb). `gradlew build` passes, 455 unit tests. Nothing run in a server or client since wave 2.

## Merge decisions (wave 3)

- One journal writer (`memory/JournalWriter`); the duplicate batcher wrote events twice.
- Item and block reservations use overworld game time and are saved.
- Grid crafting uses `world/crafting/GridCraft` (real stacks, remainders).
- `ConditionCatalog` validates every condition at publish; `ConditionCoverageTest` keeps it in step with runtime conditions and loads ActionRegistry/DecisionHandlers/ObservationSections so duplicate names fail the build.
- Duplicate primitives resolved: `escort` = navigation follow-and-guard (military copy removed); law escort = `escort_prisoner`; `equip_offhand` = crafting set (military copy removed); `scout` = military intel and diplomacy reconnaissance (`reconnoiter` merged into it in wave 3b); one `use_bucket` (dimensions, water and lava).
- Edit claims = main claim adjusted by ceded/annexed areas, plus outposts.
- Governance settings are owned by `CivicAuthority`; admin reads the game through `GameAdminWorld`.
- `MixinConfigTest`: each mixin package holds exactly its listed mixins.

## Wave 3b (next; code only)

1. King prompt size: system prompt is ~57k chars (primitives 27.6k, decision fields 22.8k) plus up to 43 observation sections. Compact it: one-line primitive/field index, details via knowledge queries (`primitive:NAME`, `field:NAME`), budget test.
2. Mod Menu integration (optional dependency; categories General, AI Providers, AI Settings, Kingdoms, World, Performance, Gameplay, Diagnostics; reuse admin-config scopes; local edit before a world; server authority; no credentials to clients).
3. GitHub issues #7, #8, #9, #10, #11, #12, #13, #15 (check what wave 3 already covers first).
4. Ponytail audit findings (docs/development/AUDIT_2026-12-19.md, written against wave 2; re-verify each).
5. Unify overlaps: done on `feature/w3b-identity-diplomacy` (economy embargo merged into `foreign` sanctions with save migration; `reconnoiter` merged into `scout`).

Then: adversarial review of waves 3/3b, docs and example configs, then the single comprehensive test pass (all smoke scripts incl. removing the light_portal known_bug marker, new wave-3 scenarios, client start, live qwen3:8b sessions, benchmarks), PR to main, release JAR, final report.

## Working agreement

The user asked (2026-12-19) to finish ALL code first and then do one comprehensive test pass. Per merge, only `gradlew build`. On leaving for work the user gave full authority to continue until done.

## Environment notes

- JDK 25: `export JAVA_HOME="$(cygpath -w ~/.gradle/jdks/eclipse_adoptium-25-amd64-windows.2)"` (default is 21 and fails).
- Python: `python` (C:\Python315). Ollama local with qwen3:8b.
- Commits carry no AI co-author trailers (user directive and AGENTS.md).

## Known problems

- First real-model sessions: every King decision was rejected. Messages improved since; real-model behaviour is unverified.
- Nothing from waves 1–3 has been played in a real client.

## CI notes for the test pass (seen while coding, not yet investigated)

- Run 50530280081 (after the construction merge): wave-1 smoke failed at `assert "gather" not in smoke["templates"] and "journey" in smoke["templates"]` (scripts/server-smoke-wave1.sh ~line 258); likely changed retire/template semantics in wave 3.
- Runs after the updater merge failed at server start: the update command used a lambda permission predicate (fixed in the next commit).
