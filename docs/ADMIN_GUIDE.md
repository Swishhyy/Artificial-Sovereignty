# Administrator guide

## Admin GUI

Operators (permission level 2+) open the panel with `/sovereignty panel`. A client without the mod gets the text status instead.

### Pages

| Page | Shows | Actions |
| --- | --- | --- |
| Dashboard | Kingdoms (active of total), population, server MSPT (avg/p95) and TPS from the server's last 100 tick times, pending King requests, integrity (load recovery, roster repairs, retired orphan Kings, rolled-back decisions, or why the mod is inactive; see [RELIABILITY.md](RELIABILITY.md)), one provider-health line per enabled King, the two latest events of each kingdom | none |
| Kings | Per configured King (max 32): enabled, status, objective, generation, claim location, request/failure counts, citizen and template counts, and the editable settings | Enable/Disable (`/sovereignty configure <id> enabled <bool>`), Edit / add (field editor using `configure` and `addking`), Review all (`/sovereignty review`) |
| Citizens | For the selected King: title, UUID, template, interpreter state, hunger days, inventory item counts (`unloaded` when the villager is not loaded, which never means it died) | paging |
| Templates | For the selected King: template ID, report version, number of states, citizens assigned, outcome report summary | paging |
| Journal | The selected King's recent events, newest first, filtered on the server by text (case-insensitive, 64 characters max) and category | filter, category cycle, paging |
| Performance | The same text as `/sovereignty perf` | none |
| Settings | Scalar rules, limits and world settings | Rules / Limits / World open a field editor using `/sovereignty setting` |

Click any row to read its full text. Hovering a line that does not fit shows it as a tooltip. The mouse wheel scrolls the list.

### Refresh

- **Refresh** asks the server for the open page again. **Auto** cycles off / 5 s / 15 s / 30 s and re-requests the open page at that interval while the panel is open. Each request is one bounded packet (page, King, offset, filter text, category).
- Opening a page, changing the King, paging and every action also request the page.
- The client paces its requests and the server drops more than one request per player per 10 ticks.

### Security and bounds

- The server re-checks operator permission on every page request and every action. Actions only run the existing `/sovereignty` commands, which check permission again and validate values.
- Request fields are validated server-side (known page, King ID `[a-zA-Z0-9_-]{0,40}`, offset 0 to 10000, filter text without control characters). An invalid request gets a chat message and no data.
- Pages hold at most 20 rows. Each value is one line of at most 300 characters. A page's JSON is kept under 30000 characters by dropping trailing rows, which stay reachable with **Next**.
- Never sent to clients: API key environment variable names (or their values), CLI executables and arguments. Endpoint user info, query strings and fragments are removed and replaced by `[redacted]`. An endpoint that does not parse as a URL is shown only as `[redacted]`.
- Saving a field whose value is unchanged sends nothing, so a redacted endpoint is never written back. To change an endpoint, type the full new URL.

### Limits

- The journal reads the kingdom's in-memory recent-event history (the last 4000 characters, also given to the King). It has no timestamps. The full append-only journal in `<world>/data/as-events/<king>.jsonl` is not read by the panel.
- Events on the dashboard are the latest per kingdom, not ranked by importance.
- There is no per-King review button, because no per-King review command exists. **Review all** reviews every enabled King.
- An auto-refresh rebuilds the open page, so the journal filter box loses keyboard focus. Its text is kept.
- Command feedback ("King configuration saved.", validation errors) still appears in chat behind the panel.
- Layout was designed for scaled screens down to 320x240 (GUI scale 4 on small windows): tabs wrap into rows, buttons share the content width, and lists scroll. It has been compiled but not yet checked visually in a running client.
