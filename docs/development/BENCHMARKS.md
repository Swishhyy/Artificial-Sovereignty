# Benchmarks

Produced by `scripts/benchmark.py`: a disposable dedicated server, a local mock provider (no inference cost), every citizen on a looping find/walk/wait job, daylight frozen. Numbers are the server's own `/sovereignty perf` samples every 5 s over the measuring window. MSPT columns are milliseconds per tick; heap is GiB used; save is one `save-all flush` in seconds.

| Date | Kings | Target villagers | Reached | Avg MSPT | p95 MSPT | Peak MSPT | Min TPS | Mod ms/tick | Path searches/tick | Heap GiB | Save s |
|---|---|---|---|---|---|---|---|---|---|---|---|
| 2026-12-19 | 1 | 10 | 11 | 0.23 | 0.33 | 37.65 | 20.0 | 0.050 | 0.18 | 0.51 | 0.1 |
