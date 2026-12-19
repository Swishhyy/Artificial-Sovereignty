# Economy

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
