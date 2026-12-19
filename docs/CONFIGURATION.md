# Configuration

The server creates `config/artificial-sovereignty/config.json`. A King is disabled until you explicitly enable it. Edit the file and run `/sovereignty reload` to apply; the admin panel can edit common provider settings, starting counts, economy rules, population/request limits and world policies. CLI argument vectors, item maps and protected-region lists remain file-only. Do not put API keys in the endpoint URL or configuration: use environment variables.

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
`config/artificial-sovereignty/governance.json` holds the server's switches for law and civic mechanics. It is created with defaults, re-read by `/sovereignty reload`, and an invalid file stops loading instead of being reset (the error names the field). Missing fields take their defaults, so older files keep working.

| Field | Default | Meaning |
|---|---|---|
| `allowForcedFines` | `false` | When false, a law's `fine` response is only a demand the player may pay with `@king_1 pay fine`. When true, a King loaded within 16 blocks collects the owed bread from the offender's inventory. |
| `disabledEvents` | `[]` | Law events that never fire on this server, e.g. `["sprint","curfew"]`. |
| `disabledResponses` | `[]` | Law responses that are skipped, e.g. `["exile","detain"]`. |
| `playerDetention` | `record` | `off`: players are never detained. `record`: detention is a recorded sentence the player is asked to serve in the King's prison; leaving it is an `escape` law event. `effects`: additionally, a detained player outside the prison but inside the claim gets brief Slowness II (not in creative). Players are never teleported, enclosed or held. |
| `allowArrests` | `false` | Citizens (`arrest`/`escort` primitives) and player officers with the `arrest` power may arrest players. Arrests also need `playerDetention` other than `off` and the `trial` response enabled. |
| `allowBounties` | `false` | Kings may post bounties. Also needs `allowPlayerHostility` in config.json. |
| `allowRebellion` | `false` | Disloyal citizens may go on strike. |
| `allowLeadershipChallenge` | `false` | A long majority rebellion may crown a rebel leader in place of the King (needs `allowRebellion`). |
| `rebellionLoyalty` | `25` | Loyalty (0–100) below which a citizen joins a rebellion. |
| `rebellionSharePercent` | `50` | Share of citizens that must be disloyal for a rebellion to start. |
| `challengeAfterDays` | `3` | Days a majority rebellion lasts before its leader challenges. |
| `fineExpiryDays` | `0` | Unpaid fines lapse after this many days; 0 keeps them. |

## Two-King playtest

Back up your config and use a fresh world. With Ollama running locally and `llama3.2` installed, copy [two-kings.json](../config-examples/two-kings.json) to `config/artificial-sovereignty/config.json` before launching. The example enables both rulers and sends each its own requests to the same local model. Change either model to another one you have installed to compare them.

Both Kings have equal supplies, two starter beds and enough bread to recruit a worker if the terrain allows. They choose their own goals. World edits and inter-kingdom warfare are enabled. Player hostility is disabled. Use `/sovereignty status` to find the claims and try `@north laws`, `@south offers` or `@north join`. The IDs do not prescribe their spawn locations.
