# Resume state

Update after each milestone. Read this and IMPLEMENTATION_TRACKER.md first when resuming.

- Branch: `feature/foundation-seams`
- Base: `main` at 87c6005 (all PRs #1–#4 merged)
- Current task: tracker docs, then extension-seam refactor (action registry, decision handlers, save envelope)
- Build: `./gradlew build` needs a Java 25 JVM. On the dev machine `JAVA_HOME` defaults to JDK 21; use the Gradle-provisioned JDK at `~/.gradle/jdks/eclipse_adoptium-25-amd64-windows.2`.
- Smoke test: `bash scripts/server-smoke.sh` (CI on Ubuntu). Fixed ports 25575–25577; refuses to run if `smoke-run/` exists. One run at a time.
- Local model available for live tests: Ollama `qwen3:8b`, `qwen3.5:4b`.

## Known problems

- See KNOWN_ISSUES.md.

## Next step

Finish the seam refactor with the smoke test green, then parallelize feature clusters.
