# Resume state

Updated 2026-12-20.

- **Branch:** `feat/citizen-speech-and-swing` (PR #25), being merged into `main`. PR #24 is merged. Version `0.1.0.0`.
- **On this branch:** stuck and stalled recovery; player-like workstations; decision slips tidied; Markdown memory folders (`data/artificial-sovereignty/memory/<king>/`) with one-time conversion of `data/as-events`; permanent recipe book; Discord webhook feed (`discord.json`).
- **Checks:** 561 unit tests pass. Conversion checked on a copy of a real save (291 events, none lost).
- **Never checked:** a real client (skins, panel, Mod Menu), posting to a real Discord webhook.
- **Build:** JDK 25 is required: set both `JAVA_HOME` and `PATH` to `~/.gradle/jdks/eclipse_adoptium-25-amd64-windows.2`, or Gradle falls back to Java 21 and fails.
- **Next:** the user's own play test with the Discord feed on; multi-hour real-model sessions.
