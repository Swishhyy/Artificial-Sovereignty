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

## Reviewing work

Each template records successful and failed actions across the King and workers. A running action counts only when it resolves. The King receives a bounded summary at strategic review, including the most frequently failed state and the previous revision's totals. Operators can read it via `/sovereignty inspect king_1`.

A King may request its own saved designs with `{"knowledge":["template:harvester","blueprint:cottage"]}`. Results share the 5,000-character notes limit. Submitting a changed graph under the same ID restarts assigned actors. An identical graph preserves progress unless the King explicitly reassigns an actor.

## Local actions

After `find_block`, use optional string offsets `dx`, `dy` and `dz` (each from -16 to 16) relative to the remembered block. Explicit x,y,z coordinates take priority. A worker can now till soil then plant directly on that same position with `interact` operations plant_wheat, plant_carrot, plant_potato or plant_beetroot.

Use `place_block` with a door or bed item and optional cardinal `facing`. Hand-operated doors support `interact` with open or close. Both halves must be editable.

Guards can branch on `check_condition` with health_below (health threshold) or hostile_nearby (radius and optional name). A `move_to` target of `hostile:PlayerName` tracks an eligible player within 64 blocks. Use `attack` with the name as a separate action. Permissions are checked during pursuit and combat.

The King also receives daily counts of events such as recruitment, losses and diplomatic messages. Up to 14 active simulation days are retained in the world save. Review prompts include the newest complete days that fit the character budget. Disabling history inheritance resets the counts, recent events and template statistics on succession.

A proposed government is validated against a copy of the existing laws before changes take effect. A rule referencing a missing law invalidates the proposal. A blank office description removes that office. Tax rates and claim radii must be whole numbers.

## Tasks and departments (optional)

The King may keep a task board and define departments, or ignore both. Nothing is created by default.

- `"tasks"` decision field: a list of up to 32 orders. An upsert `{id, description, department?, priority 0-9 (default 5), requires?, dependsOn?, deadlineDay?, assignee?, template?, args?}` replaces the task with that id (a closed task reopens; a claimed one stays claimed unless reassigned to someone else). `{"op":"cancel","id":..}` and `{"op":"release","id":..}` cancel or unclaim. At most 128 open/claimed tasks; the 64 most recent closed tasks are kept unless an active task depends on them. Unknown dependencies and dependency cycles reject the whole decision. Statuses: open, claimed, done, failed, cancelled.
- `"departments"` decision field: `{name: {members, officers?, permissions?, workerQuota?, defaultTemplate?}}`, or `null` to dissolve. Members must be living citizens (never the King), a citizen belongs to at most one department, officers must be members. Permissions are a closed set: `assign_idle`, `release_missing`, `report`. They gate only `manage_department` and grant no server or operator power.

| Action | Arguments / effect |
|---|---|
| claim_task | Claims the highest-priority open task the actor may take: task department is the actor's or none, assignee is the actor or none, every dependency is done, and the named template exists. Ties go to the earlier deadline, then the lower id. Keeps a task already held (one per citizen). If the task names a different template, the actor switches to it and starts at its initial state on the next tick. Fails when nothing is claimable. |
| finish_task | outcome=done/failed, optional note (120 chars); closes the actor's task. Failures go to a short recent-failures list. |
| manage_department | The actor must be an officer, and acts only on its own department. `assign_idle` assigns the default template to idle members (no template, or stopped), never the officer itself, until `workerQuota` members are running it (no quota means all idle members). `release_missing` reopens claimed tasks of the department or its members whose claimant is no longer in the kingdom. `report` stores open, claimed, failed, overdue and idle counts, plus the items the department's active tasks require that the officer is not carrying. |

The King's observation gets a "tasks and departments" section: status counts, overdue tasks, tasks blocked by unfinished dependencies, tasks naming unknown templates, recent failures, and members, idle count, quota and last report for each department.

Limits:
- `requires` and `args` are planning notes. Nothing consumes them, and they are not substituted into template arguments.
- A failed or cancelled dependency blocks its dependents until the King replaces or cancels them.
- "Missing" means dead, that is, removed from the kingdom roster. An unloaded citizen keeps its claim.
- Reassigning a worker with `assignments` does not release its task; use the `release` op.
- Templates and departments are resolved when a task is claimed, so one decision can create a template, a department and tasks together.
- `claim_task` records the task id on the citizen (`taskId`) as a convenience mirror. The board's claimant is authoritative, and a King or officer release can leave the mirror stale.
- An empty board makes `claim_task` fail. Like any action failure, that logs an event and can bring the King's next review forward, at most once per 200 ticks per citizen. Templates that poll for tasks should wait between claims.
- The observation lists claimed tasks whose claimant has died. Tasks with no department can only be reopened by the King's `release` op.
