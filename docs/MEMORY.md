# Kingdom memory and recall

A King never receives its whole history. Each kingdom keeps layered, bounded memory in the world save (`eventMemory` in `data/artificial-sovereignty.json`), and everything it remembers is also written as readable Markdown in the world's own data folder (never in the client config):

```
<world>/data/artificial-sovereignty/memory/<king>/
  short-term/day-0001.md ...   every event of that day; the oldest days are cleared past the cap
  long-term/
    history.md                 turning points and important decisions (founding, government, wars, deaths, treaties, ...)
    day-summaries.md           one line per cleared short-term day
    crafting.md                recipes citizens have made, and recipe lookups (rewritten at each save)
    places.md                  named places and everything seen while exploring (rewritten at each save)
    relations.md               standings, debts, stances, treaties and player records (rewritten at each save)
    misc.md                    other notable events without a file of their own
```

Each event is one bullet, `- <time> day <n> [<category>] <summary>`. `history.md`, `misc.md` and `day-summaries.md` are never cleared. `places.md`, `relations.md` and `crafting.md` are views of the saved state, rewritten when it changes; edit those through the game, not by hand. Worlds from older versions have their `data/as-events` journals converted once at load; the old folder is kept as `data/as-events-backup`.

## Layers

| Layer | Holds | Bound |
|---|---|---|
| Recent buffer | Every event, newest last | 48 events, oldest dropped |
| Long-term log | Notable and critical events only | 96 events (critical at most 72); when full, the oldest event of the most numerous category in the lowest tier present is evicted, so one frequent category cannot push rarer ones out |
| Daily counts (`Chronicle`) | Event counts per simulation day | 14 days |
| Short-term day files (disk) | Every event with wall-clock timestamp and simulation `day`, written in order by a background thread | `detailedMegabytes` per King (100 MB by default); the oldest days fold into `day-summaries.md`. Recall searches all of it off the server thread |
| Recipe book (`recipeBook`) | How each item was actually crafted (a working grid, simple recipe, stonecutter or smithing inputs), and recipe lookups until the item is made | 512 items, never expire. A remembered grid lets any job run `craft item=NAME` with no grid and no model call |
| Recall note | Answer to the King's last `recall` | 3000 characters |
| Knowledge ledger (`knowledgeLedger`) | Answers to the King's successful prefixed `knowledge` queries, with the day learned | 32 facts of at most 240 characters; a repeated query refreshes its fact, the least recently confirmed is evicted |

Summaries are cut to 240 characters in memory; the journal keeps them as written.

## Importance

Classification is by event category (`memory/EventImportance`):

- **Critical**: `king_death`, `succession`, `starvation`, `state_recovered`, `treaty_broken`, and `war` or any category starting with `war_`.
- **Routine**: `observation`, `action_failure`, `behavior_notice`, `behavior_finished`, `behavior_stopped`, `decision`, `decision_correction`, `damage`, `territory_activity`, `visitor`, `shortage`, `tax`, `donation`, `llm_error`, `template`, `assignment_skipped`.
- **Notable**: everything else, for example `citizen_death`, `recruitment`, `recruitment_failed`, `decision_rejected`, `treaty`, `treaty_expired`, `diplomacy`, `diplomacy_undelivered`, `trade`, `membership`, `justice`, `template_quarantined`. Categories added by future features are notable by default, so they are never silently reduced to a count.

Treaty breaks are currently written as category `treaty`, so they are notable rather than critical.

## Review observation

The `recent events` part of a review is a digest of at most 2000 characters:

- the newest long-term events that fit, oldest first, preceded by `(N older important events; use recall)` when some did not fit;
- one line of routine counts over the recent buffer, `routine since day D: observation x12 ...`, capped at a quarter of the budget.

`activity by day` (the Chronicle) is still shown separately. When the King has used `recall`, a `recalled events` section carries the answer until the next recall or succession.

## Knowledge

Answers to prefixed knowledge queries (`recipe:`, `craftable:`, `mob:`, ... see [BEHAVIORS.md](BEHAVIORS.md)) are kept in the knowledge ledger and shown, newest first, as `known facts` (2000 characters). Answers that are still in the current `knowledge reference` are left out there to avoid repeating them. Catalog searches and `template:`/`blueprint:` lookups are not kept.

Each review also carries `relevant knowledge` (1600 characters): up to four queries answered automatically, chosen in this order and skipping those already in the ledger:

1. recent `shortage` events (bread recipe) and `action_failure` events, newest first, whose arguments name an item, output, base, addition (`recipe:`), block (`tool:`) or species (`animal:`), and the item of a failed `brew` (`brewing:`); variables and malformed values are ignored;
2. items unfinished construction projects (from their last survey) and open tasks still need beyond the King's carried items and counted storage (`recipe:`);
3. ores (`tool:`) and hazards (`block:`) first seen by the kingdom's explorers today or yesterday.

These automatic answers are recomputed each review and are not stored in the ledger. They only use what the kingdom has legitimately observed. An `equipment` section (800 characters) counts tools, weapons and armor carried or worn by loaded citizens and the King and in the last storage counts; unloaded citizens are reported as unknown.

On succession the ledger follows the existing `memory` setting: `reset` clears it together with the knowledge notes, `inherit_facts` keeps it.

## Recall

`{"recall":{"query":"bob drowned","category":"citizen_death","fromDay":3,"toDay":9,"limit":10}}`

- `query` (required, at most 100 characters) is plain text, never a pattern. It is matched case-insensitively, and every word must appear in the category or summary. `""` matches everything.
- `category` must match `[a-z0-9_]{1,40}`. `fromDay` and `toDay` are whole simulation days with `fromDay <= toDay`. `limit` ranges from 1 to 20 and defaults to 10.
- The King's own memory, the permanent daily summaries and the whole detailed journal still on disk are searched, on a background thread. The same event in both is shown once. Results are sorted by day and the newest `limit` are kept. Days older than the detail show as `day_summary` events.
- Journal lines written before this feature have no `day`. They show as `day ?` and never match a day filter.
- The answer arrives in the next review, which is pulled forward to at most 200 ticks away. Unknown keys or out-of-range values reject the whole decision with a reason.

## Disk cap and daily summaries

Each kingdom's short-term day files are capped by `server/memory.json` `detailedMegabytes` (100 MB by default). When a new day starts and the folder is over the cap, the oldest days are folded into `long-term/day-summaries.md`: one line per day with the number of events, counts per category and up to 8 notable events (anything above routine importance) kept word for word, then deleted. Summaries are never trimmed; a day is one line, so even thousands of days add only a few megabytes.

## Standings

The King keeps its own permanent record of players and kingdoms with the `standings` decision field: a status (`enemy`, `rival`, `neutral`, `friend`, `ally`, `trade_partner`, `vassal`, `overlord`, or `forget` to delete), a one-line note, and debts both ways (`owesUs`, `weOwe`: item to count). Players must be ones the kingdom has observed, kingdoms must exist. At most 64 entries; they are shown every review in "your standings", enemies and rivals first, and never expire. Debts are not filled in automatically from fines or contracts; the King records what it chooses.

## Succession

`KingdomMemory.onSuccession(generation, inheritHistory, now)` is idempotent and keyed on `KingdomState.generation`. `SovereigntyGame.appendEvent` calls it before recording each event, so the reset runs on the first event of a new reign (the `succession` event) without changing the succession code. A new sovereign always loses the recent buffer and the recall note. With `inheritHistory: false` the long-term log is also cleared, and recall ignores journal lines written before the succession. Daily counts follow the existing reset in succession.

## Limits

- Detail older than the disk cap survives only as its day's summary: counts and notable events, not routine lines.
- Two identical events (same day, category and summary) are shown once in recall.
- The legacy `history` string field is no longer written or shown. Older saves keep their last value until the field is removed.
- The knowledge ledger and automatic retrieval are bounded by count and characters but not by game relevance: an old answer can survive if it is re-asked.
- This has been tested with unit tests only. It has not yet been checked on a dedicated server or with a real model.
