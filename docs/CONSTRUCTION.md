# Construction

Kings design blueprints, order them built at sites, and write the templates that build them. The mod supplies placement, progress surveys, reservations and material counts. It never decides what or where to build.

## Blueprints

A blueprint is published with the `blueprint` decision field (at most 64 per kingdom, 256 positions each, x/z within ±16, y −8..16). Each placement may carry an optional `facing` of `north`, `south`, `east` or `west`:

```json
{"id":"porch","blocks":[{"x":0,"y":0,"z":0,"item":"oak_planks"},{"x":0,"y":1,"z":0,"item":"oak_stairs","facing":"south"}]}
```

`facing` applies to blocks with a horizontal facing (stairs, furnaces, chests and similar). Without it they keep their default, which is north for most of them.

The King's observation has a `blueprint materials` section with the item totals of every blueprint (expanded with its default params and parts), one item per placement, for example `porch: {oak_planks=1, oak_stairs=1}`. A blueprint whose parts cannot be expanded, such as one naming a blueprint that does not exist, shows `cannot expand (reason)`. It is capped at 1200 characters. No separate estimate request is needed.

### Parameters, parts, scale and substitution

A blueprint may declare `params` with default values (at most 8). An item is a material slot, and a number of up to 3 digits is a count. A placement item `"$wall"` uses the `wall` material. A blueprint may also include other blueprints as `parts` (at most 16), each at an offset `x,y,z` with `rotation` and `mirror`. A part can repeat (`repeat`, 1–64 or `"$count"`) and shift by `dx,dy,dz` each time. Its own `params` may pass this blueprint's params as `"$name"`. A blueprint needs at least one block or part.

```json
{"id":"fence","params":{"wood":"oak_log","posts":"4"},
 "parts":[{"blueprint":"post","x":0,"y":0,"z":0,"repeat":"$posts","dx":3,"dy":0,"dz":0,"params":{"wood":"$wood"}}]}
```

Expansion happens when a design is used, not when it is published. A missing part is reported at that point. Parts nest at most 3 deep, so include cycles fail. Expanded designs keep x/z within ±64 and y within −16..48 and hold at most 1024 blocks. Expansion does at most 16384 placement steps. A later block replaces an earlier one at the same position, so a part can cut a doorway into a wall.

Projects (and the `build` primitive) choose how to expand:

- `params`: overrides defaults. Material params only take item IDs and count params only take numbers.
- `scale`: 1–3. Each block becomes a scale³ cube, and the origin block's cube grows towards +x, +y and +z.
- `substitute`: at most 8 item→item swaps, for example `{"cobblestone":"stone_bricks"}`. They are applied after params.

On `build` these are the args `scale=2`, `params="wood=birch_log,posts=6"` and `substitute="oak_planks=spruce_planks"`.

### Rotation and mirroring

`build`, and projects, accept `rotation` = 0, 90, 180 or 270 (clockwise seen from above) and `mirror` = `none`, `x` or `z`. Mirroring is applied first, then rotation, the order Minecraft uses for structures. North is −z and east is +x.

- `mirror=x` negates relative x, so east and west swap.
- `mirror=z` negates relative z, so north and south swap.
- `rotation=90` maps a relative (x, z) to (−z, x), so north becomes east.

Facings turn in the same way as positions. With `build`, facing is applied through `place_block`, which now also accepts `facing` for any block with a horizontal facing, not only doors and beds.

## Projects

The `projects` decision field orders, revises, extends, demolishes or cancels builds:

```json
{"projects":{"create":[{"id":"hall","blueprint":"cottage","x":10,"y":64,"z":-20,"rotation":90,"mirror":"x","storage":"site_chest",
  "params":{"wall":"spruce_planks"},"scale":1,"substitute":{"cobblestone":"stone_bricks"},"purpose":"town hall","owner":"builders","zone":"centre"}],
 "revise":[{"id":"hall","blueprint":"cottage2"}],"extend":[{"id":"hall","blueprint":"wing","x":6,"y":0,"z":0,"rotation":90}],
 "demolish":["shed"],"cancel":["old_hall"]}}
```

All orders are checked before anything changes. One bad order rejects the whole field with an actionable message; the rest of the decision still applies when the field can be dropped on its own (see BEHAVIORS.md). A project is rejected when:

- a position (or a door's upper half, or a bed's head) lies outside the King's claim and outposts;
- it overlaps another project's positions, a registered storage block or a citizen's bed;
- it enters a `no_build` zone, or a `road` zone when it is not a path project, or leaves the `zone` it names;
- an item is not a placeable block. Doors and beds are allowed, other two-part blocks such as tall plants are not;
- a block could never be supported. Every position must connect, through face neighbours, to the design's lowest layer or to solid ground present now. Gravity blocks (sand, gravel, concrete powder) also need a design block, the lowest layer or solid ground directly under them.

Other rules:

- `storage` (optional) must name a registered storage (see [ECONOMY.md](ECONOMY.md#logistics)). Builders fetch missing items from it. A storage registered in the same decision can be named from the next one.
- `purpose` is the King's own label (letters, digits, spaces, `_`, `-`; up to 32). `owner` must be one of the kingdom's citizen UUIDs, the King's UUID or a department name. Both are shown in the construction section. Nothing else acts on them.
- The expanded design is copied when the project is created, so republishing the blueprint does not reshape it. `revise` swaps the design in place and keeps site, orientation, storage and standing scaffolding. Blocks already placed count again at the next survey. `extend` adds an expanded blueprint as a wing at `x,y,z` in the project's own frame (before the project's rotation). Both are checked like new projects.
- `demolish` marks a project for demolition. Builders stop, and citizens take it down with `demolish_project`.
- `cancel` drops the order and changes no blocks. A project with scaffold blocks still standing cannot be cancelled. Finish it with `build_project` or demolish it, because both remove the scaffolding.
- A project may use the blueprint published in the same decision, or a starter-library building by name (it is copied into the kingdom). At most 16 projects and up to 8 entries per order list.

### Line projects: roads, walls and bridges

`"path":[[x,y,z],...]` (2–16 waypoints, legs at least one column apart, at most 512 centre cells) replaces `x,y,z`, `rotation` and `mirror`. The design becomes a cross-section that is stamped at every centre cell. Its relative −z points along the direction of travel, so a cross-section laid out along x sets the road's width. Height is interpolated between waypoints, so a ramp or bridge deck follows them. At corners the first stamp wins. Only path projects may enter `road` zones. The expanded result is still capped at 1024 blocks.

### Progress

A survey compares each position with the real block there. Any state of the expected block counts as placed. Air, or a block that can be replaced such as grass, water or a snow layer, counts as missing. Any other block is reported as "blocked by other blocks".

Surveys happen at each royal review and at every `build_project`/`repair_project` step, but only when every position of the site is in a loaded chunk. Otherwise the project keeps its previous survey and shows the day it was taken. A project that has never been surveyed shows its full material list.

The `construction` observation section (1500 characters) lists each project with placed/total, blocked positions, the remaining materials (`needs {item=count}`) and the survey day. It also shows purpose, owner, zone, path length, `DEMOLISHING`, standing scaffold blocks, and a site analysis. The analysis gives the ground height range under the footprint (the highest solid non-design block within 8 of each column's lowest block) and how many foundation columns (the lowest layer of a building, every column of a path) have nothing solid under them. A project is marked complete the first time every block is in place, and stays complete. Later damage appears as "N blocks need repair".

### Primitives

| Action | Arguments / effect |
|---|---|
| build_project | `project`. Places the project's missing positions in blueprint order, one block per step from the builder's real inventory, with the blueprint's oriented facing. Each builder reserves the position it is working on, so two builders never take the same block. Reservations last 1200 ticks of world game time and are renewed each step, so a builder that dies or is unloaded frees its position. Positions the kingdom may not edit (a protected area or another kingdom's claim over the site) are skipped, and when nothing else is left the failure reason says how many there are. A builder first takes positions whose block it already carries, lowest layer first, then the rest. If the builder does not carry the needed item and the project has a storage, it walks there and takes up to 16 (bounded by the project's remaining need and what other workers have not reserved). The action stays running while blocks remain and succeeds when the project is complete. On a completed project it succeeds at once. |
| build_project | `project`, optional `scaffold`. Places the project's missing positions lowest layer first, one block per step from the builder's real inventory, with the blueprint's oriented facing. Doors and beds are placed with both halves for one item; beds need solid ground under both halves. Each builder reserves the position it is working on, so two builders never take the same block. Reservations last 1200 ticks and are renewed each step, so a builder that dies or is unloaded frees its position. Positions the kingdom may not edit (a protected area or another kingdom's claim over the site) are skipped, and when nothing else is left the failure reason says how many there are. A builder first takes positions whose block it already carries, lowest layer first, then the rest. If the builder does not carry the needed item and the project has a storage, it walks there and takes up to 16 (bounded by the project's remaining need and what other workers have not reserved). If a position cannot be reached from any standable cell and `scaffold=<full, non-falling block item>` is given, the builder places a one-wide ramp from carried blocks, climbing one block per step away from the target. The ramp is recorded on the project and capped by `maxScaffoldBlocks`. Once the project is complete, `build_project` mines the ramp again (real drops) before it succeeds. |
| repair_project | `project` of a completed project. It works like `build_project` and re-places blocks that were removed. It fails on a project still under construction. |
| prepare_site | `project`, optional `fill`. It clears first, highest block first. Design positions holding another block are mined. So are other solid blocks in each footprint column, between the column's lowest and highest design block, except door upper halves, bed heads, beds and blocks site work may not break. A design position blocked by an unbreakable block or a container fails the action. Then, when `fill` (a full, non-falling block item) is given, it fills foundation gaps from the ground up with carried blocks, up to 8 deep. For a building these are the columns of the design's lowest layer. For a path project they are all of its columns. Without `fill`, it succeeds once the site is clear and reports the unfilled gaps; leave out `fill` for bridge decks. Mining uses survival pacing for the held tool and gives real drops, and it refuses blocks next to lava. One block per step. |
| demolish_project | `project` ordered demolished. Mines positions that hold the design's block, highest first, into the actor's inventory (real drops; containers are never broken, beds drop at their head). Then it removes the project's scaffolding and finally the project record. It waits (fails with a reason) while part of the site is unloaded. |
| operate | `x,y,z` or a remembered position, and `operation` = `toggle` (default), `on`, `off`, or `press` for buttons. Pulls a lever, presses a button, or opens/closes a trapdoor, fence gate or door. Iron doors and iron trapdoors are refused, because hands cannot open them in vanilla. Needs edit rights at the block (and at both door halves). Redstone then behaves as vanilla does. Pressure plates need no primitive: a citizen walking onto one with `move_to` presses it. |

Placement rules: the position must be loaded and editable (claim or outpost, protected areas, other kingdoms), air or replaceable, able to support the block, and free of creatures and colliding entities. The entity check happens after the builder arrives. Gravity blocks need a block below that they cannot fall through. A solid block is refused when it would stand directly in a door's way, or leave a bed with no side to step out to. It is also refused when it would leave a creature standing next to it with no horizontal way out that it had before. Every failure reports its reason, for example "Not carrying oak_planks", a blocked position, or "every remaining position is reserved by another builder".

## Settlement planning

### Zones

The `zones` decision field is the King's own plan of named rectangles (at most 32, sides up to 256, both corners inside the claim or an outpost):

```json
{"zones":{"set":{"market":{"kind":"lot","x1":0,"z1":0,"x2":15,"z2":10,"purpose":"market"}},"remove":["old"]}}
```

Kinds are `district` and `lot` (build areas a project may name as its `zone`), `road` (only path projects may build there) and `no_build`. A zone that an existing project names, or that a project ordered in the same decision names, cannot be removed or turned into a road or no_build zone. Zones apply to project orders from the next decision. Existing projects are not re-checked when a zone changes.

### Outposts and second settlements

The `outposts` decision field founds secondary square claims, such as mining camps, farms or a second town, in the King's dimension:

```json
{"outposts":{"establish":{"iron_camp":{"x":300,"z":-40,"radius":16,"purpose":"iron mine"}},"abandon":["old_camp"]}}
```

- A living, loaded citizen of the kingdom (or the King) must stand inside the square when it is founded.
- It may not overlap another kingdom's claim or outposts, or a protected area. The server caps count, radius and distance from the main claim's centre (`gameplay/construction.json`, below).
- Inside an outpost, citizens may edit and build as in the main claim. Other kingdoms may not edit there, and territory events and local laws apply there as in the main claim.
- An outpost that still holds a project cannot be abandoned. Cancel or demolish the project first, or cancel it in the same decision.

The `settlement plan` observation section (1200 characters) lists outposts, zones and the current server limits.

### Server settings (`gameplay/construction.json`)

`config/artificial-sovereignty/gameplay/construction.json` is optional and is re-read by `/sovereignty reload`. Missing values take their defaults. An invalid file stops loading, as the other settings files do; a failed reload keeps the previous settings.

| Key | Default | Range | Meaning |
|---|---|---|---|
| `maxOutposts` | 2 | 0–8 | Outposts per kingdom; 0 disables them. |
| `maxOutpostRadius` | 24 | 4–64 | Largest outpost radius. Lowering it also shrinks existing outposts. |
| `maxOutpostDistance` | 512 | 16–4096 | Farthest an outpost centre may be from the main claim centre. |
| `maxScaffoldBlocks` | 24 | 0–64 | Scaffold blocks one project may have standing; 0 disables scaffolding. |

## Limits

- Only horizontal facing (and six-way `facing` for blocks such as observers that face sideways by default) is set. Other properties, such as a stair's upside-down half, a log's axis or which wall a lever hangs on, are left at their defaults. Wall-mounted components (levers, buttons, torches) therefore only stand where their default attachment has support. Stair corner shapes recompute from neighbours as usual.
- A position is only offered to builders when its block could stand there now (support, such as a wall for a torch), so builders work around missing supports. If nothing left can stand, the action fails and says so.
- A builder whose candidate positions are all reserved by others waits (running) until a lease ends rather than failing. `prepare_site` and `demolish_project` do not reserve blocks, so two citizens may walk to the same block, and the second then reports that it cannot break it.
- A project at a y outside the build height reads as unloaded and is never surveyed.
- Blocks whose default facing is up or down (end rods, lightning rods) keep it; only horizontal facings are turned.
- Block reservations are saved with the project and measured in world game time, so a builder keeps its position across a restart. Leases of builders no longer on the roster are dropped at load.
- Builders do not climb or scaffold. Each position must be reachable within 3 blocks by vanilla pathfinding.
- None of this has been tested in game yet. Only the Minecraft-free math and bookkeeping are covered by unit tests.
- Block reservations live in memory only. After a restart, builders simply reserve again. Scaffold positions are saved.
- Reach is a geometric test: a position counts as reachable when some standable cell lies within 3 blocks. Pathfinding to that cell can still fail, for example on top of an unfinished wall, and the step then fails with the navigation reason. The ramp is one block wide and straight (one of four directions). It needs free space beside the target, and it starts from ground at most 16 below.
- Demolition leaves containers and protected or unbreakable blocks standing and reports how many. It breaks every other position that holds the design's block. It cannot tell a matching block that was there before the project, so a project ordered over existing matching blocks takes them down too.
- The exit guard looks only at blocks next to the placement and at creatures within one block. It does not search a full path out of an enclosed building, so a design can still close a room that has no door. The static support check does not model gravity of whole overhangs. Vanilla blocks do not fall except gravity blocks, so it only rejects floating islands and gravity blocks over air.
- Zones are flat rectangles with no height. Line projects do not path-find around terrain; they stamp between the waypoints given. They must stay inside the claim and outposts, so a road between two settlements needs an outpost chain or a large claim.
- There is no tunnel or excavation primitive beyond `prepare_site` (which clears inside a project's footprint) and `mine_block`.
- None of this has been tested in game yet. Only the Minecraft-free math and bookkeeping are covered by unit tests (`ConstructionLogisticsTest`, `ConstructionSettlementWave3Test`).
