# Mining, caves and extraction sites

Citizens can dig tunnels, staircases and branch mines, walk caves, and work extraction sites that the King designates. Everything runs inside the King-authored behavior machine. Nothing here calls a model, and no job, route or target is chosen for the King.

## Shaft primitives

`mine_tunnel`, `mine_staircase` and `branch_mine` start at the miner's feet. They head in `direction` (north, south, east or west), or the way the miner faces when no direction is given.

| Primitive | Shape | Arguments |
|---|---|---|
| mine_tunnel | level tunnel, 2 or 3 blocks tall | length 1–64 (default 16), height 2–3 (default 2) |
| mine_staircase | one block down per block forward, 3 blocks of headroom | depth 1–48 (default 16); refused if it would end within 5 blocks of the world floor |
| branch_mine | main tunnel with side branches both ways every `spacing` blocks | length 1–64 (default 32), spacing 2–8 (default 3), branch 1–32 (default 8), height 2–3; at most 4096 blocks |

Every block is removed the way a survival player removes it:

- The miner walks to the cell behind the block and digs it from there. A tunnel's upper block goes first.
- The block must be harvestable with the held tool when it needs one. The shaft stops and suggests `select_tool block=<id>` if not.
- Breaking takes the vanilla time for that tool: hardness, tool speed, correct-tool rule and Efficiency, one attempt per second. Blocks needing more than 60 attempts stop the shaft.
- Drops come from the block's own loot table with the held tool, so Fortune and Silk Touch apply. They go into the miner's inventory, and anything that does not fit falls at the miner. Each block wears the tool once; Unbreaking applies.
- Each block is a paced step of its own, as with `fell_tree`, so long shafts do not hit the per-state attempt limit.

### Stops and hazards

A shaft stops (fails, with a reason in the King's events) when:

- lava or water is in or touches the next block. With `seal=<block item>` (a full solid block such as cobblestone), the miner instead places a carried block into the liquid within reach, up to 16 times per shaft.
- a cell the miner will walk on has nothing solid under it: an open drop or a cave. The spot is recorded as a cave in geography.
- sand, gravel or another falling block would land on the miner, or keeps refilling the same cell more than 8 times.
- a block is unbreakable (bedrock), protected by claims or protected areas, or holds a block entity (chests, furnaces and the like are never broken).
- the inventory has no empty slot, or the shaft reaches unloaded terrain.

A stopped shaft is not resumed. Running it again re-plans from where the miner now stands.

### Options

- `light=true`: places a carried torch on the floor every `light_spacing` (4–16, default 8) dug slices where the light level is below 8. Without torches the shaft stops ("out of torches").
- `ores=true`: also takes ores exposed in the walls, floor and ceiling of the dug cells, following veins within reach (at most 32 extra blocks). An ore that cannot be taken safely, is out of reach or needs a better tool is skipped, not fatal.
- `site=<name>`: the site must be active, in this dimension and within 48 blocks of the miner. Every block dug is added to the site's yield.

While digging, the miner records exposed ores, hazards and other features in geography every 4 slices, as `explore` does.

## explore_cave

`explore_cave hops=1–32` (default 8) walks a cave in hops. At each hop the explorer considers standing spots in the open air connected to it, within 10 blocks sideways, 6 below and 4 above. Spots must be in loaded chunks, out of the sky's view, solidly floored, and free of liquid and dangerous blocks. It walks to the spot farthest from everywhere it has already been, preferring deeper spots on ties. On arrival it records the cave and the ores, hazards and features it sees in geography. A hop it cannot reach within 30 attempts is skipped, and after 4 such failures the trip ends. The action fails if it never finds open underground space, and succeeds once it has made at least one hop and runs out of new spots or hops.

## Extraction sites

The King manages sites with the `sites` decision field:

```json
"sites": {"north_mine": {"kind": "mine", "x": 10, "y": 12, "z": -40, "resource": "iron_ore", "note": "branch mine"},
          "old_pit": "abandoned", "gone": ""}
```

- `kind` is the King's own label. `resource` is a block ID; without it, any ore counts. `dimension` defaults to the King's.
- A status string sets `active`, `depleted` or `abandoned`. `""` forgets the site. Redefining a site resets its records. At most 16 sites.
- Shaft primitives with `site=` refuse depleted or abandoned sites.
- `fell_tree site=<name>` credits each felled log to the site, so a tree farm is a site with `kind` "tree_farm" and `resource` a log ID such as `oak_log`. `survey_site` then counts visible logs, and `check_condition condition=block_tag tag=minecraft:logs` tells whether a replanted sapling has grown.
- `survey_site site=<name>` (within 48 blocks of the site) counts the site's resource blocks with an exposed face within 8 blocks of the surveyor. None seen marks the site depleted. Some seen makes a depleted site active again. Abandonment is only lifted by the King.
- The King's observation has an "extraction sites" section: each site's kind, resource, position, status, blocks and resource mined, the last survey and when it was last worked.

Depletion is an estimate from what can be seen. Ore hidden behind stone is not counted, so a "depleted" site may still hold buried ore. The King decides where to go next. Geography lists other ore sightings, and templates can branch on `check_condition condition=site_status`.

## Tools and conditions

- Inventory reports (the King's view of citizens, `observe`, admin views) list damaged items with remaining durability, e.g. `iron_pickaxe 40% (100/250)`. `observe` also names the held item. The "tools in hand" observation section lists each loaded citizen's held item and its durability. Unloaded citizens are not reported.
- `check_condition` additions:
  - `tool_durability_below percent=1–100` (default 10): true when the held tool has less durability left, or the hand is empty. Use it to go and craft or fetch a replacement.
  - `dark light=1–15` (default 8): true when the light level at the citizen's feet is below the value.
  - `block_tag tag=<block tag> x,y,z` (or remembered position): for example `minecraft:logs` to see whether a planted sapling has grown, or `minecraft:saplings`.
  - `site_status site=<name> status=active|depleted|abandoned` (default active).
- `mine_block` now takes the vanilla breaking time for the held tool, with Efficiency, instead of a fixed short delay. It refuses to break a block that liquid touches, or one whose falling neighbour would land on the miner.

## Limits

- The miner does not climb, swim or bridge. It relies on vanilla villager pathfinding to reach each standing cell.
- Breaking-time penalties for being underwater or airborne, and Haste or Mining Fatigue effects, are not modelled.
- Torches are placed on the floor only, never on walls.
- Sealing places blocks only into liquid cells. Waterlogged blocks cannot be sealed and stop the shaft.
- Cave exploration sees only open space connected to the explorer through air. It does not cross water or lava.
- Enchanting and enchanted smithing inputs belong to the crafting primitives and are not part of mining.
