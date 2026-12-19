# Kingdom memory and recall

A King never receives its whole history. Each kingdom keeps layered, bounded memory in the world save (`eventMemory` in `data/artificial-sovereignty.json`), and the full event stream is appended to `data/as-events/<king>.jsonl`.

## Layers

| Layer | Holds | Bound |
|---|---|---|
| Recent buffer | Every event, newest last | 48 events, oldest dropped |
| Long-term log | Notable and critical events only | 96 events (critical at most 72); when full, the oldest event of the most numerous category in the lowest tier present is evicted, so one frequent category cannot push rarer ones out |
| Daily counts (`Chronicle`) | Event counts per simulation day | 14 days |
| Journal (disk) | Every event with wall-clock timestamp and simulation `day`, written in order by a background thread | Rotated at 4 MiB into `<king>.1.jsonl`…`.3.jsonl` (about 16 MiB per King); only the last 256 KiB is ever read, spanning the newest rotated segment after a rotation (see [RELIABILITY.md](RELIABILITY.md)) |
| Recall note | Answer to the King's last `recall` | 3000 characters |

Summaries are cut to 240 characters in memory; the journal keeps them as written.

## Importance

Classification is by event category (`memory/EventImportance`):

- **Critical**: `king_death`, `succession`, `starvation`, `state_recovered`, `treaty_broken`, and `war` or any category starting with `war_`.
- **Routine**: `observation`, `action_failure`, `behavior_notice`, `behavior_finished`, `behavior_stopped`, `decision`, `decision_correction`, `damage`, `territory_activity`, `visitor`, `shortage`, `tax`, `donation`, `llm_error`, `template`, `assignment_skipped`.
- **Notable**: everything else, for example `citizen_death`, `recruitment`, `recruitment_failed`, `decision_rejected`, `treaty`, `treaty_expired`, `diplomacy`, `trade`, `membership`, `justice`, `template_quarantined`. Categories added by future features are notable by default, so they are never silently reduced to a count.

Treaty breaks are currently written as category `treaty`, so they are notable rather than critical.

## Review observation

The `recent events` part of a review is a digest of at most 2000 characters:

- the newest long-term events that fit, oldest first, preceded by `(N older important events; use recall)` when some did not fit;
- one line of routine counts over the recent buffer, `routine since day D: observation x12 ...`, capped at a quarter of the budget.

`activity by day` (the Chronicle) is still shown separately. When the King has used `recall`, a `recalled events` section carries the answer until the next recall or succession.

## Recall

`{"recall":{"query":"bob drowned","category":"citizen_death","fromDay":3,"toDay":9,"limit":10}}`

- `query` (required, at most 100 characters) is plain text, never a pattern. It is matched case-insensitively, and every word must appear in the category or summary. `""` matches everything.
- `category` must match `[a-z0-9_]{1,40}`. `fromDay` and `toDay` are whole simulation days with `fromDay <= toDay`. `limit` ranges from 1 to 20 and defaults to 10.
- The King's own memory and the last 256 KiB of its own journal are searched. The same event in both is shown once. Results are sorted by day and the newest `limit` are kept. The note says when older journal lines were not searched and how many lines were unreadable.
- Journal lines written before this feature have no `day`. They show as `day ?` and never match a day filter.
- The answer arrives in the next review, which is pulled forward to at most 200 ticks away. Unknown keys or out-of-range values reject the whole decision with a reason.

## Succession

`KingdomMemory.onSuccession(generation, inheritHistory, now)` is idempotent and keyed on `KingdomState.generation`. `SovereigntyGame.appendEvent` calls it before recording each event, so the reset runs on the first event of a new reign (the `succession` event) without changing the succession code. A new sovereign always loses the recent buffer and the recall note. With `inheritHistory: false` the long-term log is also cleared, and recall ignores journal lines written before the succession. Daily counts follow the existing reset in succession.

## Limits

- Recall cannot reach events older than the last 256 KiB of the journal unless they are still in the long-term log.
- Two identical events (same day, category and summary) are shown once in recall.
- The legacy `history` string field is no longer written or shown. Older saves keep their last value until the field is removed.
- This has been tested with unit tests only. It has not yet been checked on a dedicated server or with a real model.
