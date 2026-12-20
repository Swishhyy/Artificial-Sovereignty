# Testing the mod

Use a **disposable world**: the mod can break/place real blocks and citizens can fight. Back up existing saves.

1. Install Minecraft 26.4, Fabric Loader 0.20.1, matching Fabric API and Java 25.
2. Put the normal (not sources) JAR in mods on client and server. Start once to create config.
3. Run `ollama pull llama3.2` and `ollama serve`, or configure another provider.
4. Set `kings[0].enabled` true in `config/artificial-sovereignty/config.json`. In-game administrators can open `/sovereignty panel` and change provider/model/endpoint/enabled/death policy.
5. Start a new world or explore fresh chunks. Existing worlds also have a near-player spawn fallback. Further Kings need at least `minKingdomSeparation` (256) blocks from the others, and a new King scouts for up to a day before founding its claim; `/sovereignty status` shows both ([SETTLEMENT.md](SETTLEMENT.md)).
6. Use `/sovereignty status`, `/sovereignty review`, and chat `@king_1 Hello`. Watch the world data event journal and server console. The default starts with one King; offer or place a safe illuminated unused bed to test recruitment. Citizens must be assigned a behavior template to act.
7. Inspect state with `/sovereignty inspect king_1` and laws with `/sovereignty laws king_1`. Test another King with a different unique ID and provider config.

## Verification

- `./gradlew build`: Java 25 compile, client compile, JUnit unit regressions, normal and sources JARs.
- `bash scripts/server-smoke.sh`: dedicated development server and mock local-provider smoke test in an isolated smoke-run directory (fresh generated chunks, separate Kings, paid recruitment, physical crafting, crop harvest, bilateral barter, furnace smelting, decision application planting, door operation, offline restart, succession and collapse). This is not a substitute for in-game client testing.
- The three `scripts/server-smoke*.sh` scripts source `scripts/smoke-lib.sh` (run directory, `server.properties`, Python choice) and their Python parts import `scripts/smoke_common.py` (RCON, server launch, startup wait, forceload, shutdown), which `scripts/live-model-session.py` also uses. After this refactor the scripts were only syntax-checked (`bash -n`, `py_compile`), not run.
- `bash scripts/client-smoke.sh` (CI job `client-smoke`, Linux only): starts the development client through Loom `runClient -PsovereigntyClientSmoke` in a disposable `client-smoke-run` directory, headless under `xvfb-run` with Mesa software OpenGL, offline username `SmokeTester`, no Microsoft login. It passes when the client logs `Artificial Sovereignty client ready (title screen shown)`, which the client initializer prints once the title screen opens after the first resource reload, and the client is still alive 15 seconds later. It fails on `Exception in thread`, `IllegalClassLoadError`, mixin apply errors, a crash report, an early exit or no ready line within 8 minutes, then stops only the processes it started. It does not open a world, connect to a server or check rendering. On Windows the script refuses to run; use CI or start the client by hand. `ClientSmokeContractTest` keeps the script and the logged line in sync.
- Test the following in a disposable world: provider failure/recovery, duplicate spawns, actual gathering/crafting and upkeep, reload persistence, citizen and King death, state machine transitions, skin rendering, hostile/peaceful relations, protected zones and multi-King correspondence.
- A successful build does not certify the navigation, rendering, model quality, or every vanilla block/recipe interaction.

## Updater checks (not yet run)

See [UPDATES.md](UPDATES.md). These need a published release that follows the tag and asset convention, or a test release on a fork with the repository constant changed in a throwaway build.

- With `server/updates.json` left at its defaults, start the game. The log shows no GitHub contact, and `/sovereignty update check` says the updater is disabled.
- Set `enabled` true. `/sovereignty update check` replies after the request finishes and the server keeps ticking. `status` shows the version and the cleaned release notes. On a dedicated server, the same lines appear in the console log.
- `download` stages `artificial-sovereignty-updates/artificial-sovereignty-<v>.jar`. A tampered `.sha256` asset makes it fail.
- `apply`, then stop the game. On Linux, the mods folder holds only the new jar and `backup/` holds the old one. On Windows, expect `INSTALL-INSTRUCTIONS.txt` and an unchanged mods folder.
- With `autoInstall` true and a staged jar, starting the game logs the scheduled replacement.
- Client: after a check finds an update, joining a world shows one toast and one chat line.

## Reliability checks (dedicated server, disposable world)

Not yet run; see [RELIABILITY.md](RELIABILITY.md).

- **Inactive diagnostics**: stop the server, replace `data/artificial-sovereignty.json` with `{` and empty `artificial-sovereignty.backups/`, start. `/sovereignty status` must start with `INACTIVE for this world`, and the corrupt file must be unchanged after stopping.
- **Recovery diagnostics**: same, but keep a backup. Status and the panel's Dashboard `integrity` line must say which backup was restored. Every kingdom journal must have `state_recovered`.
- **Roster repair**: with the server stopped, duplicate one `workers` entry inside a kingdom, copy it into a second kingdom, and add one with `"uuid":"bad"`. Start: the duplicates and the bad entry are gone, `roster_repaired` events are in the journals, the villagers still stand with their inventories, and status counts the repairs.
- **Orphan King**: note the King UUID, stop, set `kingUuid` to null in the save (as an old backup would be), start near the King. The old King loses its King tag and name (`/data get entity <uuid> Tags`) and keeps its inventory. A new King spawns, and `orphan_king_retired` is in the journal.
- **Rollback**: hard to trigger without a faulty applier. Use the mock provider with a decision whose field applier throws, if one can be built. Otherwise confirm that a normal decision still produces a `decision` event and no `decision_rolled_back`.
- **Reservations across restart**: start a `haul` from a distant storage, stop the server while the hauler walks, restart. The save contains the hold under `construction.storage.reservations`. The hauler resumes, and a second hauler for the same last items is refused until the first one has taken them.
- **Memory**: generate many events (`/sovereignty review` repeatedly). `memory/<king>/short-term/day-NNNN.md` grows without the tick stalling (`/sovereignty perf`). Lower `detailedMegabytes` in `server/memory.json` to see old days fold into `long-term/day-summaries.md`.
- **Full inventory at stations**: fill a citizen's inventory except the inputs and run `craft`, `smith`, `stonecut`, and `furnace operation=collect`. Each fails, and the input and furnace counts are unchanged.
- **Compact save**: the saved JSON is a single line and loads on restart.
