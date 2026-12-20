# Reliability and recovery

How the mod keeps world state consistent across failures, reloads and corrupted files. Code lives in `world/WorldStateStore`, `memory/EventJournal` and `memory/JournalWriter`, `world/integrity/`, `economy/ItemExchange` and the commit step of `world/DecisionExecutor`.

## Saves

- One file per world: `<world>/data/artificial-sovereignty.json`, a versioned envelope `{"formatVersion":N,"kingdoms":{...}}`. Older bare-map saves still load.
- Saves are written compactly (no pretty printing) on a background thread. Only the newest pending snapshot is written. The snapshot is taken on the server thread, so it is always consistent.
- Before each overwrite, the previous file is copied into `artificial-sovereignty.backups/`, at most once every 5 minutes. The newest 8 copies are kept.
- If the file cannot be read, it is kept as `artificial-sovereignty.json.corrupt-<time>` and the newest backup that loads is used. If no backup loads, or the save comes from a newer mod version, the mod stays **inactive** in that world. It simulates and saves nothing, so the files on disk are never overwritten.

## Diagnostics

`/sovereignty status` and the admin panel's Dashboard overview (`integrity` field) show what the current world session had to recover or repair:

- `INACTIVE for this world`, with the load error, when no save or backup could be loaded.
- `Recovered at load`, with the reason and the backup used.
- The number of roster repairs, and the roster problems an administrator must fix.
- Orphaned King villagers retired.
- Decisions rolled back.
- Journal lines dropped because the disk fell behind.

The counts reset when a world starts. Each kingdom's journal holds the details.

## Load-time roster check

Before entities are indexed, `RosterValidator` checks every kingdom, in kingdom-ID order:

| Problem | Action |
|---|---|
| Citizen entry with a malformed UUID (including non-canonical forms such as `1-1-1-1-1`) | Entry removed (`roster_repaired` event) |
| Citizen listed twice in one kingdom | Repeat removed |
| Citizen entry that is some kingdom's King | Entry removed |
| Citizen listed by two kingdoms | Kept by the first kingdom by ID, removed from the others |
| Malformed King UUID, or one King UUID saved for two kingdoms | Only reported (`roster_unresolved`). Clearing it would spawn a fresh King with new starting supplies. A malformed King UUID is not indexed. |

Removing an entry never touches the villager or its inventory.

## Orphaned Kings

A villager tagged `artificial_sovereignty_king` whose UUID no kingdom saves as its King is an orphan. This can happen, for example, when a backup restore leaves the old King standing while the restored state spawned another. Orphans are found when their chunk loads (Fabric's entity-load event), and by one sweep of already-loaded entities when the world starts. Both happen only while a save is loaded.

An orphan is retired in place. Its King tag is removed. Unless some kingdom lists it as a citizen, its `as_<king>` tag and King name are removed as well. It stays in the world as an ordinary villager with everything it carries. An `orphan_king_retired` event goes to the kingdom named by its tag.

## Decisions never half-apply

A King decision is parsed, validated and prepared in full before anything changes (ADR-2). The prepared changes are then applied:

1. Every kingdom's saved data is snapshotted. Treaties and war notices write to other kingdoms, so all kingdoms are included.
2. The state-only changes run: offers, knowledge notes, blueprints, membership, objective, memory, template publishing, assignments and titles, government, diplomacy letters, and every registered decision field.
3. If any of them throws, every kingdom is restored in place from the snapshot. A `decision_rolled_back` event is recorded, and the King is asked once to correct the decision, the same as when a decision fails validation.
4. Only after this commit point come the effects a snapshot cannot undo: renaming titled villagers, recruitment (bread spent, villager spawned), and chat messages.

Restoring keeps each `KingdomState` object and its session-only fields. Nested data, including citizens, is rebuilt as on a reload, so citizens restart their current step. Events written to the on-disk journal before the failure stay there. The `decision_rolled_back` event follows them.

Legacy assignment fields (`assignments`, `kingBehavior`, `recruitTemplate`) that name an unknown template no longer skip silently. Each one records an `assignment_skipped` event.

## Interrupted hauls and builds

Storage holds (`haul`, `build_project` fetches) and build-position leases are now saved with the kingdom. Their expiry is measured in world game time, which carries on across restarts. Before this change they used the server tick counter, which restarts at zero. A hauler or builder that was walking when the server stopped therefore keeps its claim after the restart.

At load, `ReservationReconciler` drops holds and leases whose holder is no longer the King or a listed citizen (died, or removed by the roster check). Items a worker already carries need no reconciling, because `haul` and `build_project` count carried items before taking more.

## Station transactions (no duplication, no loss)

Every physical item exchange at a station goes through `economy/ItemExchange`. This covers `craft` (simple and grid), `smith`, `stonecut`, and each `furnace` input, fuel and collect step.

- **exchange**: room for the output and every input count are checked before the first item is taken. A full inventory or a missing input changes nothing. Room is checked before inputs are consumed, so an inventory that is exactly full can refuse a craft that would have freed a slot. This errs on the safe side.
- **move** (furnace): the source count and the destination room, including the item's own stack limit (a lava bucket stacks to 1), are checked before anything moves. Collecting into a full villager inventory leaves the item in the furnace.

Unit tests (`ReliabilityWave3Test`) exercise these rules on a slot inventory model with stack limits. They cover full inventories, missing inputs, partial stacks, unstackable outputs and full furnace slots. The Minecraft adapters (`ContainerStock`, the furnace slot) are thin. They are compiled but not covered by unit tests.

## Event journals

- One Markdown file per King per day: `<world>/data/artificial-sovereignty/memory/<king>/short-term/day-NNNN.md`, with important events also kept in `long-term/` (see [MEMORY.md](MEMORY.md)).
- Lines are built on the server thread when the event happens (with its timestamp), then written in order by a background thread. The server tick never waits on disk.
- If more than 10,000 lines are waiting, new lines are dropped and counted (see Diagnostics). In-memory event history is unaffected.
- The queue is flushed when the server stops.
- Past the `detailedMegabytes` cap the oldest day files are folded into one-line day summaries and deleted.
- The debug report reads the newest day files back to about 256 KiB; recall searches everything off the server thread.

## Limits

- Integrity counts cover only the current session.
- The rollback snapshot covers saved kingdom data only. Effects outside it are not undone: journal lines already written, and anything a decision-field applier did to entities.
- An orphan is only detected when its chunk loads. One that stays unloaded keeps its tags until then.
- Journal writes can lag the game by the disk's queue. A recall made right after an event may not see that event in the file, although it still sees it in memory.
- None of this has been played in game yet. It is compiled and covered by unit tests. The dedicated-server checks still to run are listed in [TESTING.md](TESTING.md).
