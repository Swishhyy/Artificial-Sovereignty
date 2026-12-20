# King spawning, settlement and survival

How a King enters the world, chooses where to found its claim, recovers when it has no citizens, and protects itself. Code: `world/settlement/` and `world/survival/`. None of this has been run in a server or client yet; it is compiled and unit-tested only (see [Not tested in game](#not-tested-in-game)).

## Spawning

With `world.automaticSpawn` on, a King is placed either at the center of a newly generated chunk or, as a fallback, beside a player who joins (and every 10 seconds for online players). A site is used only when all of these hold:

- the column is loaded and has open surface ground: room for the body at feet and head, a solid floor, and no lava, fire, magma, cactus, campfire, powder snow, wither rose or berry bush at feet, head or floor;
- the dimension has no ceiling. The Nether's heightmap finds the bedrock roof, so automatic spawns never happen there (a player in the Nether gets their King when they return);
- it is outside every other kingdom's claim radius plus 40 blocks and every protected area plus 32 blocks;
- it is at least `minKingdomSeparation` blocks (default 256) from every other kingdom's center, or from the spawn point of a King that is still scouting. Sites in other dimensions never conflict.

The administrator command `/sovereignty spawn` uses the same rules beside the operator and replies with the status. When no site qualifies the King simply waits for another generated chunk or player position. `/sovereignty status` then shows `not spawned (last site rejected: <reason>)`, for example `too close to another kingdom: 87 blocks from north at 120,40; the server requires at least 256`. Player-adjacent spawn spots are only 80 blocks apart, so with separation on a second King appears once a player stands, or new chunks generate, far enough from the first (the near-player attempt repeats every 10 seconds).

## Scouting and founding the claim

With `scoutingDays` above 0 (default 1 in-game day, 20 minutes), a new King spawns without a claim. Until the claim is founded it cannot edit blocks, house or recruit, and starter beds and starting recruits wait. Its observation has a `founding` section with its spawn point, the time left and the spots it has stood on, each surveyed from loaded blocks only: biome, logs, water and stone within 8 blocks horizontally and 4 vertically, the surface relief, whether the ground is valid and whether another kingdom is too close. A spot within 24 blocks of a remembered one replaces it; at most 6 are kept. Scouting never changes terrain or creates resources.

To move, the King runs its own `kingBehavior` with the usual primitives (`explore`, `travel`). To choose, it sends the decision field:

```json
{"settle": {"x": 120, "z": -40}}
```

The site must lie within `scoutRadius` (default 128) of the spawn point and keep the separation; otherwise the whole decision is rejected with the reason. A `settle` that arrives after the claim was founded (scouting ended while the model was answering) is ignored with a `settle_ignored` event, and the rest of the decision applies. The order is saved and carried out on a later pass once the King stands within 32 blocks of the site in its spawn dimension. If the site then has no valid ground or has become too crowded, the order is dropped, a `settle_failed` event explains why and the King reviews soon.

When scouting time runs out without a founded claim, the claim is founded where the King stands if that spot is valid and within the radius, else at the spawn point. Founding sets the claim (radius 32, capped by `maxClaimRadius`), places administrator-granted starter beds if their spots are loaded and editable, starts the configured starting recruits and records a `founding` event. The center is saved with the kingdom, shown by `/sovereignty status` as `at x,z dimension`, and survives restarts. A King that is unloaded when time runs out is founded on its next loaded pass.

Saves from before this feature have no scouting record and are treated as founded at spawn, exactly as before. Only a new kingdom scouts: a King spawned again for a kingdom that still has a claim or citizens (for example after its King UUID was cleared) is founded at its spawn point at once, as before. With `scoutingDays` 0 the claim is founded at the spawn point immediately.

## Kings without citizens

A King's own `kingBehavior` runs the same primitives as citizens, and strategic reviews continue on schedule whether or not it has citizens. On each housing check the game measures what would stop `"recruit":1`: a claim that is not founded, the per-King or total population cap, a missing free valid bed near the King inside its claim (only when beds are required), or too little bread carried. The result is shown in the `recruitment` observation, always while the kingdom has no citizens. A change in it is journaled as `recruitment_status`; an unchanged blocker adds nothing, so it never causes extra requests. When recruiting becomes possible for a kingdom with no citizens, the King reviews within 2 seconds, and starting recruits that ran out of their 10 attempts get one more. A failed `recruit` now journals the actual blocker instead of a generic message.

## Survival

Kings and citizens are told, as facts (knowledge query `survival`), how falls, lava, fire, drowning and darkness hurt them and that a death loses the member and the bread spent recruiting it. The `harm and deaths` observation counts the last 3 days of harm and deaths by cause (an attacker's entity type, never a player name, or a damage type such as `fall`, `lava` or `drown`), and `citizen_death` and `king_death` events now name the cause and position. Nothing yet steers routes away from a place where members died; the King sees the cause and position and decides.

Protecting members is the King's choice, written as behavior. The condition `hurt_recently` (seconds 1-60, default 10) lets an interrupt react to any damage at once, without a strategic request per hit; `health_below`, `hostile_nearby`, `alarm`, `dark` and `night` and the primitives `retreat`, `assess_threat`, `eat`, `treat`, `travel`, `raise_shield` and `equip_armor` already existed. Retreat and defence use the same permission rules as combat, so protected areas, claims, peaceful relations and the player-hostility setting still apply. Navigation already refuses drops deeper than a safe fall on its straight-line checks (see [BEHAVIORS.md](BEHAVIORS.md)).

### Survival reflexes (`gameplay/survival.json`)

Reflexes run every half second for each loaded King and citizen:

- `escapeHazards` (true): a member in lava, or standing in or on a dangerous block (fire, magma, campfire, cactus, powder snow, wither rose, berry bush), walks to the nearest safe standing spot within 4 blocks. Vanilla pathfinding chooses the route; if none exists nothing else happens. It does not flee creatures.
- `eatBelowHealth` (0, off by default; up to 19): an administrator opt-in. Eating when hurt is otherwise the King's decision (`eat` or `treat` behind a `health_below` or `hurt_recently` interrupt), because it spends food the King may be keeping. When set, a member below this health eats one carried food, at most every 5 seconds, healing as `eat` does. Cooked meat and fish, baked potato, golden carrot, apple, carrot and beetroot are eaten before bread, because recruiting and upkeep spend bread. Harmful foods are never eaten by reflex. It does not clear hunger days. Starvation needs no reflex: daily upkeep already takes carried bread.

## Configuration

`gameplay/settlement.json`: `minKingdomSeparation` (256, 0-4096), `scoutingDays` (1, 0-7), `scoutRadius` (128, 16-512). `gameplay/survival.json`: `escapeHazards` (true), `eatBelowHealth` (0, 0-19). Both are re-read by `/sovereignty reload` and editable in the operator panel's settings scopes. Changing `scoutingDays` affects only Kings spawned afterwards.

## Limits

- Separation is measured between centers and spawn points, not between claim edges; claims grow later and can still come closer.
- The scouting radius bounds the chosen site, not where the King walks while scouting.
- Surveys record only the spot the King stands on every 5 seconds; it learns about other places by walking there.
- `hurt_recently` and the reflex meal cooldown are kept in memory only and reset on restart.
- The hazard escape may compete with the path of the action the member is running; the next action step can replace the escape path.

## Not tested in game

Compiled and unit-tested (separation, scouting bookkeeping, `settle` validation, recruitment blockers and wake-ups, the harm ledger, `hurt_recently`, settings). Not yet run in a server: actual spawn placement and the Nether refusal, scouting surveys, founding at a chosen site and at the deadline, starter beds after scouting, the reflexes, and how real models use `settle`. The CI smoke scripts set `minKingdomSeparation` 0 and `scoutingDays` 0 because their scenarios place Kings side by side and use their claims at once; they do not exercise these features. `scripts/live-model-session.py` keeps the defaults: its `--separation` 320 force-loaded sites satisfy 256, and its Kings scout, but a King that walks out of its force-loaded 64-block square unloads until scouting can end on its next loaded pass.

Checks for the game test pass:

1. Two Kings, defaults: the second spawns at least 256 blocks from the first; status shows the rejection reason meanwhile.
2. Enter the Nether with automatic spawn on and an unspawned King: no King appears on the roof.
3. A new King shows a `founding` section, surveys spots as it moves, and `{"settle":{"x":..,"z":..}}` near it founds the claim there (`founding` event, status `at x,z`); restart and check the center persists.
4. Let scouting time run out: the claim is founded where the King stands or at its spawn point, and starter beds and starting recruits follow.
5. `startingVillagers` 1 and no bread: the `recruitment` section and a `recruitment_status` event name the blocker; give bread and a bed, and the King reviews within a few seconds.
6. Put a citizen in lava and on a magma block: it steps out. With `eatBelowHealth` 6, hurt a citizen carrying cooked beef and bread below 6 health: it eats the beef; with the default 0 it does not. A template with a `hurt_recently` interrupt to `retreat` reacts to a hit without a model request.
