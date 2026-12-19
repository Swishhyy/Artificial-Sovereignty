# Construction

Kings design blueprints, order them built at sites, and write the templates that build them. The mod supplies placement, progress surveys, reservations and material counts. It never decides what or where to build.

## Blueprints

A blueprint is published with the `blueprint` decision field (at most 64 per kingdom, 256 positions each, x/z within ±16, y −8..16). Each placement may carry an optional `facing` of `north`, `south`, `east` or `west`:

```json
{"id":"porch","blocks":[{"x":0,"y":0,"z":0,"item":"oak_planks"},{"x":0,"y":1,"z":0,"item":"oak_stairs","facing":"south"}]}
```

`facing` applies to blocks with a horizontal facing (stairs, furnaces, chests and similar). Without it they keep their default, which is north for most of them.

The King's observation has a `blueprint materials` section with the item totals of every blueprint, one item per placement, for example `porch: {oak_planks=1, oak_stairs=1}`. It is capped at 1200 characters. No separate estimate request is needed.

### Rotation and mirroring

`build`, and projects, accept `rotation` = 0, 90, 180 or 270 (clockwise seen from above) and `mirror` = `none`, `x` or `z`. Mirroring is applied first, then rotation, the order Minecraft uses for structures. North is −z and east is +x.

- `mirror=x` negates relative x, so east and west swap.
- `mirror=z` negates relative z, so north and south swap.
- `rotation=90` maps a relative (x, z) to (−z, x), so north becomes east.

Facings turn in the same way as positions. With `build`, facing is applied through `place_block`, which now also accepts `facing` for any block with a horizontal facing, not only doors and beds.

## Projects

The `projects` decision field orders a stored blueprint at a site:

```json
{"projects":{"create":[{"id":"hall","blueprint":"cottage","x":10,"y":64,"z":-20,"rotation":90,"mirror":"x","storage":"site_chest"}],"cancel":["old_hall"]}}
```

- Every rotated position must lie inside the King's claim, and the project is placed in the King's dimension.
- `storage` is optional and must name a registered storage (see [ECONOMY.md](ECONOMY.md#logistics)). Builders fetch missing items from it.
- The blueprint is copied when the project is created, so later revisions of the blueprint do not reshape it. To build the new version, cancel the project and order it again.
- A blueprint published in the same decision cannot be used yet. The handler sees only blueprints that existed before the decision.
- Every blueprint item must be a single placeable block. Doors, beds, tall plants and items that are not blocks reject the order.
- A storage registered in the same decision cannot be named yet; use it from the next decision.
- At most 16 projects, up to 8 created per decision, and ids must be unique. Cancelling an unknown id, or creating an existing one, rejects the whole decision. Cancelling changes no blocks.

### Progress

A survey compares each position with the real block there. Any state of the expected block counts as placed. Air, or a block that can be replaced such as grass, water or a snow layer, counts as missing. Any other block is reported as "blocked by other blocks".

Surveys happen at each royal review and at every `build_project`/`repair_project` step, but only when every position of the site is in a loaded chunk. Otherwise the project keeps its previous survey and shows the day it was taken. A project that has never been surveyed shows its full material list.

The `construction` observation section (1500 characters) lists each project with placed/total, blocked positions, the remaining materials (`needs {item=count}`) and the survey day. A project is marked complete the first time every block is in place, and stays complete. Later damage appears as "N blocks need repair".

### Primitives

| Action | Arguments / effect |
|---|---|
| build_project | `project`. Places the project's missing positions in blueprint order, one block per step from the builder's real inventory, with the blueprint's oriented facing. Each builder reserves the position it is working on, so two builders never take the same block. Reservations last 1200 ticks of world game time and are renewed each step, so a builder that dies or is unloaded frees its position. If the builder does not carry the needed item and the project has a storage, it walks there and takes up to 16 (bounded by the project's remaining need and what other workers have not reserved). The action stays running while blocks remain and succeeds when the project is complete. On a completed project it succeeds at once. |
| repair_project | `project` of a completed project. It works like `build_project` and re-places blocks that were removed. It fails on a project still under construction. |

Placement rules: the position must be loaded and editable (claim, protected areas, other kingdoms), air or replaceable, able to support the block, and free of creatures and colliding entities. The entity check happens after the builder arrives. Every failure reports its reason, for example "Not carrying oak_planks", a blocked position, or "every remaining position is reserved by another builder".

## Limits

- Projects do not place two-block items (doors, beds, tall flowers). Use `place_block` with `facing` for them. The `build` primitive still places doors and beds, turned with the rest of the blueprint.
- Builders never break wrong blocks at a site. Blocked positions are reported, and the King decides whether to clear them (for example with `mine_block`).
- Only horizontal facing (and six-way `facing` for blocks such as observers that face sideways by default) is set. Other properties, such as a stair's upside-down half or an axis for logs, are left at their defaults. Stair corner shapes recompute from neighbours as usual.
- A position is only offered to builders when its block could stand there now (support, such as a wall for a torch), so builders work around missing supports. If nothing left can stand, the action fails and says so.
- A builder whose candidate positions are all reserved by others waits (running) until a lease ends rather than failing.
- A project at a y outside the build height reads as unloaded and is never surveyed.
- Blocks whose default facing is up or down (end rods, lightning rods) keep it; only horizontal facings are turned.
- Block reservations are saved with the project and measured in world game time, so a builder keeps its position across a restart. Leases of builders no longer on the roster are dropped at load.
- Builders do not climb or scaffold. Each position must be reachable within 3 blocks by vanilla pathfinding.
- None of this has been tested in game yet. Only the Minecraft-free math and bookkeeping are covered by unit tests.
