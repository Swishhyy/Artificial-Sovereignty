# Crafting stations and experience

Citizens use Minecraft's own stations with real carried items. Every station primitive needs the station within three blocks horizontally (two vertically) of the citizen, so a template walks there first (`find_block`, `move_to`). Inputs are taken from actual inventory slots, so damaged, enchanted, named and potion stacks keep their components. Every exchange is all-or-nothing: if the result or a remainder does not fit, nothing changes. None of these primitives creates items.

## Grid crafting

`craft` with a `grid` feeds the live recipe manager the citizen's actual stacks, one item per cell. The vanilla repair recipe (two damaged tools of the same kind), dyeing, and recipes whose inputs carry components work. Container remainders (an empty bucket from a milk bucket, a glass bottle from a honey bottle) go back into the inventory. A 3x3 grid still needs a crafting table within reach.

## Stations

| Primitive | Station | What it does |
|---|---|---|
| `smith` | smithing table | Live smithing recipes on real stacks: a netherite upgrade keeps the base's enchantments, damage and name; armor trims apply. |
| `anvil` | anvil (edit rights) | `item` plus `addition` (repair material, a second copy, or an enchanted book) and/or `name`. Vanilla repair (a quarter of durability per material), combining (+12% bonus), enchantment merging, incompatible enchantments dropped, renaming, prior-work penalty. Costs whole levels from the citizen's experience; 40 or more is "too expensive" as in survival. Each use has the vanilla 12% chance to damage the anvil, so the kingdom needs edit rights there. |
| `grindstone` | grindstone | Removes every non-curse enchantment (a book left with none becomes a book) and drops the vanilla experience as real orbs at the grindstone. `combine=true` merges two carried copies of a damaged item (+5%). |
| `enchant` | enchanting table | `item` (unenchanted enchantable, or a book) and `option` 1–3. Bookshelves around the table set the power; the cost and enchantments are rolled with Minecraft's own code over the enchanting-table pool (data packs apply). Option N spends N lapis lazuli and N levels and needs the rolled cost in levels. The citizen cannot preview offers; the result is random. |
| `brew` | brewing stand (edit rights) | One item per step, like `furnace`: `operation=bottle` (`item` potion, splash_potion or lingering_potion, optional `potion=water`, `awkward`, ...), `ingredient`, `fuel` (blaze_powder) or `collect`. The stand itself brews with the server's brewing recipes and time; `collect` waits while the ingredient still brews a bottle, then takes all bottles. |
| `fill_bottle` | water source | Fills one carried glass bottle with water; the source stays. |
| `loom` | loom | `banner`, `dye`, `pattern` (e.g. `stripe_top`). Adds one layer (max 6) and consumes the dye; patterns that need a banner pattern item require it carried (it is kept). |
| `cartography` | cartography table | On a carried filled map: `operation=clone` (+ empty map), `extend` (+ paper, up to scale 4) or `lock` (+ glass pane). |
| `compost` | composter (edit rights) | `operation=fill` adds one compostable with the vanilla chance to raise the level; `collect` empties a full composter, which pops one bone meal for `collect_items`. |
| `campfire` | lit campfire (edit rights) | Puts one raw item on a free slot; the campfire cooks it and drops the result beside itself for `collect_items`. |
| `equip_offhand` / `unequip_offhand` / `raise_shield` | none | Off-hand items (shield, torch, totem); `raise_shield` holds a carried shield up for 1–120 steps so vanilla blocking applies. |

## Citizen experience

Citizens are not players, so each citizen has a bounded experience store (`experiencePoints` in its saved state, capped at level 40) that uses vanilla level arithmetic. Only real experience orbs fill it: `collect_experience` (radius 1–8) absorbs orbs lying near the citizen, such as those from mining ores, furnace collection (each `furnace` collect pops the experience the furnace has banked as orbs at the citizen, then clears the bank, as when a player takes output), grindstones and fights. Orbs that would exceed the cap are left in the world. Only `enchant` and `anvil` spend it. Experience is not shared between citizens and is lost when the citizen dies.

## Recipe discovery

Kings are not gated by a recipe book: like a player who reads the wiki, a King can query any recipe with the `knowledge` field (`recipe:`, `requires:`, `craftable:`, see [BEHAVIORS.md](BEHAVIORS.md)), and vanilla survival crafting does not require unlocked recipes either. The `doLimitedCrafting` game rule, which restricts players to unlocked recipes, is not applied to citizens because villagers have no recipe book.

## Limits

- `collect_experience` absorbs any orb in range, including orbs a player dropped nearby; it does not check claims.
- `enchant` cannot show the three offers before choosing; the King picks an option blind.
- When both a plain and a modified copy of an input are carried, the plain one is used.
- Station work has unit tests for its Minecraft-free parts (experience arithmetic) only. The primitives themselves have not yet been run on a dedicated server.
