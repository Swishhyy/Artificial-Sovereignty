# Configuration

The server creates `config/artificial-sovereignty/config.json`. A King is disabled until you explicitly enable it. Edit the file and run `/sovereignty reload` to apply; the admin panel can edit common provider settings, starting counts, economy rules, population/request limits and world policies. CLI argument vectors and item maps remain file-only; protected areas and dimension permissions can be edited from the panel's Settings page. Do not put API keys in the endpoint URL or configuration: use environment variables.

- `rules`: default 5 bread to recruit; 1 bread per day; light level 5 at the bed; dedicated and safe housing requirements; whether AI may attack players, wage war or admit players.
- `limits`: total and per-King population, shared requests/minute, strategic review interval in game days, behavior budget. The loaded runtime uses at most eight action steps per second per actor, bounded by the configured budget. The status command reports a CPU/heap-based starting estimate, not a tested capacity.
- `kings`: any number of distinct configured sovereigns up to the validated limit. Each has provider, model, endpoint, secret environment variable name, CLI preset, death policy, enabled, startingVillagers, startingBread, startingItems (item IDs to quantity), starterBeds (0–16). Starting citizens still require bread and housing; unsuitable terrain may result in fewer initial workers. Starter beds are optional admin-granted fixtures.
- `world`: `allowWorldEdits`, `maxClaimRadius`, `inheritHistory`, `automaticSpawn`, `communication` (instant or messenger), `membershipMode` (allow/invitation/deny), `protectedAreas`.

Example protected area:

```json
{"dimension":"minecraft:overworld","x":100,"z":200,"radius":32}
```

The square area blocks sovereign block modifications and attacks on players and kingdom citizens inside (monsters can still be fought there). It is not a general player-to-player protection system. Claims also restrict where a sovereign may edit; use backups.

Example multiple model configurations: copy an entry in the kings array, change its ID and provider credentials/model, then enable it. CLI commands remain file-only, administrator-controlled executable and argument lists. See PROVIDERS.md.

Players can type `@king_1 join`, `@king_1 leave`, or `@king_1 pay tax` near the King. Payment is voluntary and transfers actual bread once per day.

## Housing (`housing.json`)

Optional bed rules (roof, enclosure, interior air), the bed recheck interval, fatigue and citizen characteristics. All are off by default and re-read by `/sovereignty reload`. See [ECONOMY.md](ECONOMY.md#housing-and-population).

## Performance (`performance.json`)

`config/artificial-sovereignty/performance.json` is created with defaults on first start and re-read by `/sovereignty reload`. An invalid file stops loading instead of being reset. Missing fields take their defaults.

- `citizenUpdatesPerTick` (8): at most this many worker updates run in one server tick. Workers are spread across ticks; anyone deferred by the budget runs first on the next tick. At 8 per tick and a 20-tick interval, about 160 near workers update at full rate; beyond that every worker slows evenly.
- `nearDistance` (64 blocks): a loaded worker within this distance of a player in the same dimension is tier 0 (`nearIntervalTicks`, 20). Other loaded workers are tier 1 (`farIntervalTicks`, 60). Unloaded workers are not simulated and are re-checked every `unloadedRecheckTicks` (100). There is no abstract production for unloaded citizens. Kings still step on every kingdom pass (once per second).
- `elevatedMspt` (40) / `severeMspt` (48), `elevatedSlowdown` (2) / `severeSlowdown` (4): when the server's 100-tick average MSPT crosses a threshold, worker intervals are multiplied. It recovers one level at a time once the average drops below 85% of that level's threshold.

Limits: actions are paced in steps of one worker update, so a far or throttled worker's `wait`, walking and the 130-step action timeout take proportionally longer in real time. A hungry worker steps a third as often, as before. The throttle only slows this mod; vanilla villager AI is unaffected. `/sovereignty perf` reports measured numbers and a headroom estimate, never a guaranteed population.
`config/artificial-sovereignty/governance.json` holds `allowForcedFines` (default `false`). When false, a law's `fine` response is only a demand the player may pay with `@king_1 pay fine`. When true, a King loaded within 16 blocks collects the owed bread from the offender's inventory. It is re-read by `/sovereignty reload` with the other files.

## Files, versions and reload

Every file in `config/artificial-sovereignty/` (`config.json`, `providers.json`, `performance.json`, `players.json`, `housing.json`, `succession.json`, `governance.json`, `king-overrides.json`, `world-access.json`) is created with defaults when missing and carries `"configVersion"`.

- **Migration and backup**: a file with an older (or no) `configVersion` is migrated in memory and validated. Only then is the original copied to `<name>.v<N>.bak` (once) and the file rewritten at the current version. Keys this build does not know are kept. A file that fails validation is left untouched.
- **Newer files** (a `configVersion` above what this build reads) are refused, never downgraded.
- **Invalid values**: loading fails with the file's path and the reason (for example `citizenUpdatesPerTick must be 1-512`). `/sovereignty reload` loads every file before applying any, so one bad file keeps all previous settings and the chat message names the file and the cause. An invalid file is never reset.

## Per-world settings

While a world runs, any of these files placed in `<world>/serverconfig/artificial-sovereignty/` replaces the global file of the same name for that world. Edits from the panel or commands are written back to the file that was read (the world copy when one exists). Defaults are only generated in the global directory. If the world's files are invalid when the server starts, the global settings stay in force and the error is logged; fix the files and run `/sovereignty reload`. The panel's Settings page shows, under `files`, whether each file comes from the world or the global directory.

## Per-King overrides (`king-overrides.json`)

```json
{"kings": {"north": {"succession": {"memory": "inherit_facts"}, "players": {"allowContracts": false}}}, "configVersion": 1}
```

Each override replaces single-value fields of `succession.json` or `players.json` for that King only; the merged result is validated like the global file at load and reload. Only these two sections are supported: housing rules are shared between kingdoms (bed reservations are global) and performance budgets are server-wide, so neither has a per-King override.

## Dimension permissions (`world-access.json`)

`allowedDimensions` lists the dimensions (namespaced IDs such as `minecraft:the_nether`) where Kingdoms may edit blocks and send citizens through portals. An empty list (the default) allows every dimension. Operators can change it with `/sovereignty dimension allow|deny <id>` or `/sovereignty dimension all`, or from the panel. Allowing one dimension while all are allowed restricts Kingdoms to the listed ones.

## Example configurations

[config-examples/](../config-examples/README.md) holds complete sets: single Ollama, two local Kings (`two-kings.json`), multiple providers with fallbacks and budgets, peaceful, warfare (with per-King overrides), low-resource, dedicated server, large population and player-protected. None contains a credential. The test suite validates every file.

## Two-King playtest

Back up your config and use a fresh world. With Ollama running locally and `llama3.2` installed, copy [two-kings.json](../config-examples/two-kings.json) to `config/artificial-sovereignty/config.json` before launching. The example enables both rulers and sends each its own requests to the same local model. Change either model to another one you have installed to compare them.

Both Kings have equal supplies, two starter beds and enough bread to recruit a worker if the terrain allows. They choose their own goals. World edits and inter-kingdom warfare are enabled. Player hostility is disabled. Use `/sovereignty status` to find the claims and try `@north laws`, `@south offers` or `@north join`. The IDs do not prescribe their spawn locations.
