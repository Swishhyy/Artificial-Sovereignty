# LLM-authored villager behaviors

The King defines roles and programs; Java supplies validated deterministic primitives. This example is illustrative, not a predefined occupation.

```json
{
  "id": "collect_wood_v1",
  "initialState": "find",
  "states": {
    "find": {
      "action": "find_block",
      "arguments": { "block": "oak_log", "radius": "12" },
      "onSuccess": "harvest",
      "onFailure": "STOP"
    },
    "harvest": {
      "action": "mine_block",
      "arguments": { "block": "oak_log" },
      "onSuccess": "collect",
      "onFailure": "STOP"
    },
    "collect": {
      "action": "collect_items",
      "arguments": { "item": "oak_log" },
      "onSuccess": "find",
      "onFailure": "find"
    }
  }
}
```

One state invokes one allowed primitive. All arguments are strings. States must have valid transitions. A failed action follows onFailure; a running action retains its state. STOP terminates until reassignment. The runtime runs a bounded number of steps once per second per citizen (maximum eight), slower under hunger.

| Action | Arguments / effect |
|---|---|
| observe | Scan nearby blocks and inventory |
| find_block | block ID, radius 1–16, mature=true for crops; remembers position |
| move_to | target=king/nearest_player/bed/block/king:other_id, or x,y,z |
| mine_block | remembered target or x,y,z; optional block filter; correct tools, real drops |
| collect_items | optional item ID; picks up nearby physical drops |
| place_block | item, remembered position or x,y,z; actual item consumed |
| craft | item; basic recipe reference, or grid (comma-separated row-major IDs / '-' for empty), size 2/3 and optional expected item |
| interact | operation=till/plant_wheat, remembered position or x,y,z |
| transfer_items | target=king/chest, direction=take/give, item, count; chest position optional |
| equip / unequip | item for equip; empty hand required |
| eat / sleep | Bread consumption or travel to assigned bed and sleep |
| attack | optional name; server rules and diplomatic stance determine legal targets |
| check_condition | condition=inventory/hungry/has_bed/block, relevant item/count/block |
| delegate | citizen UUID and template ID |
| send_message | text, optional king destination |
| wait | ticks (20–2400) |
| build | blueprint ID and anchor x,y,z; one block at a time, actual inventory |

A blueprint is a reusable relative block list (max 256 positions). Example:

```json
{"id":"wall","blocks":[{"x":0,"y":0,"z":0,"item":"oak_planks"},{"x":0,"y":1,"z":0,"item":"oak_planks"}]}
```

The King chooses whether to use, revise or discard any design. The runtime bounds distances, checks resource costs and returns failure instead of inventing materials.

## Harvesting and barter

Use `find_block` with a mature wheat, carrot, potato or beetroot crop and then `harvest`. The actor uses the crop's real drops, replants one seed and carries the surplus. Overflow stays in the world.

A King can publish a complete replacement list of offers with a decision such as
`{"offers":{"lunch":{"give":"bread","quantity":1,"receive":"wheat","price":3}}}`.
An empty list expressed as `{"offers":{}}` closes the market. Citizens can approach a King and run `trade` with arguments `king` and `offer`. Players can type `@king_1 offers` and then `@king_1 trade lunch` within four blocks. Both parties need stock and space for the incoming goods. Only ordinary stacks are supported.

## Smelting

Target a nearby furnace and use `furnace` with `operation` set to `input`, `fuel` or `collect` and `item` set to the corresponding item ID. Each successful action transfers one item. For example, load raw iron, supply coal, then collect an iron ingot. Minecraft handles processing time and fuel. Collection waits for output and fails if the product differs.

## Territorial laws

Use `@king_1 laws` or `@king_1 status` for laws, membership and diplomatic standing without a model request. A King can choose any law text. Automatic enforcement requires a supported event and a matching law ID.

```json
{"government":{"laws":{"peace":"Sheathe weapons within town."},"enforcement":{"peace":{"event":"armed","response":"warn","membersExempt":true}}}}
```

Supported events include entry, exit, block_break, harm, sprint, armed and blocking. Held conditions are sampled once per second and fire when observed to start. Repeated starts and block breaks are limited per visitor and event to once every five seconds during a visit. Hostile responses require server permission. Leaving a claim removes the visit record.

## Justice, reputation and treaties

Each kingdom keeps three bounded records, shown to its King at review (`reputation`, `justice`, `treaties` observation sections) and to operators in `/sovereignty inspect`:

- **Reputation ledger**, keyed by player UUID with the last-known name: facts the kingdom observed (entered/left the claim, broke a block in the claim, harmed a citizen or the King, traded, donated, joined/left, paid tax, law violation, fine paid, pardoned) with day stamps. Totals per kind are never trimmed; only the latest 12 facts per player and the 256 most recently active players are kept. There is no like/dislike score: the King reads the facts. Facts are recorded after the existing per-visitor throttles, so repeated breaks within five seconds count once.
- **Criminal records**: every triggered enforcement rule records an offense (law, event, severity, response) with per-law repeat counts. Two responses join warn/report/hostile:
  - `"response":"fine","fineBread":1-64` demands bread. By default the player chooses whether to pay with `@king_1 pay fine` within four blocks of the King. If `governance.json` sets `allowForcedFines` to true, the whole owed fine moves from the player's inventory to the King's when the King is loaded within 16 blocks and the player has enough bread; otherwise it stays a demand. Owed fines accumulate up to 256 bread.
  - `"response":"wanted","wantedDays":1-30` marks the player as wanted until that day. It is a record only: it grants no attack rights (hostility still needs a `hostile` stance and server permission).
  - Optional `"severity":1-5` (default 1) is stored with each offense.
  - `{"justice":{"pardon":["Name or UUID"],"clear":["Name or UUID"]}}`: pardon lifts wanted status and owed fines; clear erases the criminal record. Reputation facts are never erased.
- **Treaties**: `{"treaties":{"propose":[{"id":"pact_1","with":"king_2","terms":"...","expiresDay":40}],"accept":["king_1:pact_1"],"reject":[...],"break":[...]}}`. Treaty keys are `proposer:id`. A proposal reaches the other King as correspondence and becomes active only when that King accepts. Unanswered proposals lapse after seven days; active treaties end after `expiresDay` (checked once per game day). Either party may break an active treaty, which is recorded in both kingdoms' history. The mod never enforces terms. In `messenger` mode, proposals and answers need the two Kings within four blocks of each other; a break is always recorded. Each book holds 32 treaties (ended ones are dropped first) and at most three unanswered proposals per pair of Kings.

Players can also `@king_1 donate` near the King to give the plain (component-free) item stack in their main hand.

Relationships accept `player:<uuid>` as well as `player:Name`; when both exist the UUID entry decides, and a `hostile` law response writes the UUID entry. Records are kept across succession even when `inheritHistory` is false. Treaty summaries repeat only the first 160 characters of terms; the full text arrives once as correspondence. Limits: wanted status does not change citizen behaviour by itself; records hold only what this world observed, and names are last-known display names.

## Reviewing work

Each template records successful and failed actions across the King and workers. A running action counts only when it resolves. The King receives a bounded summary at strategic review, including the most frequently failed state and the previous revision's totals. Operators can read it via `/sovereignty inspect king_1`.

A King may request its own saved designs with `{"knowledge":["template:harvester","blueprint:cottage"]}`. Results share the 5,000-character notes limit. Submitting a changed graph under the same ID restarts assigned actors. An identical graph preserves progress unless the King explicitly reassigns an actor.

## Local actions

After `find_block`, use optional string offsets `dx`, `dy` and `dz` (each from -16 to 16) relative to the remembered block. Explicit x,y,z coordinates take priority. A worker can now till soil then plant directly on that same position with `interact` operations plant_wheat, plant_carrot, plant_potato or plant_beetroot.

Use `place_block` with a door or bed item and optional cardinal `facing`. Hand-operated doors support `interact` with open or close. Both halves must be editable.

Guards can branch on `check_condition` with health_below (health threshold) or hostile_nearby (radius and optional name). A `move_to` target of `hostile:PlayerName` tracks an eligible player within 64 blocks. Use `attack` with the name as a separate action. Permissions are checked during pursuit and combat.

The King also receives daily counts of events such as recruitment, losses and diplomatic messages. Up to 14 active simulation days are retained in the world save. Review prompts include the newest complete days that fit the character budget. Disabling history inheritance resets the counts, recent events and template statistics on succession.

A proposed government is validated against a copy of the existing laws before changes take effect. A rule referencing a missing law invalidates the proposal. A blank office description removes that office. Tax rates and claim radii must be whole numbers.
