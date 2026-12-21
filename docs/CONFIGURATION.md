# Configuration

Everything lives in `config/artificial-sovereignty/`. The files you will edit most are at the top; the rest are grouped by topic:

```
config.json            Kings, providers per King, rules, limits, world (start here)
providers.json         provider budgets, retries and fallbacks
king-overrides.json    per-King changes to any other setting
discord.json           optional Discord feed for administrators
library/               starter jobs and buildings Kings may adopt
gameplay/              economy, farming, housing, survival, settlement, goals, construction, navigation
rules/                 governance, warfare, succession, retaliation, players, dimensions, world-access
server/                performance, loading, memory, updates
```

Every file is created with defaults the first time the server starts. Files from older versions, kept flat in the one folder, are moved into these subfolders automatically the first time they are read; nothing in them changes.

The server creates `config/artificial-sovereignty/config.json`. A King is disabled until you explicitly enable it. Edit the file and run `/sovereignty reload` to apply; change settings in the Mod Menu configuration screen or in the files themselves (the in-game panel shows the simulation; it can still enable, disable and edit Kings). CLI argument vectors and item maps remain file-only; protected areas and dimension permissions can also be changed with `/sovereignty protect` and `/sovereignty dimension`. Do not put API keys in the endpoint URL or configuration: use environment variables.

- `rules`: default 5 bread to recruit; 1 bread per day; light level 5 at the bed; dedicated and safe housing requirements; whether AI may attack players, wage war or admit players.
- `limits`: total and per-King population, shared requests/minute, behavior budget, and the strategic review interval: `reviewIntervalMinutes` (real minutes between scheduled reviews, default 5, 1–1440). Files without it keep an older `reviewIntervalDays` above 1 (one game day is 20 real minutes); otherwise they get the 5-minute default. Events (chat, diplomacy, attacks, jobs finishing or failing) still bring a review sooner. The loaded runtime uses at most eight action steps per second per actor, bounded by the configured budget. The status command reports a CPU/heap-based starting estimate, not a tested capacity.
- `kings`: any number of distinct configured sovereigns up to the validated limit. Each has provider, model, endpoint, secret environment variable name, CLI preset, death policy, enabled, startingVillagers, startingBread, startingItems (item IDs to quantity), starterBeds (0–16). Every King also spawns with 16 banners in its kingdom's design for marking its land; set `"kingdom_banner": 0` (or another count) in `startingItems` to change that. Starting citizens still require bread and housing; unsuitable terrain may result in fewer initial workers. Starter beds are optional admin-granted fixtures. The secret binding must be an environment variable name (a pasted key is rejected), and a `cli` King's `cliCommand` must hold 1-32 non-empty arguments, the same checks fallbacks in `providers.json` get. A missing field is reported as an invalid configuration rather than crashing startup.
- `world`: `allowWorldEdits`, `maxClaimRadius`, `inheritHistory`, `automaticSpawn`, `communication` (instant or messenger), `membershipMode` (allow/invitation/deny), `protectedAreas`.

Example protected area:

```json
{"dimension":"minecraft:overworld","x":100,"z":200,"radius":32}
```

The square area blocks sovereign block modifications and attacks on players and kingdom citizens inside (monsters can still be fought there). It is not a general player-to-player protection system. Claims also restrict where a sovereign may edit; use backups.

Example multiple model configurations: copy an entry in the kings array, change its ID and provider credentials/model, then enable it. CLI commands remain file-only, administrator-controlled executable and argument lists. See PROVIDERS.md.

Players can type `@king_1 join`, `@king_1 leave`, or `@king_1 pay tax` near the King. Payment is voluntary and transfers actual bread once per day.

## Mod Menu configuration screen

Mod Menu is optional. With it installed, Artificial Sovereignty's **Configure** button opens a settings screen; without it, nothing changes. The mod is compiled against Mod Menu `22.0.0-rc.3` (the 26.4 line, still a release candidate) and declares it under `suggests`, not `depends`. **Not yet tested in a real client.**

**Before a world is open (title screen)** the screen edits this installation's `config/artificial-sovereignty/` files. Pages: General (`server/updates.json`), AI Providers (each King's provider, model, endpoint and key variable name), AI Settings (`providers.json`), Kingdoms (add, remove, enable and starting settings of each King, plus `rules/succession.json`), World (`config.json` world rules, `rules/dimensions.json`, `gameplay/navigation.json`, `gameplay/construction.json`, `gameplay/housing.json`), Performance (`config.json` limits, `server/performance.json`), Gameplay (`config.json` rules, `rules/players.json`, `gameplay/economy.json`, `gameplay/farming.json`, `rules/warfare.json`, `rules/governance.json`) and Diagnostics (which files loaded, which drafts are invalid, and whether each King's key variable is set).

- Edits are kept in a draft. **Save** checks every changed file with the same validation the server uses at load and writes nothing if any changed file is invalid; the problem is shown at the bottom. A value that cannot be parsed (text in a number field) turns red and never enters the draft. **Cancel** discards the draft. **Reset to defaults** restores the page's single values in the draft; Kings, lists and maps are kept.
- Only single values can change. CLI commands, starting items, protected areas, provider fallbacks, prices and other lists or maps stay file-only. A King's ID cannot be renamed.
- A file that fails to load is shown with its error and stays read-only; the screen never rewrites it.
- Opening the screen creates any missing file with its defaults, as the server does at startup.
- API keys: the screen stores only the **name** of an environment variable (`apiKeyEnvironmentVariable`); a value that does not look like a variable name, such as a pasted key, is rejected. The screen shows only whether that variable is set in this game's environment, never its value.
- **Test connection** and **Discover models** ask the King's configured endpoint (as currently drafted) for its model list (Ollama `/api/tags`, OpenAI-compatible `<endpoint>/models`, Anthropic and Gemini listings), with a 10-second timeout, off the render thread. No tokens are spent. CLI Kings cannot be tested here; use `/sovereignty provider <king> test` in a world. An OpenAI-compatible server without a `/models` route fails the test even if chat works.
- Saved files apply when a singleplayer world next starts (each world start reloads the files); `server/updates.json` is read each time the updater runs, and its startup check happens at the next game start. A world's own `serverconfig/artificial-sovereignty/` copy still overrides the global file. A dedicated server reads its own config folder; this screen does not edit it.
- Removing a King only removes it from `config.json`; worlds that already hold its kingdom keep their saved state. Disabling is the gentler choice.

**While a world is open** (singleplayer or multiplayer) the running server owns the settings in memory, so the screen does not edit files or show server values. It explains this and offers **Open operator panel**, which sends `/sovereignty panel`; the server checks operator permission and answers with its redacted panel (see ADMIN_GUIDE.md).

## Housing (`gameplay/housing.json`)

Optional bed rules (roof, enclosure, interior air, entrance, hazard radius), the bed recheck interval, fatigue, citizen characteristics, personal traits (loyalty, favourite food, history) and aging with natural death. All are off by default and re-read by `/sovereignty reload`. See [ECONOMY.md](ECONOMY.md#housing-and-population).


## Farming (`gameplay/farming.json`)

`vanillaFoods` (true) lets vanilla foods pay upkeep by hunger value: cooked beef, cooked porkchop and pumpkin pie are 2 bread units; other cooked meat and fish, baked potatoes, apples, carrots, golden carrots and raw beef, porkchop, mutton or rabbit are 1. Foods that can poison, that leave a bowl or bottle, or that restore 2 hunger or less are left out. Set it to `false` for the old bread-only economy. `upkeepFoods` (empty) overrides single items (1–8 units, at most 32 items), for example `{"cooked_cod":2}`. Daily upkeep takes the cheapest accepted food first. Recruitment still costs bread. `allowHunting` (false) enables the `hunt` primitive. Re-read by `/sovereignty reload`. See [FARMING.md](FARMING.md).

Upkeep is paid from the citizen's own inventory, then from the King's if the citizen stands beside it, then from one loaded registered storage of the kingdom in the same dimension (storages registered with category `food` first; treasuries never pay). Recruitment's bread comes from the King or one such storage. Withdrawals are ledgered, so they are never reported as theft.

## Chunk loading (`server/loading.json`)

Minecraft only simulates chunks near a player, so without help a kingdom freezes whenever nobody is near it. The mod keeps kingdoms alive with short chunk tickets, refreshed every 5 seconds, that expire by themselves once a kingdom falls, a citizen dies or the setting is turned off. The tickets are not saved with the world; the spots they cover are.

| Key | Default | Meaning |
|---|---|---|
| `claimChunks` | `2` | Chunks around each founded claim's centre kept fully simulated (2 = a 5×5-chunk area, 80 blocks across). `0` turns it off. Max 8. |
| `bodyChunks` | `1` | Chunks kept simulated around each King, and around citizens that wander out of range, like a small player view. `0` turns both off. Max 4. |
| `strayLoaders` | `8` | Most citizens per kingdom that keep their own chunks loaded while they are out of range of both the claim and the King (scouts, miners, a citizen who wandered off). Citizens in range need no ticket of their own. `0` turns it off. Max 64. |

Every King keeps his chunks loaded, always. His last seen spot is saved, so after a restart his area loads again and he wakes up even with nobody near. A citizen out of range remembers where it was, too, so it wakes after a restart and can walk home. Each simulated chunk costs server time like a chunk near a player; lower `strayLoaders` on a busy server.

## Memory (`server/memory.json`)

`detailedMegabytes` (100, 8–4096) caps each kingdom's detailed event journal on disk. When it is full, the oldest days are folded into permanent one-line daily summaries (counts per kind of event plus the notable events word for word) before the detail is deleted. `recall` searches the summaries and all the remaining detail. See [MEMORY.md](MEMORY.md).

## Discord feed (`discord.json`)

Optional. Paste a webhook URL from a private Discord channel (Channel settings → Integrations → Webhooks → New Webhook → Copy Webhook URL), then run `/sovereignty reload` or restart:

```json
{ "webhookUrl": "https://discord.com/api/webhooks/<id>/<token>", "mutedCategories": [] }
```

- **Posted:** important events (deaths, succession, wars, treaties, starvation, recruitment, new recipes and other notable events), the King's chat replies and new objectives, players speaking to a King (`player_speech`), and errors: rejected or failed decisions, provider errors, stuck citizens, stalled jobs, quarantined jobs and state recovery. Routine noise (observations, action failures, damage) is not posted.
- **Muting:** add a category to `mutedCategories` to stop it, for example `["recruitment", "king_message"]`. Category names are the ones in brackets in the memory files.
- **Batching:** lines are batched into one message every 3 seconds and follow Discord's rate limits. If Discord is unreachable, at most 300 lines wait; older ones are dropped and counted.
- **Privacy:** player chat and the model's words are sent to Discord. Nobody is pinged, whatever a King or player writes.
- **Server-only:** the URL is a secret. It is never sent to game clients, is not in the in-game settings editor and is never logged. Only Discord webhook URLs are accepted. An invalid file is reported in the log and turns the feed off; the mod keeps running.

## Retaliation (`rules/retaliation.json`)

`huntPlayer`, `seizeFromContainer`, `harmPet` and `entomb` (all true) switch the four retaliation actions on or off one by one. `maxPerPlayerPerDay` (1, 0–20) is how many completed retaliations (a pet killed, a player walled in, a container seized) one kingdom may carry out against one player per game day. `respawnGraceSeconds` (60) leaves a freshly respawned player alone. Nothing is ever done to an offline player. The server's `allowPlayerHostility`, protected areas, other kingdoms' claims and creative or spectator mode always win. See [GOVERNMENT.md](GOVERNMENT.md).

## Starter library (`library/`)

Ready-made jobs (`library/jobs/*.json`) and buildings (`library/buildings/*.json`) that a King may adopt by name with `"adopt"`. The mod copies its 12 jobs and 5 buildings there on first start and never overwrites a file that exists, so you can edit, delete or add entries; a file that fails validation is skipped and logged. Job files are ordinary behavior templates plus a `summary` line; building files are ordinary blueprints plus a `summary`. Nothing in the library is assigned automatically. See [BEHAVIORS.md](BEHAVIORS.md).

## Economy (`gameplay/economy.json`)

`config/artificial-sovereignty/gameplay/economy.json` is optional and re-read by `/sovereignty reload`. Missing fields take their defaults.

- `allowCurrencies` (true): Kings may declare a named currency backed by a real item.
- `allowDeals` (true): Kings may propose, accept and deliver deals (trade contracts, tribute) with each other.
- `wageBackpayDays` (7, 1–30): most days of unpaid wages one `collect_wages` can collect; older unpaid days are forgiven.
- `dealProposalDays` (5, 1–30): days an unanswered deal proposal stays open.

See [ECONOMY.md](ECONOMY.md#money-wages-and-budgets).

## Construction (`gameplay/construction.json`)

Optional outpost caps (`maxOutposts`, `maxOutpostRadius`, `maxOutpostDistance`) and the per-project scaffold cap (`maxScaffoldBlocks`). Re-read by `/sovereignty reload`. See [CONSTRUCTION.md](CONSTRUCTION.md#server-settings-constructionjson).

## Navigation (`gameplay/navigation.json`)

`config/artificial-sovereignty/gameplay/navigation.json` is optional and re-read by `/sovereignty reload`. Missing fields take their defaults; an invalid value (out of range) is rejected like other settings files.

- `allowBuilding` (true): lets citizens place `bridge` and `scaffold` blocks from their own inventory. Placement still needs the kingdom's normal edit rights (`allowWorldEdits`, own claim, outside protected areas).
- `maxBridgeLength` (16, at most 64) and `maxScaffoldHeight` (20, at most 32): caps for one bridge or scaffold step.
- `allowVehicles` (true): lets citizens mount boats, minecarts and tamed saddled horses, place carried boat or minecart items, and ride them. See [BEHAVIORS.md](BEHAVIORS.md#travel-exploration-and-geography).

## Goals (`gameplay/goals.json`)

Every King is told a goal on each review, and decides for itself how to pursue it. The default `goal` is "Grow your kingdom to as many citizens as you can feed and house." Set `goal` to `""` to give no goal and let each King choose its own. `perKing` sets a goal for particular Kings by ID, for example `{"goal":"","perKing":{"king_1":"Build the largest kingdom you can."}}`; a blank entry gives that King no goal. Each goal is at most 300 characters. Re-read by `/sovereignty reload`.

## Settlement (`gameplay/settlement.json`) and survival (`gameplay/survival.json`)

`gameplay/settlement.json`: `minKingdomSeparation` (256 blocks, 0-4096, 0 = off), `scoutingDays` (1, 0-7, 0 = found the claim at the spawn point at once) and `scoutRadius` (128, 16-512). `gameplay/survival.json`: `escapeHazards` (true) and the opt-in `eatBelowHealth` (0 = off, up to 19). Both are re-read by `/sovereignty reload` and editable from the operator panel. See [SETTLEMENT.md](SETTLEMENT.md).

## Warfare (`rules/warfare.json`) and succession (`rules/succession.json`)

`rules/warfare.json` controls friendly fire, war destruction, plunder, prisoners and territory transfer; destruction and plunder are off by default. See [WARFARE.md](WARFARE.md#warfarejson). `rules/succession.json` controls succession modes, successor models, instability, reserved King slots, secession, mergers and re-founding; everything that can split or merge kingdoms is off by default. See [GOVERNMENT.md](GOVERNMENT.md#successionjson). Both are re-read by `/sovereignty reload`.

## Dimensions (`rules/dimensions.json`)

Where citizens may edit blocks outside their home dimension (`foreignEdits`: `none`, `near_portals` (default) or `anywhere`; `outpostRadius` 96), whether they may fill end portal frames outside their claim (`endPortalFrames`, true), extra modded portal block ids (`portalBlocks`) and the dimensions where nether portals may be lit (`netherPortalDimensions`). Re-read by `/sovereignty reload`. Protected areas and other claims always apply. See [DIMENSIONS.md](DIMENSIONS.md#dimensionsjson).
## Updates (`server/updates.json`)

`enabled` (false), `checkOnStartup` (true), `autoInstall` (false), `includePrereleases` (false). Nothing contacts GitHub unless `enabled` is true. The file is re-read by each `/sovereignty update` command. See [UPDATES.md](UPDATES.md).

## Performance (`server/performance.json`)

`config/artificial-sovereignty/server/performance.json` is created with defaults on first start and re-read by `/sovereignty reload`. An invalid file stops loading instead of being reset. Missing fields take their defaults.

- `citizenUpdatesPerTick` (8): at most this many worker updates run in one server tick. Workers are spread across ticks; anyone deferred by the budget runs first on the next tick. At 8 per tick and a 20-tick interval, about 160 near workers update at full rate; beyond that every worker slows evenly.
- `nearDistance` (64 blocks): a loaded worker within this distance of a player in the same dimension is tier 0 (`nearIntervalTicks`, 20). Other loaded workers are tier 1 (`farIntervalTicks`, 60). Unloaded workers are re-checked every `unloadedRecheckTicks` (100); with `unloadedSimulation` enabled they become tier 3 and accrue estimated production (see [PERFORMANCE.md](PERFORMANCE.md)). Kings still step on every kingdom pass (once per second).
- `pathfindsPerTick` (16), `blockScansPerTick` (50000), `blockPlacementsPerTick` (128): per-tick budgets for path searches, block positions scanned and block changes made during worker steps. Once one is spent, the remaining due workers wait for the next tick.
- `idleIntervalTicks` (200): a worker without a template, or whose template finished or stopped, is checked this often instead of every tier interval. It wakes on the next tick after the King assigns it work.
- `unloadedSimulation` (`enabled` false, `intervalTicks` 1200, `maxCatchUpDays` 3, `productionScale` 0.5, `offlineRecruitment` false): abstract simulation of unloaded workers. See [PERFORMANCE.md](PERFORMANCE.md).
- `elevatedMspt` (40) / `severeMspt` (48), `elevatedSlowdown` (2) / `severeSlowdown` (4): when the server's 100-tick average MSPT crosses a threshold, worker intervals are multiplied. It recovers one level at a time once the average drops below 85% of that level's threshold.

Limits: actions are paced in steps of one worker update, so a far or throttled worker's `wait`, walking and the 130-step action timeout take proportionally longer in real time. A hungry worker steps a third as often, as before. The throttle only slows this mod; vanilla villager AI is unaffected. `/sovereignty perf` reports measured numbers and a headroom estimate, never a guaranteed population.
`config/artificial-sovereignty/rules/governance.json` holds the server's switches for law and civic mechanics. It is created with defaults, re-read by `/sovereignty reload`, and an invalid file stops loading instead of being reset (the error names the field). Missing fields take their defaults, so older files keep working.

| Field | Default | Meaning |
|---|---|---|
| `allowForcedFines` | `false` | When false, a law's `fine` response is only a demand the player may pay with `@king_1 pay fine`. When true, a King loaded within 16 blocks collects the owed bread from the offender's inventory. |
| `disabledEvents` | `[]` | Law events that never fire on this server, e.g. `["sprint","curfew"]`. |
| `disabledResponses` | `[]` | Law responses that are skipped, e.g. `["exile","detain"]`. |
| `playerDetention` | `record` | `off`: players are never detained. `record`: detention is a recorded sentence the player is asked to serve in the King's prison; leaving it is an `escape` law event. `effects`: additionally, a detained player outside the prison but inside the claim gets brief Slowness II (not in creative). Players are never teleported, enclosed or held. |
| `allowArrests` | `false` | Citizens (`arrest`/`escort_prisoner` primitives) and player officers with the `arrest` power may arrest players. Arrests also need `playerDetention` other than `off` and the `trial` response enabled. |
| `allowBounties` | `false` | Kings may post bounties. Also needs `allowPlayerHostility` in config.json. |
| `allowRebellion` | `false` | Disloyal citizens may go on strike. |
| `allowLeadershipChallenge` | `false` | A long majority rebellion may crown a rebel leader in place of the King (needs `allowRebellion`). |
| `rebellionLoyalty` | `25` | Loyalty (0–100) below which a citizen joins a rebellion. |
| `rebellionSharePercent` | `50` | Share of citizens that must be disloyal for a rebellion to start. |
| `challengeAfterDays` | `3` | Days a majority rebellion lasts before its leader challenges. |
| `fineExpiryDays` | `0` | Unpaid fines lapse after this many days; 0 keeps them. |
`config/artificial-sovereignty/rules/governance.json` holds `allowForcedFines` (default `false`). When false, a law's `fine` response is only a demand the player may pay with `@king_1 pay fine`. When true, a King loaded within 16 blocks collects the owed bread from the offender's inventory. It is re-read by `/sovereignty reload` with the other files.

## Files, versions and reload

Every file in `config/artificial-sovereignty/` (`config.json`, `providers.json`, `server/performance.json`, `rules/players.json`, `gameplay/housing.json`, `rules/succession.json`, `rules/governance.json`, `king-overrides.json`, `rules/world-access.json`) is created with defaults when missing and carries `"configVersion"`.

- **Migration and backup**: a file with an older (or no) `configVersion` is migrated in memory and validated. Only then is the original copied to `<name>.v<N>.bak` (once) and the file rewritten at the current version. Keys this build does not know are kept. A file that fails validation is left untouched.
- **Newer files** (a `configVersion` above what this build reads) are refused, never downgraded.
- **Invalid values**: loading fails with the file's path and the reason (for example `citizenUpdatesPerTick must be 1-512`). `/sovereignty reload` loads every file before applying any, so one bad file keeps all previous settings and the chat message names the file and the cause. An invalid file is never reset.

## Per-world settings

While a world runs, any of these files placed in `<world>/serverconfig/artificial-sovereignty/` replaces the global file of the same name for that world. Edits from the panel or commands are written back to the file that was read (the world copy when one exists). Defaults are only generated in the global directory. If the world's files are invalid when the server starts, the global settings stay in force and the error is logged; fix the files and run `/sovereignty reload`. The Mod Menu screen's Diagnostics page shows which files loaded.

## Per-King overrides (`king-overrides.json`)

```json
{"kings": {"north": {"succession": {"memory": "inherit_facts"}, "players": {"allowContracts": false}}}, "configVersion": 1}
```

Each override replaces single-value fields of `rules/succession.json` or `rules/players.json` for that King only; the merged result is validated like the global file at load and reload. Only these two sections are supported: housing rules are shared between kingdoms (bed reservations are global) and performance budgets are server-wide, so neither has a per-King override.

## Dimension permissions (`rules/world-access.json`)

`allowedDimensions` lists the dimensions (namespaced IDs such as `minecraft:the_nether`) where Kingdoms may edit blocks and send citizens through portals. An empty list (the default) allows every dimension. Operators can change it with `/sovereignty dimension allow|deny <id>` or `/sovereignty dimension all`, or from the panel. Allowing one dimension while all are allowed restricts Kingdoms to the listed ones.

`wildernessTrees` (default `true`) lets citizens fell trees, logs and leaves on land no kingdom claims, the way a player could. Protected areas and other kingdoms' claims still forbid it. Set it to `false` if citizens should only cut trees inside their own claim; on a shared server, add `protectedAreas` around player builds made of logs. `wildernessPaths` (default `true`) likewise lets a citizen whose way is blocked dig natural ground, bridge gaps and pillar up on unclaimed land.

## Example configurations

[config-examples/](../config-examples/README.md) holds complete sets: single Ollama, two local Kings (`two-kings.json`), multiple providers with fallbacks and budgets, peaceful, warfare (with per-King overrides), low-resource, dedicated server, large population and player-protected. None contains a credential. The test suite validates every file.

## Two-King playtest

Back up your config and use a fresh world. With Ollama running locally and `llama3.2` installed, copy [two-kings.json](../config-examples/two-kings.json) to `config/artificial-sovereignty/config.json` before launching. The example enables both rulers and sends each its own requests to the same local model. Change either model to another one you have installed to compare them.

Both Kings have equal supplies, two starter beds and enough bread to recruit a worker if the terrain allows. They pursue the default goal in `gameplay/goals.json` in their own way; blank it to let them choose their own. World edits and inter-kingdom warfare are enabled. Player hostility is disabled. Use `/sovereignty status` to find the claims and try `@north laws`, `@south offers` or `@north join`. The IDs do not prescribe their spawn locations. With the default `gameplay/settlement.json` the second King appears only at least 256 blocks from the first (walk that far, or lower `minKingdomSeparation`), and each King scouts for up to one in-game day before founding its claim; set `scoutingDays` to 0 for claims at the spawn points. See [SETTLEMENT.md](SETTLEMENT.md).
