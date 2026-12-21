# Commands

Admin commands need operator level 2 (gamemaster) or higher, checked on the server on every use. `/sovereignty update` needs level 3 (admin). Kings never get commands of any kind.

## Administration: `/sovereignty`

| Command | What it does |
|---|---|
| `status` | Every King: spawned or not, why not (spawn blocked, scouting, collapsed), population, objective. |
| `inspect <king>` | Laws, inventory, workers and their states, requests, provider health and work reports for one King. |
| `panel` | Opens the admin GUI (see [ADMIN_GUIDE.md](ADMIN_GUIDE.md)). Players only. |
| `review` / `review <king>` | Asks every enabled King, or one King, for a strategic decision now, within request limits. |
| `decree <king> <order>` | Operator only. Stays in force and is shown at every review until replaced or cleared with `decree <king> clear`. Sends a binding order, for example `decree king_1 declare war on king_2`. The King is asked at once and told to carry it out with its own actions, or to say why it cannot. An order that takes days becomes its plan, and naming another kingdom by id tells the King it exists. Its decision is still validated, so it cannot do anything a King normally could not. Minecraft's chat box stops at 256 characters; for a longer order write it in `config/artificial-sovereignty/decrees/NAME.txt` (up to 2000 characters) and send `decree <king> file:NAME`. |
| `perf` | Tick timing (MSPT/TPS), per-tier citizen counts and a hardware recommendation from measured data. |
| `debug` | Writes a debug report to `<world>/data/as-debug/report-<time>.txt`: status, performance, every King's inspection and its event timeline (decisions, rejections with reasons, jobs, recruitment, failures). Send this file when reporting a problem. |
| `reload` | Reloads all files in `config/artificial-sovereignty/`. An invalid file is reported and the previous settings are kept. |
| `addking <id>` | Creates a new, disabled King. Configure it, then enable it. |
| `configure <king> <field> <value>` | Sets one King field (`enabled`, `provider`, `model`, `endpoint`, `deathPolicy`, `apiKeyEnvironmentVariable`, `startingVillagers`, `startingBread`, `starterBeds`). |
| `limit <field> <value>` | Sets one population or request limit. |
| `setting <scope> <field> <value>` | Sets one field in a settings file (scopes as listed in the panel's World page). |
| `laws <king>` | The King's current laws. |
| `provider <king> health\|test\|models` | Provider health, a connection test, or the models the endpoint lists (Ollama and OpenAI-compatible). |
| `spawn` | Tries to spawn missing Kings near you now. Separation and protected-area rules still apply; the reply says why nothing spawned. |
| `recruit` | Runs recruitment checks for the Kings now. Bread, beds and population caps still apply. |
| `protect add <dimension> <x> <z> <radius>` / `protect remove <index>` | Adds or removes a protected area where Kings and citizens may not build, break, gather or fight. |
| `dimension allow\|deny <dimension>` / `dimension all` | Which dimensions Kings and citizens may act in. At least one stays allowed. |
| `update status\|check\|download\|apply` | The opt-in release updater (off by default, see [UPDATES.md](UPDATES.md)). |

## Players: `/kingdom`

| Command | What it does |
|---|---|
| `/kingdom list` | Known kingdoms and their rulers. |
| `/kingdom info <king>` | Identity, ruler, laws and your standing with that kingdom. |
| `/kingdom screen <king>` | Opens the kingdom screen (identity, laws, offers, contracts, your record, conversation). |

## Chat

Players talk to Kings in ordinary chat by starting a message with `@<king id>`, for example `@king_1 hello`. Chat verbs such as `join`, `leave`, `donate`, `pay fine`, `surrender`, `petition` and `settle` are listed in [PLAYER_GUIDE.md](PLAYER_GUIDE.md). A per-player cooldown limits how often chat can trigger a King's review.
