# Resume state

Updated 2026-12-19.

- **Branch:** `feat/citizen-mob` (stacked on `fix/decision-shapes`, PR #17); both await the user's merge.
- **Citizen mob:** Kings and citizens are `artificial-sovereignty:citizen` (player model, 36-slot inventory, armor and held items drawn, faction-recoloured skin from `textures/entity/citizen.png`, gold crown for Kings). Tagged villagers in old saves convert on load (smoke-checked with a loose tagged villager only; a live King's conversion is not yet verified). Clients now need the mod. Skins checked only as offline previews, not in a running client.
- **Done:** all directive phases and GitHub issues #7–#15 are implemented (tracker: `[?]` = awaiting live verification).
  - 524 unit tests pass.
  - The three server smoke scenarios pass.
  - CI passes in about 2 minutes, with parallel jobs.
  - The client starts in CI.
- **Real model:** `qwen3:8b` Kings spawn, found claims, get decisions accepted, publish jobs, recruit and send diplomacy. Many decisions from this small model are still rejected and corrected.
- **Harness notes:**
  - `scripts/live-model-session.py` sets `pause-when-empty-seconds=0` and loads more areas until Kings find land.
  - `scripts/benchmark.py` appends measured rows to BENCHMARKS.md.
- **Build:** JDK 25 is required: `JAVA_HOME=~/.gradle/jdks/eclipse_adoptium-25-amd64-windows.2`.
- **Next:**
  1. Real-client check of skins, admin panel, Mod Menu and the kingdom screen.
  2. Multi-hour real-model sessions.
  3. Larger benchmark scenarios (8 Kings / 250+).
  4. Common remaining qwen3:8b rejections: undefined transition targets, blueprint offsets outside ±16, find_block radius above 16.
