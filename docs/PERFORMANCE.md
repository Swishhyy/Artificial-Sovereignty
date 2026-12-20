# Performance and unloaded simulation

Settings live in `config/artificial-sovereignty/server/performance.json` (see [CONFIGURATION.md](CONFIGURATION.md#performance-performancejson)). `/sovereignty perf` reports what is measured; nothing here promises a population.

## Simulation tiers

| tier | who | what runs |
| --- | --- | --- |
| 0 near | loaded workers within `nearDistance` of a player | full behavior every `nearIntervalTicks` |
| 1 far | other loaded workers | full behavior every `farIntervalTicks` |
| 2 unloaded | workers whose entity is not loaded, `unloadedSimulation.enabled` false | only re-checked; upkeep is reconciled when they load (at most 7 days are charged; older unpaid days are forgiven) |
| 3 abstract | unloaded workers with `unloadedSimulation.enabled` true | estimated production into a pending ledger |

Kings are always stepped on the kingdom pass when loaded. An idle worker (no template, or its template finished or stopped) sleeps for `idleIntervalTicks` and wakes on the next tick after it is assigned work.

## Work budgets

During each worker step the mod counts path searches (`PathNavigation.createPath`), block positions iterated by box scans (`BlockPos.betweenClosed`) and successful block changes (`Level.setBlock`). Once `pathfindsPerTick`, `blockScansPerTick` or `blockPlacementsPerTick` is spent, the remaining due workers wait for the next tick and run first then. A step that has started is never cut short, so one step can overshoot a budget. Only work done on the server thread inside a worker step is counted: King steps, vanilla villager AI and other mods are not. `/sovereignty perf` shows the per-tick averages and how many workers were deferred.

## Abstract simulation (tier 3)

Disabled by default. Enable with:

```json
"unloadedSimulation": {"enabled": true, "intervalTicks": 1200, "maxCatchUpDays": 3, "productionScale": 0.5, "offlineRecruitment": false}
```

**Measurement.** While a worker is loaded, every action's real inventory change is recorded for its template revision. Gains count only during producing primitives: renewable output (`harvest`, `harvest_plant`, `shear`, `milk`) and conversions of real inputs (`furnace`, `craft`, `stonecut`, `smith`). Mining and felling are never estimated, because an estimate cannot remove the finite blocks it would credit. Shearing drops wool on the ground and `collect_items` is not counted as production, so wool is not estimated either. Losses during any primitive except moves (`transfer_items`, `haul`, `inventory_storage`, `collect_items`, equipment changes) are inputs, so seeds planted, fuel burnt and food eaten are costs. Work time is the game time between loaded steps while the template runs. A rate is trusted after 2400 ticks of measured work with some output. Revising a template starts a new measurement.

**Estimate.** Every `intervalTicks`, an unloaded worker with a trusted rate for its current template gets one pending estimate covering the time since it was last loaded, at most `maxCatchUpDays`, scaled by `productionScale`. Outputs round down and inputs round up. The estimate is recomputed for the whole stretch each time under one stable UUID, so small rates are not lost to rounding. At most 64 estimates are pending per kingdom. Nothing enters any inventory. The King sees them in an "offline work (estimates are not goods)" observation section labelled ESTIMATED, with the last few settlements.

**Confirmation.** When the worker is next stepped while loaded, each pending estimate is settled once:

- rolled back if the worker's template or revision changed, its bed (when the chunk is loaded) is no longer a bed, or the work site is missing within 8 blocks (farmland or crops for harvests, a furnace-type block, stonecutter or smithing table, a live sheep or cow for shearing and milking; crafting needs no site), or an item ID no longer exists;
- otherwise the share is capped by the scarcest input the worker really carries; outputs are put into its inventory as far as they fit; then inputs are taken for the largest share actually delivered. Nothing is dropped on the ground. With no inputs or no space it rolls back.

A settled UUID is remembered (the last 512), so a replayed settlement changes nothing, and any settlement triggers a full save at once, so a crash cannot reload a delivered estimate as pending. Estimates of citizens who left the roster are rolled back. Each outcome is an `estimate_confirmed` or `estimate_rolled_back` event.

**Offline recruitment.** With `offlineRecruitment` on, a King may set the decision field `offlineRecruits` (0-8) as a standing order. While its kingdom is unloaded the server queues at most one recruitment per game day, only while the King's last loaded survey (the housing census of free valid beds and the bread in the King's own inventory) is at most `maxCatchUpDays` old and showed a free bed and bread for every queued recruit, and only within population caps. When the King loads again each queued recruit goes through the normal recruit path (real free bed near the King, real bread taken from the King) and is confirmed or rolled back. A rolled-back recruit is not retried. When the server has offline recruitment off, the order is not kept and the King gets an event saying so; the rest of its decision still applies. Offline attrition is the existing upkeep reconciliation: a citizen that cannot pay bread when it loads goes hungry and can starve.

**Limits.** Estimates are approximations of a measured rate, not a simulation of the world: crops do not grow, animals do not breed, tools do not wear, and storage chests are not filled while unloaded. Game time only passes while the server runs. Upkeep is still paid only when a citizen loads (at most 7 days), so a citizen that never loads never pays. There is no off-screen trade, construction, travel or combat.

## Saves and journal

Periodic saves rebuild only kingdoms marked changed and write text on a background thread; explicit saves and every fifth periodic save are full. A crash can lose an unmarked change from up to five periodic saves (about five minutes) back, instead of one. Journal events are written in batches by a background thread and flushed on stop; a crash can lose events still queued.

## Report and recommendation

`/sovereignty perf` adds to the MSPT, TPS and mod tick figures:

- citizens per tier, idle sleepers and work-budget averages (path searches and their milliseconds, blocks scanned, block changes, deferred workers);
- kingdoms, citizens, pending and in-flight King requests against `maxConcurrentRequests`;
- CPU cores and the one-minute system load average (unavailable on some platforms, including Windows), heap use;
- memory: the saved size, at the last save, of each persistent subsystem summed over kingdoms (templates, event memory, geography, construction and so on), the last state file size, queued journal events and scheduler slots. These are JSON sizes, a proxy for heap share, not exact object sizes.

The recommendation names the measured bottleneck: heap above 85% full, system load above the core count, path searches taking more than a quarter of the tick budget, or more Kings waiting than inference slots. It then gives the tick-headroom estimate as before. No benchmark numbers ship with the mod.
