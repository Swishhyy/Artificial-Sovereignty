# Known issues

| Area | Issue | Status |
|---|---|---|
| Real models | Small local models (qwen3:8b) often send malformed behavior graphs or government fields. Each is rejected with a specific reason, retried once with a correction, then reviewed again a minute later. Larger models should do better; not measured. | open |
| Client | Skins, admin pages, Mod Menu screens and the kingdom screen compile and pass unit tests but have not been looked at in a real client. | needs live check |
| Performance | No measured benchmarks yet; `/sovereignty perf` reports live MSPT. | open |
| Dedicated server | Vanilla pauses an empty server after 60 s (`pause-when-empty-seconds`), which stops Kings. Set it to 0 for unattended runs. | documented |
| Build | Gradle needs JDK 25; a JDK 21 `JAVA_HOME` fails. | workaround |
| Providers | OpenAI, Anthropic, Gemini and CLI adapters are only unit tested against recorded response shapes. | needs live check |
