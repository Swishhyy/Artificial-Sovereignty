# Testing matrix

Levels: **C** compiled · **U** unit tested · **I** dedicated-server smoke test with a scripted mock provider · **L** played in a real client · **M** real LLM session · **P** performance measured.

Only results that were actually run are marked. Last refresh: 2026-12-19, branch `integration/wave-3`.

| Area | C | U | I | L | M | P |
|---|---|---|---|---|---|---|
| Decision parsing, validation, rollback | ✔ | ✔ | ✔ | | ✔ | |
| Behavior interpreter, templates, retire, rollback | ✔ | ✔ | ✔ | | | |
| Recruitment, upkeep, starvation | ✔ | ✔ | ✔ | | | |
| Craft, smelt, harvest, plant, barter, doors | ✔ | ✔ | ✔ | | | |
| Tree felling, long-distance travel | ✔ | ✔ | ✔ | | | |
| Farming, livestock breeding | ✔ | ✔ | ✔ | | | |
| Military, war, contracts, logistics haul | ✔ | ✔ | ✔ | | | |
| Housing checks, layered memory recall | ✔ | ✔ | ✔ | | | |
| Nether portal lighting | ✔ | ✔ | ✔ | | | |
| Government, laws, justice | ✔ | ✔ | | | | |
| Diplomacy, treaties | ✔ | ✔ | ✔ | | | |
| Succession, collapse | ✔ | ✔ | ✔ | | | |
| Save, offline restart, backups | ✔ | ✔ | ✔ | | | |
| King spawn and scouting on real terrain | ✔ | ✔ | | | ✔ | |
| Providers: retries, fallback, budgets | ✔ | ✔ | | | ✔ (Ollama only) | |
| Client startup (mixins load, title screen) | ✔ | ✔ | | CI (Xvfb) | | |
| Skins, admin GUI, Mod Menu screens, kingdom screen | ✔ | ✔ | | | | |
| Performance tiers, `/sovereignty perf` | ✔ | ✔ | | | | |

## Runs

- Unit tests: 524 passing (`gradlew build`, JDK 25).
- Smoke tests (local, Windows): `server-smoke.sh`, `server-smoke-wave1.sh`, `server-smoke-wave2.sh` all pass.
- CI: client startup smoke passed under Xvfb.
- Real model (`qwen3:8b` on local Ollama, two Kings): sessions found and fixed four blockers.
  1. Kings never spawned.
  2. Unknown fields rejected whole decisions.
  3. The test server paused when empty.
  4. The observation repeated sections.
  Latest 15-minute session: one King had 4 decisions accepted, published jobs, recruited a citizen and sent diplomacy; the other was still scouting.
- Not run: OpenAI, Anthropic, Gemini and CLI providers (paid, not authorised); real-client play; benchmarks.
