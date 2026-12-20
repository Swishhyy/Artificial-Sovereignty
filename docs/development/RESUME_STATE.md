# Resume state

Updated 2026-12-19.

- **Branch:** `feat/kingdom-life`, stacked on `feat/citizen-mob` (PR #18), which is stacked on `fix/decision-shapes` (PR #17). All await the user's merge. Version `0.1.0.0`.
- **On this branch:** memory cap, daily summaries and standings; review backoff for stalled Kings; starter library and `adopt`; `store`; `travel nearest=`; vanilla foods; pantry upkeep from chests; witnessed theft and the `theft` condition; retaliation actions with `retaliation.json`; read-only inventory peek.
- **Not done:** debts are not filled in automatically from fines or contracts (the King writes them in `standings`). The per-request prompt size was not reduced; only how often stalled Kings are asked.
- **Checks:** 537 unit tests pass. The wave-2 smoke test now also covers `store` and `adopt`.
- **Never checked in a real client:** skins, the admin panel, Mod Menu screens, the kingdom screen, the inventory peek window. Retaliation actions are only unit-tested (settings and daily limit), not run on a server.
- **Build:** JDK 25 is required: `JAVA_HOME=~/.gradle/jdks/eclipse_adoptium-25-amd64-windows.2`.
- **Next:** the user's in-game theft and retaliation test; real-client checks; multi-hour real-model sessions; larger benchmarks.
