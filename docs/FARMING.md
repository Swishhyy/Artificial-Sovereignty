# Farming, livestock, food and medical help

Everything here works with real blocks, items and entities. Primitives run in King-authored behavior templates; nothing is farmed, bred or harvested automatically, and no model is called per citizen. The King decides what to grow, where, and whether to keep animals at all.

## Water and irrigation

- `check_condition condition=hydrated` (remembered position or x,y,z): true when the farmland there (or under the crop there) is moist, or a water block lies within 4 blocks sideways on its level or one above, as vanilla hydrates farmland.
- `use_bucket operation=fill` scoops a water source at the position into one empty bucket from inventory; `operation=empty` pours one carried water bucket into a free or waterloggable block, using vanilla bucket rules (water evaporates in the Nether). The kingdom must be allowed to edit the position. Buckets are swapped physically: one `bucket` becomes one `water_bucket` and back. Lava is never handled.

## Crops

- `interact operation=till` needs a hoe in the main hand, turns dirt or grass with air above into farmland and wears the hoe. `plant_wheat`, `plant_carrot`, `plant_potato` and `plant_beetroot` plant from carried seeds; `harvest` reaps them and replants one seed.
- Other crops are planted with `place_block` using the real item, which checks vanilla survival rules: sugar cane beside water, cactus with free sides, bamboo, cocoa beans on a jungle log side (`facing`), melon and pumpkin seeds on farmland, sweet berries, mushrooms in low light, nether wart on soul sand, kelp underwater, torchflower seeds and pitcher pods on farmland. The knowledge reference lists the conditions (`query` crops).
- `harvest_plant` handles sweet berries, glow berries (they drop beside the vine; follow with `collect_items`), cocoa and nether wart (replanted from their own drops), sugar cane, bamboo and cactus (cut above the base), and melons and pumpkins (broken off the stem). Mushrooms, torchflowers and pitcher plants are broken with `mine_block`; torchflower and pitcher crops are mature at their highest age.
- `find_block ... mature=true` and `check_condition condition=mature` recognise every plant above: crops at full age, berries ready to pick, cocoa and nether wart at full age, cane, cactus or bamboo at least two blocks tall, melons, pumpkins, mushrooms and attached stems.

## Fields

The King names rectangular fields with the `fields` decision field:

```json
{"fields":{"east_wheat":{"x1":0,"z1":0,"x2":8,"z2":8,"y":63,"crop":"wheat"},"old_plot":""}}
```

Sides are at most 32 blocks, `y` is the soil level, `crop` is the King's own note and an empty string forgets a field (at most 16). Redrawing a field over the same ground keeps its survey history. The dimension defaults to the King's.

- With every housing check (while the King is loaded) each field's loaded columns are counted: tilled, planted, mature, dry farmland and not farmland. Columns in unloaded chunks are counted as unloaded and never as damage.
- Columns that lost their tillage since the previous survey (trampled or dug up) raise one `field_damaged` event per field and bring the King's review forward, so it can send citizens to re-till and replant.
- `field_cell field=<name> need=untilled|empty|mature|dry` remembers the nearest column of that field needing that work, on land the kingdom may edit, for the following `interact`, `harvest`, `harvest_plant` or `use_bucket`. It fails when none does, which a template can use to move on. Rotation is up to the King: name several fields and point templates at them in turn.
- Dryness is vanilla's own farmland moisture. The survey does not search for water around every column.

## Production and food reserves

- Every item that `harvest`, `harvest_plant`, `milk` or `fish` brings into a citizen's inventory, and food and animal products (eggs, wool, leather, feathers, rabbit hide) picked up with `collect_items`, are recorded per game day. Paid upkeep is recorded in bread units.
- The `farm production` observation shows seeds carried by the King and loaded citizens, food in registered storage as last counted with `inventory_storage`, today's output, the average daily output and upkeep over the last 7 finished days, and when known food runs short at the measured rate (wheat counts a third of a bread; foods listed in `gameplay/farming.json` count their value). The older `food` section with the bread runway is unchanged.
- Production counts what entered inventories: items crafted, traded or hauled are not production, and drops left on the ground are not counted until collected.

## Configurable food

`config/artificial-sovereignty/gameplay/farming.json`:

```json
{"upkeepFoods": {"baked_potato": 1, "cooked_beef": 2}, "allowHunting": false}
```

- `upkeepFoods` (empty = bread only, the default): item IDs and how many bread units one item pays (1–8). Daily upkeep takes the citizen's own bread first, then listed foods cheapest first, and otherwise the same from a King within 3 blocks. Payment is all or nothing. Recruitment, taxes and fines still use bread.
- `eat item=<food>` eats any carried food and heals half a health point per nutrition point. Bread and listed foods also end the eater's hunger days.
- `allowHunting` (false) enables `hunt`.

## Livestock

- `find_entity species=cow radius=16 [young=true|false]` remembers where the nearest visible animal of that kind stands.
- `lure species=sheep x,y,z [radius=10]`: with food the species eats held in the main hand, up to 4 such animals within the radius follow the actor to the destination, as they follow a player. The actor waits for stragglers. It succeeds on arrival with a follower close by.
- `leash operation=leash species=cow` puts one carried lead on the nearest such animal; vanilla leash physics pull it, and the lead snaps (dropping the item) if the actor gets more than 12 blocks ahead. `operation=tie` at a remembered fence or x,y,z ties every animal the actor leads to it. `operation=unleash` takes the leads off the animals the actor leads, or off those tied at the fence x,y,z, and returns them to the inventory.
- Pens are built with `build` or `build_project` from fences and fence gates; `interact operation=open|close` works on fence gates.
- `breed` feeds two adults; `feed_animal species=cow` feeds one carried food the species eats to the nearest young animal so it grows up sooner (vanilla's 10% of the remaining time). Eggs are picked up with `collect_items item=egg`.
- `hunt species=pig keep=4` spares a breeding stock: it lands no blow while 4 or fewer adults of that species are nearby.
- `hunt species=pig` (only with `allowHunting`) lands melee blows with the held weapon at the nearest visible adult, like `attack`; the animal drops its real loot. It succeeds per blow, so loop it until `find_entity` no longer finds one.
- `lure`, `leash` and `hunt` never touch tamed or named animals, animals led by a player, or animals in another kingdom's claim or an administrator-protected area. `breed`, `shear`, `milk` and `feed_animal` only work where the kingdom may edit.
- The `livestock` observation is a census, with each housing check, of the animals the King and loaded citizens can see within 16 blocks: adults, young and leashed per species.

## Fishing

`fish` needs a fishing rod in the main hand and a water source with air above within 4 blocks. The actor faces the water, waits vanilla's unenchanted bite time (5–30 seconds), then rolls one catch from the vanilla fishing loot table and the rod loses one durability. No bobber is cast, so open-water treasure is never caught and enchantments such as Lure and Luck of the Sea are not applied.

## Medical help and alarms

- The `injured` observation lists loaded members below full health.
- `treat item=<food, potion or golden apple> [citizen=<UUID>] [radius=8]` walks to the named or nearest injured member (the King included) and gives them one carried item. Its vanilla consume effects apply (healing and regeneration potions, golden apple regeneration and absorption) and food heals half a health point per nutrition point. Empty bottles and bowls return to the healer.
- The `alarm` decision field (`{"reason":"raiders east","minutes":5}` or `{"clear":true}`) and the `alarm` primitive (`operation=raise reason=... minutes=1-10`, or `clear`) raise a kingdom-wide alarm. Citizens read it with `check_condition condition=alarm`; a template can then `travel place=<shelter>` or `sleep`. A citizen raising it brings the King's review forward. Reasons are untrusted text, stripped of control characters and cut to 120 characters.
- `check_condition condition=night` (the overworld sky is dark) and `condition=time_between from=12000 to=23999` (day ticks, 0 = sunrise, wrapping when from > to) let templates keep sleeping and work schedules.

## Limits

- Field surveys, the livestock census and the alarm run only while the King is loaded; unloaded fields and animals are simply not seen.
- Glow berry, kelp, chorus and other vine harvesting relies on `harvest_plant` (glow berries) or `mine_block`; chorus fruit is not specially supported.
- Lured animals follow by vanilla navigation and may lose the actor around obstacles; leashed animals can snap their lead on long or steep routes.
- Untested in-game: unit tests cover upkeep payment plans, the production ledger and forecast, field surveys, decision validation and alarm records. The block, entity, loot-table and pathfinding behaviour has only been compiled, not played.
