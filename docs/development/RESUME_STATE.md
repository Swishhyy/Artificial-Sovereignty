# Resume state

Update after each milestone. Read this and IMPLEMENTATION_TRACKER.md first when resuming. Updated 2026-12-19.

## Where things are

- `main` = 7083365 (foundation + wave 1, PR #6). CI green.
- `integration/wave-2` (pushed, worktree `../as-wave2`): wave 2 (military, succession modes, construction/logistics, housing, memory/recall, identity/skins, admin GUI pages, player interaction/contracts, nether portals), review fixes, live-model fixes from `fix/live-session`. 218 unit tests pass. `scripts/server-smoke-wave2.sh` passed 30 checks once; its one marked known bug (light_portal carried the lighter to the nether) was fixed afterwards in 5653334, marker not yet removed.
- Wave 3 running: 14 parallel clusters on branches `feature/w3-<key>` based on abdcadb, closing every partial/missing item of the requirement audit (keys: reliability, behavior-management, navigation, gathering-mining, farming-housing, crafting-knowledge, construction-settlement, logistics-economy, government-law, players-diplomacy, military-succession, dimensions-identity, providers-performance, admin-config).

## Added 2026-12-19 (after wave 3 started)

- User fix d1e89b2 on integration/wave-2: client mixins live in `client.mixin` (the whole `client` package had been registered as a mixin package and crashed client start). Wave 3 branches predate it: keep `client.mixin` when merging, move any new client mixins there.
- Wave 3b (on top of the merged wave 3, coordinated with the admin-config output): optional Mod Menu integration (ModMenuApi/ConfigScreenFactory, categories General, AI Providers, AI Settings, Kingdoms, World, Performance, Gameplay, Diagnostics; add/remove/enable Kings; connection test + model discovery; Save/Cancel/Reset/tooltips/validation; local editing before a world; server authority in multiplayer; never send credentials); GitHub issues #7 survival/self-protection, #8 zero-citizen stall, #9 kingdom separation, #10 settlement scouting, #11 diplomatic stances from events, #12 jobs section, #13 admin console + short chat, #14 opt-in release updater, #15 persistent names and identities; a build-time check that registered mixin packages hold only mixin classes; a CI client-startup smoke test (Xvfb on Linux). Ignore branch hotfix/client-mixin-package.

## Working agreement

The user asked (2026-12-19) to finish ALL code first and then do one comprehensive test pass. Per merge, only `gradlew build` (compile + unit tests). No smoke runs, live model sessions or in-game checks until the code is complete.

## Next steps

1. Integrate wave 3 into `integration/wave-3` (from integration/wave-2): merge each `feature/w3-*`, union-resolve registry conflicts, hand-check SovereigntyGame/KingdomState/CitizenState/DecisionExecutor/client hunks, build.
2. Adversarial code review of wave 3, fix findings.
3. Documentation set, example configurations, tracker and known issues.
4. Test pass: remove the light_portal `known_bug` marker in server-smoke-wave2.sh; run all smoke scripts; new scenarios for wave 3; live sessions with `scripts/live-model-session.py` (qwen3:8b; needs JAVA_HOME = JDK 25); benchmarks; client checks.
5. PR to main, CI, release JAR and notes, final report.

## Environment notes

- JDK 25: `export JAVA_HOME="$(cygpath -w ~/.gradle/jdks/eclipse_adoptium-25-amd64-windows.2)"` (default is 21 and fails).
- Python: `python` (C:\Python315). Ollama local with qwen3:8b (num_ctx 16384 fits the RTX 4070 fully).
- Commits carry no AI co-author trailers (user directive and AGENTS.md).

## Known problems

- First real-model sessions: every King decision was rejected (blueprint, argument and state-name errors, "Invalid text field"). Messages improved; wave 3 audits all decision error messages. Real-model behaviour is unverified.
- Nothing from waves 1–3 has been played in a real client.
