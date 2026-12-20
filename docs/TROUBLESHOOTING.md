# Troubleshooting

Start with `/sovereignty status` and `/sovereignty inspect <king>`. The admin panel's Journal and Diagnostics pages show the same information with filters.

To report a problem, run `/sovereignty debug` after it happens and send the file it names (`<world>/data/as-debug/report-<time>.txt`) with `logs/latest.log`.

| Symptom | Check |
|---|---|
| A citizen stands still | The journal's **Stuck** entries show it: after 10 seconds of walking in place it steps aside, then clears leaves or plants around it, then gives up on that step so its job moves on. Operators see each step in chat. **Job stalled** means a job failed 15 steps with no real work between them (waiting or looking around does not count); the citizen runs `settle_in` until the King assigns a job again. |
| No King appears | `status` says why: disabled, population cap, no valid ground, too close to another kingdom (`gameplay/settlement.json` `minKingdomSeparation`, default 256), a protected area, or a closed dimension. Walk into new terrain or use `/sovereignty spawn`. |
| King appears but builds nothing for a while | It is scouting before founding its claim (up to `scoutingDays`, default 1 in-game day). Set `scoutingDays` to 0 for an immediate claim. |
| King never makes decisions | `/sovereignty provider <king> test` and `health`. Ollama must be running and the model pulled. Request budgets (`limits`, `providers.json`) may be used up; the journal shows `provider_budget_exhausted`. |
| Every decision is rejected | `decision_rejected` events in the journal give the field and an example. Small models do better with fewer Kings and a longer review interval. A truncated context makes things worse: keep `maxObservationSectionCharacters` modest. |
| Citizens stand still | `inspect` shows each citizen's job, state and last failure. A job may wait for materials, a reservation, a bed or a loaded chunk. Citizens in unloaded chunks pause; they are not dead. |
| Kings stop deciding on an empty dedicated server | Vanilla pauses a dedicated server 60 seconds after the last player leaves (`pause-when-empty-seconds` in `server.properties`). Nothing ticks, so Kings and citizens wait. Set it to `0` to let kingdoms run unattended. |
| A kingdom does nothing while nobody is near it | Chunks far from players are not simulated. `server/loading.json` keeps each claim and each citizen's surroundings loaded by default; check that `claimChunks` and `bodyChunks` are not `0`. |
| Recruitment fails | Needs 5 bread (default), a free bed in light level 5 or more, room under the population caps and a founded claim. |
| Client crashes on start | Make sure client and server use the same JAR version, Fabric API for 26.4 and Java 25. Send `logs/latest.log` and the crash report. |
| Save problem | On load failure the broken file is kept beside the original and the newest valid backup is used; `status` names the backup. Never delete the backups while investigating. |
| Server lag | `/sovereignty perf` shows MSPT and a recommendation. Lower `server/performance.json` budgets, the population caps or the number of Kings. |

## Reporting a problem

Open an issue at https://github.com/Swishhyy/Artificial-Sovereignty/issues with: the mod, Minecraft, Fabric Loader, Fabric API and Java versions; provider and model; `logs/latest.log`; the output of `/sovereignty status` and `/sovereignty inspect <king>`; and the relevant day files from `<world>/data/artificial-sovereignty/memory/<king>/short-term/` (or a `/sovereignty debug` report). Remove any API keys before sharing logs (the mod never writes them, but a shell script might).
