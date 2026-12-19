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
| fell_tree | explicit x,y,z log, else remembered log, else nearest log (radius 1–16); optional replant=true |
| plant_sapling | item (sapling ID), remembered position or x,y,z; plants on top of soil |
| select_tool | block ID or the block at the remembered position/x,y,z; holds the fastest suitable inventory tool |
| harvest_plant | remembered position or x,y,z; berries, cocoa, nether wart, sugar cane, bamboo, cactus, melon, pumpkin |
| breed | species entity ID, optional radius 1–16; feeds two adults real breeding food |
| shear | optional radius 1–16; held shears, nearest woolly sheep |
| milk | optional radius 1–16; empty bucket from inventory, nearest adult cow or mooshroom |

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

## Gathering, farming and livestock

- `fell_tree` walks to the base of a tree and fells up to 64 connected logs of the same block (8 blocks sideways, 32 up), farthest first and the base last. Each log takes as long as survival breaking with the held tool (hardness and tool speed, one attempt per second) and wears the tool. Real drops go into the inventory and overflow falls at the actor. Logs must touch natural (non-persistent) leaves or wart blocks, so log buildings are refused. The actor works from the base and does not climb, which is a simplification for tall trees. With `replant=true` it plants the matching sapling from inventory on the base block; the action fails if no sapling is carried or the ground is unsuitable. Crimson and warped stems are felled but not replanted. One sapling does not regrow 2x2 trees such as dark oak. Trees with more than 64 logs are felled only up to the 64 nearest the base, leaving the rest standing. Without coordinates the nearest log is used even if it belongs to a building or a bare stump, in which case the action fails; pass x,y,z or a remembered log to choose the tree.
- `plant_sapling` plants any item in the saplings tag (including azalea and mangrove propagule) where it can survive.
- `select_tool` compares the held item with every inventory stack for one block and holds the fastest one that can harvest it, or that is faster than a hand for blocks that need no tool. It fails if nothing is suitable or the held item cannot be put away. Efficiency enchantments are not considered.
- `harvest_plant` picks sweet berries at age 2 or above using the vanilla harvest loot table and leaves the bush at age 1. It replants cocoa and nether wart from their own drops. It cuts sugar cane, bamboo or cactus one paced segment per step from the top down, keeping the bottom block, and breaks melons and pumpkins (the stem stays). Wheat, carrots, potatoes and beetroot still use `harvest`.
- `breed` feeds the nearest adults of a species that are ready to breed, consuming one real food item each from inventory (any item the animal accepts; the held item is not used), and succeeds once two are in love. Love lasts 30 seconds, so a slow second approach can let the first animal cool down. Vanilla AI then spawns the baby. It fails without enough food or two ready adults.
- `shear` needs shears in the main hand, shears one woolly sheep and wears the shears. Wool drops beside the sheep; follow with `collect_items item=white_wool` (or the colour).
- `milk` turns one empty bucket from inventory into a milk bucket at an adult cow or mooshroom. Goats are not supported.
- Eggs: chickens lay egg items on the ground, so use `collect_items` with `item=egg`, `blue_egg` or `brown_egg` (chicken variants). Leading animals with a lead is not supported.
- Livestock primitives only work on animals standing where the kingdom may edit.

The King's observation includes a `food` section. It lists bread and other food (any item with food properties) carried by the King and loaded citizens, the daily bread upkeep for the whole population, and how many days the known bread would last if it were all shared. Upkeep is paid from each citizen's own bread or a nearby King, so the runway figure is an estimate. Unloaded citizens are counted as unknown, not as having no food.
