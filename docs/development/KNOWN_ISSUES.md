# Known issues

| Area | Issue | Status |
|---|---|---|
| Persistence | A corrupt state file disables the mod for the session; no backup to recover from. | open |
| Persistence | No save format version. | open |
| Decisions | Several decision fields mutate state before later fields are validated (e.g. offers, knowledge, blueprints applied before assignments). | open |
| Players | Hostility and membership are keyed by player name, not UUID. | open |
| Build | Local dev machine's `JAVA_HOME` is JDK 21; Gradle must be run with JDK 25. | workaround |
| Smoke test | Script assumes POSIX (`python3`, `./gradlew`, `killpg`). | open |
