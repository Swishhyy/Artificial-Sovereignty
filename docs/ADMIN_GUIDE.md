# Administrator guide

## Admin GUI

Operators (permission level 2+) open the panel with `/sovereignty panel`. A client without the mod gets the text status instead. Every `/sovereignty` admin command, including `status`, `perf`, `inspect` and `provider`, and every panel page request needs level 2 (`COMMANDS_GAMEMASTER`); `update` needs level 3. Players use `/kingdom` and `/sovereignty laws <king>`.

With Mod Menu installed, the mod's Configure button inside a world offers the same panel (it sends `/sovereignty panel`); from the title screen it edits the local config files instead ([CONFIGURATION.md](CONFIGURATION.md#mod-menu-configuration-screen)).

### Pages

| Page | Shows | Actions |
| --- | --- | --- |
| Dashboard | Kingdoms (active of total), population, server MSPT (avg/p95) and TPS from the server's last 100 tick times, pending King requests, integrity (load recovery, roster repairs, retired orphan Kings, rolled-back decisions, or why the mod is inactive; see [RELIABILITY.md](RELIABILITY.md)), one provider-health line per enabled King, the two latest events of each kingdom | none |
| Kings | Per configured King (max 32): enabled, status, objective, generation, claim location, request/failure counts, citizen and template counts, and the editable settings | Enable/Disable (`/sovereignty configure <id> enabled <bool>`), Edit / add (field editor using `configure` and `addking`), Review all (`/sovereignty review`) |
| Citizens | For the selected King: title, UUID, template, interpreter state, hunger days, inventory item counts (`unloaded` when the villager is not loaded, which never means it died) | paging |
| Jobs | For the selected King: job (behavior template) ID, report version, number of states, citizens assigned, outcome report summary | paging |
| Journal | The selected King's recent events, newest first, filtered on the server by text (case-insensitive, 64 characters max) and category | filter, category cycle, paging |
| Dashboard | Kingdoms (active of total), population, server MSPT (avg/p95) and TPS from the server's last 100 tick times, pending King requests, one provider-health line per enabled King, the two latest remembered events of each kingdom | none |
| Kings | Per configured King (max 32): enabled, status, objective, generation, claim location, request/failure counts, citizen and template counts, interregnum progress, the succession rules in force (with per-King overrides), and the editable settings | Enable/Disable, Edit / add (field editor using `configure` and `addking`), Review (`/sovereignty review <id>`), Review all, Inspect (opens Civilization) |
| Providers | Retry and health rules, then per King: primary route with redacted endpoint, whether its key variable is set (yes/no only), fallback route, health (failures, latency, active route), daily request/token budgets, usage today, lifetime requests and reported tokens, the last rejected decision. Cost is not tracked: the mod has no price table. | Test connection (`/sovereignty provider <id> test`, one request, result in chat), Health to chat |
| Civilization | For the selected King: government (name, constitution, laws, enforcement, offices, relationships, claim, tax), population (generation, citizens, members, departments, officers), the King's objective, memory and recall note, every section of the King's own observation (food, storage, construction, blueprint materials, tasks and departments, military, treaties, justice, reputation, housing, citizen condition, succession, identity, contracts, portals, geography), and its remembered history and recent days | none |
| Citizens | For the selected King: name tag (as players see it), appearance category, title, UUID, rank (officer/member of a department), managers, job (behavior template), interpreter state, running action and target, held task, position, health, equipment, inventory, hunger days, bed and last sleep, recent failures (template states and task-board failures naming the citizen). Entity facts show `unloaded` when the villager is not loaded, which never means it died. | paging |
| Jobs | Citizen jobs, which are the King's behavior templates (the page was called Templates). For the selected King: template ID, report version, states, citizens assigned, workers by state, kept versions, outcome report. Click a job to inspect it: an overview (live version, initial state, workers by state, report, validation result and unreachable states, parameters, interrupts), one row per state in breadth-first order (action, edges, conditions, timeout/retries/cooldown, workers here, failures this revision) and the kept previous versions with what changed since. | Draw graph, All jobs |
| Blueprints | The selected King's building designs, kept apart from jobs: ID, own block count, parts it composes, parameters with defaults, and the item totals with default parameters and parts expanded (or why the design cannot be expanded) | paging |
| Journal | The selected King's remembered events (long-term notable and critical events plus the recent buffer), newest first, filtered on the server by text, category, importance (important = notable or critical, or one level), game-day range and citizen UUID | filters, paging |
| Citizens | For the selected King: name tag (as players see it), appearance category, title, UUID, rank (officer/member of a department), managers, template, interpreter state, running action and target, held task, position, health, equipment, inventory, hunger days, bed and last sleep, recent failures (template states and task-board failures naming the citizen). Entity facts show `unloaded` when the villager is not loaded, which never means it died. | paging |
| Templates | For the selected King: template ID, report version, states, citizens assigned, workers by state, kept versions, outcome report. Click a template to inspect it: an overview (live version, initial state, workers by state, report, validation result and unreachable states, parameters, interrupts), one row per state in breadth-first order (action, edges, conditions, timeout/retries/cooldown, workers here, failures this revision) and the kept previous versions with what changed since. | Draw graph, All templates |
| Journal | The selected King's console: remembered events (long-term notable and critical events plus the recent buffer), newest first, one entry per event as `D<day> category: summary`, wrapped to the panel width and colored by kind (red errors and rejections, orange warnings such as exhausted budgets, shortages and war, cyan King speech, proclamations and diplomacy, yellow other notable events, gray routine). Includes what each King said in chat (`king_message`), decisions, rejections and provider errors. Filtered on the server by text, category, importance (important = notable or critical, or one level), game-day range and citizen UUID | filters, paging, click an entry for its full text |
| Performance | The same text as `/sovereignty perf` | none |
| Settings | Scalar settings of `config.json` (rules, limits, world) and of `providers`, `performance`, `players`, `housing`, `succession` and `governance` files; protected areas; dimension permissions; which files come from the world's own directory. A file that fails to load shows its error instead of its values. | one field editor per scope (`/sovereignty setting <scope> <field> <value>`), Protected areas (`/sovereignty protect add <dimension> <x> <z> <radius>`, `protect remove <index>`), Dimensions (`/sovereignty dimension allow|deny <id>`, `dimension all`) |

The graph view draws each state as a box in a column by its distance from the initial state (states nothing reaches from the initial state, including interrupt targets, go in the last column). Edges are lines coloured by kind: green success, red failure, orange timeout, blue condition. A blue box has workers in it, a red box has failures this revision. Hover a box for its details; the mouse wheel scrolls vertically and the arrow buttons sideways.

Click any row to read its full text. Hovering a line that does not fit shows it as a tooltip. The mouse wheel scrolls the list.

### Chat

Kingdom chat lines are short and colored: `[king]` in a color fixed per King ID, then one line of at most 120 characters. King speech is cyan, citizen messages gray, proclamations yellow and cyan. Longer text is cut with `...` and shown in full when hovering the line. Every King message is also written to that King's Journal (`king_message`). A King repeating the same public line within five in-game minutes (6000 ticks) is kept out of chat; it is still journaled. Entering a claim shows one line; hover `[details]` for the government, laws, enforcement and tax. A rejected decision tells the player who asked only that it was rejected; the reason is in the Journal and the server log.

### Refresh

- **Refresh** asks the server for the open page again. **Auto** cycles off / 5 s / 15 s / 30 s and re-requests the open page at that interval while the panel is open. Each request is one bounded packet (page, King, offset, filter text, category, subject, importance, day range).
- Opening a page, changing the King, paging and every action also request the page.
- The client sends at most one request per 600 ms and the server drops more than one request per player per 500 ms, both in wall-clock time, so a lagging server does not drop paced clicks. A request with no answer after 2 seconds is sent once more.
- Leaving a server clears the panel's pages and selections, so nothing from one server shows on the next. Dashboards that arrive after a command do not change the selected King.

### Security and bounds

- The server re-checks operator permission on every page request and every action. Actions only run the existing `/sovereignty` commands, which check permission again and validate values.
- Request fields are validated server-side (known page, King ID `[a-zA-Z0-9_-]{0,40}`, offset 0 to 10000, filter text without control characters, subject `[a-zA-Z0-9_-]{0,64}`, a known importance, days 0 to 100000000 with from <= to). An invalid request gets a chat message and no data.
- Pages hold at most 20 rows (a template's graph up to 129, one per state plus the overview). Each value is one line of at most 300 characters. A page's JSON is kept under 30000 characters by dropping trailing rows, which stay reachable with **Next**.
- Never sent to clients: API key environment variable names (or their values), CLI executables and arguments; the Providers page only says whether a key variable is set. Provider fallbacks and other maps or lists stay file-only and cannot be edited from the panel. Endpoint user info, query strings and fragments are removed and replaced by `[redacted]`. An endpoint that does not parse as a URL is shown only as `[redacted]`.
- Save always sends the box's value, even if unchanged, so reverting an earlier save works. A value that still contains `[redacted]` is never sent, so a redacted endpoint is never written back; to change an endpoint, type the full new URL. The editor does not treat a sent value as saved: reopen it to see what the server kept (a rejected value is reported in chat).

### Limits

- The journal reads the kingdom's remembered events (at most 96 long-term and 48 recent), not the full append-only journal in `<world>/data/as-events/<king>.jsonl`. Events from old saves without a day are shown with day `?` and are excluded by a day upper bound.
- The citizen filter matches the UUID text inside event summaries; events that do not name the citizen are not found.
- Events on the dashboard are the latest per kingdom, not ranked by importance.
- A template graph larger than one packet (about 30000 characters) shows the states that fit and says how many are missing.
- Cost per provider is not shown; the panel shows token counts instead.
- Settings-file scopes show what the files on disk hold; after a hand edit they can differ from the settings in force until `/sovereignty reload`.
- A section of the Civilization page that fails to render (for example while the King is unloaded) shows `unavailable` and is logged instead of failing the page.
- Settings values are sent as single words; a value with spaces cannot be set from the panel.
- Editing a settings file writes it, then reloads every file. If another file is invalid at that moment, the edit is saved but not applied until the other file is fixed and `/sovereignty reload` succeeds; chat says so.
- An auto-refresh rebuilds the open page, so a filter box loses keyboard focus. Its text is kept.
- Command feedback ("King configuration saved.", validation errors, provider test results) appears in chat behind the panel.
- The console shows only the remembered events, not the full append-only journal; entries are wrapped, not paged within a row, and the server pages 20 entries at a time.
- Layout was designed for scaled screens down to 320x240 (GUI scale 4 on small windows): tabs wrap into rows, buttons share the content width, and lists scroll. The new pages, list editors and graph view have been compiled but not yet checked visually in a running client.
