# Knowledge

A King knows how Minecraft works the way a new player does. It is not told a strategy, a tech tree or which goals are good. It asks for facts when it wants them, and answers arrive at its next review.

## Asking

A decision may contain `"knowledge": ["term", ...]`. Answers are written to the King's notes (5,000 characters shared by all answers of one review). An answer that does not fit is listed as "Not answered for length" so the King can ask again.

| Query | Answer |
|---|---|
| `recipe:<item>` | Recipes that make the item, from the live recipe registry (shaped, shapeless, tags, remainders, workstation). |
| `uses:<item>` | Recipes that use the item. |
| `obtain:<item>` | Every way to come by an item: workstations that make it, blocks that drop it, and the routes no registry lists (trade, structure loot, mob drops). |
| `requires:<item>` | A multi-stage plan down to raw materials, ignoring what the kingdom owns. |
| `craftable:<item>` | The same plan checked against the King's carried items and recorded storage. |
| `tool:<block>` | Which tools harvest the block and whether a correct tool is required for drops. |
| `workstation:<item>` | Which workstation processes the item. |
| `block:`, `item:`, `food:`, `animal:`, `mob:`, `biome:`, `enchantment:`, `brewing:`, `structure:`, `dimension:` | Registry facts about that subject. |
| `primitive:<name>` | Full arguments, checks and an example for one behavior primitive. |
| `field:<name>` | The full shape and rules of one decision field. |
| `condition:<name>` | Arguments of one `check_condition` condition. |
| `section:<label>` | An observation section that was left out or trimmed for length. |
| `template:<id>` / `blueprint:<id>` | The King's own saved design. |
| any other text | Searches the built-in fact catalog and matching item and block identifiers. |

The system prompt lists every primitive, decision field and condition with a one-line summary; the full details are fetched with the queries above, which keeps the prompt small enough for local models.

## Answers arriving unasked

Relevant facts for recent failures, shortages, missing materials and newly discovered resources are added to the King's observation without a query. Answers the King asked for are kept as known facts in a bounded ledger.

## Information boundaries

Knowledge covers game mechanics, not the world. A King learns about places, resources and other kingdoms only through its own exploration, its citizens' observations, scout reports and messages (see [MEMORY.md](MEMORY.md) and [DIPLOMACY.md](DIPLOMACY.md)). Modded blocks, items and recipes appear in registry and recipe answers when the mods register them.
