# Testing matrix

Levels: **C** compiled · **U** unit tested · **I** dedicated-server integration (smoke) · **L** live client · **M** real LLM · **P** performance measured.

| Feature | C | U | I | L | M | P |
|---|---|---|---|---|---|---|
| Decision parsing / validation | ✔ | ✔ | ✔ | | | |
| Behavior interpreter | ✔ | ✔ | ✔ | | | |
| Recruitment + upkeep | ✔ | ✔ | ✔ | | | |
| Craft / smelt / harvest / plant / barter / doors | ✔ | | ✔ | | | |
| Government + law enforcement | ✔ | ✔ | | | | |
| Diplomacy inbox | ✔ | ✔ | ✔ | | | |
| Succession / collapse | ✔ | | ✔ | | | |
| Offline restart persistence | ✔ | ✔ | ✔ | | | |
| Skins, admin GUI | ✔ | | | | | |

Baseline run 2026-12-19: `gradlew build` green locally (JDK 25); CI build + smoke green on main 87c6005.
