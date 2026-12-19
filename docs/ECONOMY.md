# Economy

## Logistics

Kings can name real containers as storage, count what they hold, and have citizens carry items between them. Nothing is created: every count is read from a real container, and every move is a physical transfer by a walking citizen.

### Storage registry

```json
{"storage":{"granary":{"x":10,"y":64,"z":-20,"category":"food"},"old_chest":""}}
```

- Each name (lowercase `a-z0-9_-`, up to 32 characters) must point at a block entity that is a container (chest, barrel, shulker box, furnace and so on). It must be inside the King's claim, in the King's dimension, and in a loaded chunk when the decision is applied. Otherwise the whole decision is rejected with the reason.
- `""` forgets a name. Forgetting an unknown name rejects the decision. At most 24 storages.
- `category` is a free label for the King's own use.
- Re-registering a name at the same position keeps its counts and clears a DESTROYED flag. Moving it clears the counts.
- A double chest is two containers. Only the half at the registered position is counted and used.

### Inventory index

Counts are taken only when a citizen is at a storage in a loaded chunk: with `inventory_storage`, and whenever `haul` or `build_project` uses it. The mod never reads unloaded chunks and does not refresh counts in the background. Only ordinary stacks (no custom names, enchantments or other components) are counted, the same stacks that can be moved.

The `storage` observation section (1200 characters) shows:
- totals over intact counted storages;
- each storage with its counts and age ("counted today", "counted 3d ago");
- "STALE" when counts are more than 2 days old;
- "never counted";
- "DESTROYED" when a citizen found the loaded position empty of any container.

### Reservations and hauling

| Action | Arguments / effect |
|---|---|
| inventory_storage | `name`. Walks within 3 blocks of the storage and records its contents and the day. |
| haul | `from` (storage), `to` (storage, or `project:<id>` for that project's storage), `item`, `count` 1–64 (default 1). If the hauler carries fewer than `count`, it reserves the shortfall at the source, walks there, takes it into its own inventory, then walks to the target and deposits all `count`. |

- A reservation is held while the hauler or builder walks to the source. Other workers see only the unreserved remainder, so two haulers do not set off for the same last items. Reservations expire after 2400 ticks of world game time and are saved with the kingdom, so a hauler mid-walk keeps its claim across a restart; claims of workers no longer on the roster are dropped at load (see [RELIABILITY.md](RELIABILITY.md)).
- Before leaving, availability is estimated from the live container if it is loaded, otherwise from the last count. On arrival it is checked again against the real container.
- Items the hauler already carries count toward the load. A haul interrupted by a restart therefore goes straight to delivery, and so does a hauler that happened to carry the item already.

### Failures

Failures are reported to the King in recent events:
- the source has too few unreserved items;
- the hauler has no room to carry the load;
- a storage is unloaded, farther than 64 blocks, not editable, or unreachable;
- a storage was destroyed (it is then marked DESTROYED in the index);
- the target is full. The report gives the remaining room, and the hauler keeps what it carries, so nothing is lost.

### Limits

- `haul` moves at most 64 items of one kind per action. It does not split a load across several storages or accept a partial delivery.
- Storage positions must be within 64 blocks of the worker when the action starts. Use `travel` for longer trips.
- Haulers carry items in their own villager inventory, so its capacity bounds each load.
- There is no standalone `reserve_items` primitive. Reservations are made automatically by `haul` and by `build_project` fetches.
- Not yet tested in game; only the reservation and index bookkeeping are unit-tested.

## Housing and population

Recruitment is unchanged: the King pays 5 bread (`rules.recruitmentBread`) from its own inventory, the kingdom must be under its population limits, and with `requireDedicatedBed` or `requireSafeBed` on (the default) there must be a free valid bed within 12 blocks horizontally and 5 vertically of the King, on land the kingdom may edit. The citizen spawns on that bed and owns it.

### Bed rules

A bed is valid when:

- both halves are present, the foot's head half is a bed head with the same facing, and it is checked in the dimension where it was assigned;
- block light at the foot is at least `rules.minimumBedLight` (5);
- no other King or citizen of any kingdom owns it (when `requireDedicatedBed` is on);
- with `requireSafeBed` on: both halves stand on solid blocks, the block above each half is empty, nobody is sleeping in it (only when choosing a bed), there is no lava, fire, soul fire, cactus or magma block within 2 blocks of either half, and it is reachable. The hazard list is narrower than the one `travel` avoids, so a campfire can light a bedroom. A bed inside the claim with clear headroom and support counts as reachable. A bed outside the claim needs a vanilla path from the King. It is only judged while the King is idle (not walking), in the same dimension and within 32 blocks (Manhattan distance), so the probe never redirects the King.

Optional extra rules in `config/artificial-sovereignty/housing.json` (all off by default):

- `roofHeight` (0–16): a solid block within this many blocks above each half.
- `requireEnclosure`: the space above each half cannot see the sky.
- `minInteriorAir` (0–512): this many connected air cells, starting above the bed, within 8 blocks of it.

### Losing and regaining a bed

Every `checkIntervalTicks` (600, 100–24000) game ticks, for each kingdom whose King is loaded, the server rechecks each citizen's bed. A bed in an unloaded chunk, or one that cannot be judged yet, is left alone. A bed that definitely fails a rule (destroyed, broken, too dark, a hazard placed nearby, and so on) is released. The citizen becomes homeless, one `housing_lost` event is recorded with the reason, and an early royal review is requested. Being homeless has no penalty of its own. `sleep` fails without a bed, `check_condition condition=has_bed` reports false, and with characteristics enabled morale drops. Starvation and other existing rules are unchanged.

In the same check up to 2 loaded homeless citizens look for a free valid bed within 12 blocks of where they stand, on land the kingdom may edit, and move in (`housing_assigned`). Citizens recruited without a bed (both bed rules off) are also homeless and can be housed this way.

The check also counts the beds within the recruitment area around the King: total, free and valid, and failing the rules.

### King observation

- `housing`: housed and homeless counts with up to 8 homeless citizen IDs, the last bed census, up to six recent housing problems with the game day, and how rehousing works.
- `citizen condition`: only when fatigue or characteristics are on. For up to 12 citizens: days since sleeping, fatigue, morale and proficiency in the current template, with a note that `sleep` resets fatigue.

### Fatigue (optional)

`fatigueDays` (0 = off, up to 30): a citizen that has not completed the `sleep` primitive for this many game days is fatigued and runs `fatiguedStepPercent` (50, 10–100) of its normal behavior steps per update, at least one. Completing `sleep` resets the count. Citizens already alive when fatigue is enabled start counting from the first housing check. The King is never fatigued.

### Characteristics (optional)

`characteristics` (false): when on, each citizen counts successful actions in each template it runs (at most 16 templates, the least practised is forgotten first).

- Proficiency: 100% plus 1% per `actionsPerProficiencyPercent` (10) successful actions in its current template, capped at `maxProficiencyPercent` (150, 100–300).
- Morale (0–100): 100 minus `hungerMoralePenalty` (20) per unpaid upkeep day, minus `homelessMoralePenalty` (30) while homeless. Pace scales from 50% at morale 0 to 100% at morale 100.

Steps per update = base steps × fatigue × proficiency × morale pace, rounded, at least 1 and never above `limits.maxBehaviorStepsPerTick`. The base is the existing 8, or less if the limit is lower, so proficiency above 100% only helps when that limit is raised above 8. All of this is deterministic arithmetic on saved counters. No model is called per citizen.

### Limits

- Housing checks run only while the King is loaded. Rehousing searches near the citizen, not the whole claim.
- Census and rehousing scan a 25×11×25 box. Beds farther away are not counted or offered.
- A step is one behavior transition or action attempt, so fatigue and proficiency change how much a citizen can do per update, not walking speed.
- Untested in-game: unit tests cover the rule evaluation, reservations, fatigue and characteristics arithmetic. The live block reads, pathfinding and rehousing loop have only been compiled, not played.
