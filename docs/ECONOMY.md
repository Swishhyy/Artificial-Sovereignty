# Economy

## Logistics

Kings can name real containers as storage, count what they hold, and have citizens carry items between them. Nothing is created: every count is read from a real container, and every move is a physical transfer by a walking citizen.

### Storage registry

```json
{"storage":{"granary":{"x":10,"y":64,"z":-20,"category":"food"},"old_chest":""}}
```

- Each name (lowercase `a-z0-9_-`, up to 32 characters) must point at a block entity that is a container (chest, barrel, shulker box, furnace and so on). It must be inside the King's claim, in the King's dimension, and in a loaded chunk when the decision is applied. Otherwise the whole decision is rejected with the reason.
- `""` forgets a name. Forgetting an unknown name rejects the decision. At most 24 storages.
- `category` is a free label for the King's own use, except `treasury`, which marks government reserves (see [Money, wages and budgets](#money-wages-and-budgets)).
- Re-registering a name at the same position keeps its counts and clears a DESTROYED flag. Moving it clears the counts.
- A double chest registered at either half is counted and used as the whole 54-slot chest while both halves are loaded (only the registered half otherwise). Registering both halves under two names counts the same items twice. Department budgets apply to `transfer_items` at either half. The first count after this change on an older save may journal the other half's contents once as a change made outside logistics.

### Inventory index

Counts are taken only when a citizen is at a storage in a loaded chunk: with `inventory_storage`, and whenever `haul` or `build_project` uses it. The mod never reads unloaded chunks and does not refresh counts in the background. Only ordinary stacks (no custom names, enchantments or other components) are counted, the same stacks that can be moved.

The `storage` observation section (1200 characters) shows:
- totals over intact counted storages;
- each storage with its counts and age ("counted today", "counted 3d ago");
- "STALE" when counts are more than 2 days old;
- "never counted";
- "DESTROYED" when a citizen found the loaded position empty of any container.
- free slots at the last count (capacity).

### Logistics observation

The `logistics` section (1800 characters) is built only from the kingdom's own records:
- **shortages**: per item, what unfinished projects still miss plus open material requests to storages, minus the indexed totals;
- **surplus**: the largest indexed stocks no project or request needs;
- open material requests and named routes;
- **indexed stock change by day**: a snapshot of indexed totals is kept for each of the last 8 days on which anything was counted, and the day-over-day change is shown. This mixes production, consumption, hauling to uncounted places and re-counts, and is labelled so;
- each storage's in/out ledger (what citizens deposited and withdrew there, at most 32 items each);
- the last 12 citizen transfers (who, what, where, which day).

The `recipes for shortages` section (900 characters) shows the live crafting/smelting recipes for the four largest shortages, so the King can trace them back to raw materials. It does not plan a production chain.

### Changes made outside logistics

Citizens re-count a storage right after every transfer they make. When a citizen later opens it and the contents differ from that count, the difference (for example `bread -4, dirt +3`) is journaled as a `storage` event: it was made by a player, a hopper, a plain `transfer_items`, or theft. The mod cannot tell which, and does not accuse anyone.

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

### Material requests

```json
{"requests":{"stone_for_hall":{"item":"minecraft:cobblestone","count":128,"to":"project:hall","from":"quarry","priority":5},"old":""}}
```

- At most 16 open requests. `to` is a registered storage or `project:<id>`; `from` is an optional source storage; `priority` -100..100; `""` cancels. Unknown storages, projects or items reject the decision.
- A citizen running `deliver_request` (optionally `id=<request>`, else the highest priority, then oldest) hauls one load of up to 64 with the same `haul` code: from `from`, or the counted storage in its dimension indexing the most of the item. A delivered load is added to the request; the request closes and is journaled once complete.
- If the target project was cancelled, the next `deliver_request` on it closes the request and journals how much was delivered. Items already hauled stay where they are, and the hauler keeps what it carries; nothing is handed back automatically.

### Transport routes

```json
{"routes":{"north_road":["farm","bridge","town"],"old":""}}
```

A route is 2–16 of the King's named places (see `places`), at most 8 routes. `follow_route route=north_road` walks it, optionally `reverse=true`, starting from the stop nearest the walker, with the same short loaded-chunk hops as `travel`. `haul` and `deliver_request` accept `route=<name>`: once loaded, a hauler whose target is more than 64 blocks away follows the route first, then walks to the target. Every stop must be in the walker's dimension and legs are bounded like `travel` (512 blocks).

### Limits

- `haul` moves at most 64 items of one kind per action. It does not split a load across several storages or accept a partial delivery.
- Storage positions must be within 64 blocks of the worker when the action starts. Use `travel` for longer trips.
- Haulers carry items in their own villager inventory, so its capacity bounds each load.
- There is no standalone `reserve_items` primitive. Reservations are made automatically by `haul` and by `build_project` fetches.
- Reservations are transient and not tied to projects; cancelling a project does not release them early (they expire on their own).
- Not yet tested in game; the reservation, index, history, request and ledger bookkeeping are unit-tested.

## Money, wages and budgets

```json
{"economy":{"currency":{"name":"crown","item":"minecraft:gold_nugget"},
  "wages":{"builders":{"item":"currency","count":2}},
  "budgets":{"builders":{"minecraft:oak_planks":64}}}}
```

Each key is optional and replaces only what it names.

- **Currency** (needs `allowCurrencies`): a name for a real backing item. There is no virtual balance: one crown *is* one gold nugget in some inventory. In `requests`, `wages`, `budgets` and `deals`, the item `"currency"` resolves to the backing item. Standing `offers` take the backing item ID directly. Other Kings see each declared currency in their `economy` section. `""` withdraws it.
- **Reserves**: storage registered with category `treasury`. The `economy` section shows what treasury storage held at its last counts.
- **Wages**: daily pay per existing department (`""` ends it). Pay is owed from the day the wage was set; changing the amount keeps that date. A member running `collect_wages` (optionally `storage=<treasury>`, else the counted treasury in its dimension holding the most) walks there and takes whole days owed, at most `wageBackpayDays`. A short treasury pays the days it can; the shortfall is reported and journaled once per department per day. Wages are only paid when a citizen collects them in person; nothing is paid by a background task.
- **Department budgets**: until any budget exists, treasury storage is open to every citizen. Once one exists, only budgeted departments may take budgeted items from treasury storage, up to the daily amount; the King himself and wage collection are exempt. The `economy` section shows what is left today. Budgets reset each game day and do not limit non-treasury storage.
- **Embargo**: there is no separate economy embargo any more. Refusing trade without hostility is a diplomatic sanction (`"foreign":{"sanction":[...],"lift":[...]}`, see [DIPLOMACY.md](DIPLOMACY.md#sanctions)); `economy.embargo` is rejected with a message pointing there. An `embargo` list in a save made by an earlier wave-3 build is moved into the kingdom's sanctions when the world loads.

## Deals between Kings

```json
{"deals":{"propose":{"grain_for_iron":{"to":"king_2","give":"minecraft:wheat","quantity":32,"receive":"minecraft:iron_ingot","price":4,"times":3,"everyDays":7}},
  "accept":["king_2:their_id"],"reject":["king_2:other_id"],"cancel":["grain_for_iron"]}}
```

- A deal is a binding exchange: the proposer gives `quantity` of `give`, the other King gives `price` of `receive`. Either side may be omitted, which makes tribute or a gift. `times` (1–64) deliveries, `everyDays` (0–30) schedules one per period; 0 means all may be delivered at once.
- Proposals live with the proposer (at most 12 open); the other King is journaled and reviews soon. It accepts or rejects by `proposer:id`. Negotiation is reject plus a new proposal. Unanswered proposals expire after `dealProposalDays`.
- `deliver_to_king deal=<proposer:id>`: a carrier (caravan) from either side walks to the other King, which must be loaded within 48 blocks (use `travel` or `follow_route` first), and makes one all-or-nothing exchange between its own inventory and that King's. Both trade books and journals record it.
- Missed scheduled deliveries are shown as `MISSED` in the `deals` section and journaled once each to both Kings as a `breach`. A late delivery clears the count. Cancelling an accepted deal breaks it, and the deal records who broke it. Consequences are up to the Kings.
- Deals are refused under hostility or a sanction (either side's), and when `allowDeals` is off.

## Trade records

Every taken offer (citizen or player) and deal delivery is recorded for both sides. The `trade` section (1500 characters) shows per-partner import and export totals (at most 16 partners), how often each of this King's offers was taken, the last 12 exchanges, and how often other Kings' offers were taken, as a public demand signal.

### Limits

- Deals are delivered only between loaded Kings in the same dimension; there is no off-screen caravan.
- Nothing enforces a breached deal or unpaid wages beyond journaling; Kings decide what to do.
- Not yet tested in game; parsing, scheduling, budgets, wages, trade books and persistence are unit-tested.

## Housing and population

Recruitment needs a founded claim (a scouting King cannot recruit yet, see [SETTLEMENT.md](SETTLEMENT.md)); otherwise it is unchanged: the King pays 5 bread (`rules.recruitmentBread`) from its own inventory, the kingdom must be under its population limits, and with `requireDedicatedBed` or `requireSafeBed` on (the default) there must be a free valid bed within 12 blocks horizontally and 5 vertically of the King, on land the kingdom may edit. The citizen spawns on that bed and owns it.

### Bed rules

A bed is valid when:

- both halves are present, the foot's head half is a bed head with the same facing, and it is checked in the dimension where it was assigned;
- block light at the foot is at least `rules.minimumBedLight` (5);
- no other King or citizen of any kingdom owns it (when `requireDedicatedBed` is on);
- with `requireSafeBed` on: both halves stand on solid blocks, the block above each half is empty, nobody is sleeping in it (only when choosing a bed), there is no lava, fire, soul fire, cactus or magma block within 2 blocks (`hazardRadius`) of either half, and it is reachable. The hazard list is narrower than the one `travel` avoids, so a campfire can light a bedroom. A bed inside the claim with clear headroom and support counts as reachable. A bed outside the claim needs a vanilla path from the King. It is only judged while the King is idle (not walking), in the same dimension and within 32 blocks (Manhattan distance), so the probe never redirects the King.

Optional extra rules in `config/artificial-sovereignty/gameplay/housing.json` (all off by default):

- `roofHeight` (0–16): a solid block within this many blocks above each half.
- `requireEnclosure`: the space above each half cannot see the sky.
- `minInteriorAir` (0–512): this many connected air cells, starting above the bed, within 8 blocks of it.
- `requireEntrance`: walkable space (air, doors or fence gates) above the bed must connect to a cell that sees the sky, or to 8 blocks away horizontally. A sealed room fails with "no open way". Unloaded cells count as closed.
- `hazardRadius` (2, 1–8): how far from either half lava, fire, soul fire, cactus or magma make a bed unsafe (with `requireSafeBed`). Older files without it keep the previous 2 blocks.

### Losing and regaining a bed

Every `checkIntervalTicks` (600, 100–24000) game ticks, for each kingdom whose King is loaded, the server rechecks each citizen's bed. A bed in an unloaded chunk, or one that cannot be judged yet, is left alone. A bed that definitely fails a rule (destroyed, broken, too dark, a hazard placed nearby, and so on) is released. The citizen becomes homeless, one `housing_lost` event is recorded with the reason, and an early royal review is requested. Being homeless has no penalty of its own. `sleep` fails without a bed, `check_condition condition=has_bed` reports false, and with characteristics enabled morale drops. Starvation and other existing rules are unchanged.

In the same check up to 2 loaded homeless citizens look for a free valid bed within 12 blocks of where they stand, on land the kingdom may edit, and move in (`housing_assigned`). Citizens recruited without a bed (both bed rules off) are also homeless and can be housed this way.

The check also counts the beds within the recruitment area around the King: total, free and valid, and failing the rules. When homeless citizens outnumber the free valid beds counted there, the `housing` section reports the shortage, and once per game day a `housing_request` event brings the King's review forward. Nothing is built automatically.

### King observation

- `housing`: housed and homeless counts with up to 8 homeless citizen IDs, the last bed census, up to six recent housing problems with the game day, and how rehousing works.
- `injured`: loaded members below full health with their health, so the King can order `treat` (see [FARMING.md](FARMING.md#medical-help-and-alarms)).
- `alarm`: whether the kingdom alarm is raised, by whom and for how long.
- `citizen condition`: only when fatigue, characteristics or personal traits are on. With personal traits it adds age, loyalty, favourite food and the latest history line. For up to 12 citizens: days since sleeping, fatigue, morale and proficiency in the current template, with a note that `sleep` resets fatigue.

### Fatigue (optional)

`fatigueDays` (0 = off, up to 30): a citizen that has not completed the `sleep` primitive for this many game days is fatigued and runs `fatiguedStepPercent` (50, 10–100) of its normal behavior steps per update, at least one. Completing `sleep` resets the count. Citizens already alive when fatigue is enabled start counting from the first housing check. The King is never fatigued.

### Characteristics (optional)

`characteristics` (false): when on, each citizen counts successful actions in each template it runs (at most 16 templates, the least practised is forgotten first).

- Proficiency: 100% plus 1% per `actionsPerProficiencyPercent` (10) successful actions in its current template, capped at `maxProficiencyPercent` (150, 100–300).
- Morale (0–100): 100 minus `hungerMoralePenalty` (20) per unpaid upkeep day, minus `homelessMoralePenalty` (30) while homeless. Pace scales from 50% at morale 0 to 100% at morale 100.

Steps per update = base steps × fatigue × proficiency × morale pace, rounded, at least 1 and never above `limits.maxBehaviorStepsPerTick`. The base is the existing 8, or less if the limit is lower, so proficiency above 100% only helps when that limit is raised above 8. All of this is deterministic arithmetic on saved counters. No model is called per citizen.

### Personal traits, aging and natural death (optional)

`personalTraits` (false): from the next housing check each citizen gets a loyalty (starts at 60, 0–100), an innate favourite food (fixed per UUID from a list of 16 vanilla foods) and a personal history of its last 6 notable events (lost or found a bed, went hungry, was treated, enjoyed a favourite meal). Once per game day loyalty rises by 3 for a fed, housed citizen, and falls by 10 for a hungry and 5 for a homeless one. Eating the favourite food with `eat` adds 5. A citizen below 25 loyalty is disloyal and runs half its behavior steps. Nobody deserts or rebels; loyalty only changes pace and what the King sees.

`lifespanDays` (0 = off, 5–100000): age counts from the first housing check after it is enabled (also for citizens already alive). A citizen dies of old age once its age reaches its personal lifespan, 80–120% of this value, fixed per UUID. Only a loaded citizen can die this way, during a housing check while the King is loaded; an unloaded one dies at the first check after it loads. The death is a real vanilla kill (drops fall) and is reported as `natural_death`, followed by the usual `citizen_death`. The King never ages.

### Limits

- Housing checks run only while the King is loaded. Rehousing searches near the citizen, not the whole claim.
- Census and rehousing scan a 25×11×25 box. Beds farther away are not counted or offered.
- A step is one behavior transition or action attempt, so fatigue and proficiency change how much a citizen can do per update, not walking speed.
- Untested in-game: unit tests cover the rule evaluation (including entrance and hazard radius), reservations, fatigue, characteristics and personal-trait arithmetic. The live block reads, pathfinding and rehousing loop have only been compiled, not played.
