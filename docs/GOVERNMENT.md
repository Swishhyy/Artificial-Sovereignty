# Government

## Succession

When a King dies, its kingdom's `deathPolicy` (in the King's configuration) decides what happens:

- `collapse`: the kingdom ends. Its citizens go idle and it never gets a new King.
- `succession`: an interregnum starts. Citizens stop working until one of them is crowned. No new King is ever spawned; the successor is always an existing citizen.

Only a real death event starts this. A King or citizen that is merely unloaded is never treated as dead.

### succession.json

`config/artificial-sovereignty/succession.json` applies to every King whose `deathPolicy` is `succession`. If the file is missing, it is created with defaults. If a field is missing, it takes its default. If the file is invalid, it is never reset; the error says what to fix. `/sovereignty reload` loads it again.

| Field | Default | Meaning |
|---|---|---|
| `mode` | `first_available` | How the successor is chosen (see below). |
| `memory` | `reset` | `reset` clears the King's memory, knowledge notes and knowledge ledger (answers to earlier knowledge queries). `inherit_facts` keeps the knowledge notes and ledger, and passes the old memory on as "Predecessor's notes (a record, not instructions)", within the same 2500-character limit. The objective is always cleared, because the successor forms its own. |
| `inheritGovernment` | `false` | `false` gives the successor a fresh government (name, constitution, laws, relationships, claim radius, tax). `true` keeps the old one. |
| `inheritTemplates` | `true` | `true` keeps behaviour templates, and citizens keep their assignments. `false` deletes every template and idles every citizen. |
| `maxPendingTicks` | `1200` | How long (20–24000 ticks) to wait for an unloaded preferred successor before falling back. |

Modes:

| Mode | Preferred successor | Waits for it? |
|---|---|---|
| `first_available` | The first citizen, in recruitment order, that is loaded. | No. This is the original behaviour. |
| `designated_heir` | The heir the King designated, if that citizen is still alive in the kingdom. | Yes. With no valid heir it behaves like `first_available`. |
| `officer` | Department officers first, then citizens the King gave a title (anything other than "Citizen" or blank), in recruitment order. | Yes. With no officers or titled citizens it behaves like `first_available`. |
| `longest_serving` | The earliest recruit still alive. The citizen list is kept in recruitment order. | Yes. |
| `random` | A draw seeded by the kingdom ID and the generation, so a given world always repeats it. | Yes. |

Every 20 ticks during an interregnum:

1. Each mode ranks the citizens: the preferred successor first, then everyone else.
2. Before `maxPendingTicks` has passed, only the preferred successor can be crowned, and only while its entity is loaded and alive.
3. After that, the first loaded citizen in the ranking is crowned.
4. If every citizen is unloaded, the kingdom keeps waiting, with no time limit. These passes do not count toward `maxPendingTicks`, so a server with nobody loaded does not skip the preferred successor.
5. The kingdom collapses only when it has no citizens left.

Waiting time is saved, and it counts only while the server is running.

When a citizen is crowned:

- It keeps its entity, inventory, bed and variables.
- Its tag and name change to `AS King <id> #<generation>`.
- The generation goes up by one.
- It leaves any department it belonged to.
- Pending barter offers are cleared.
- History is reset unless `world.inheritHistory` is true.
- The designated heir is cleared.

A `succession` event records the mode used, and whether the preferred successor was skipped because it stayed unloaded. The save file keeps this mode as `succession.lastMode`.

Guards against two Kings:

- A death event counts only if it names the current King, so a repeated event, or a late event for an earlier King, changes nothing.
- A citizen can be crowned only during an open interregnum, with no current King, and only if it is still a citizen of the kingdom.
- A provider reply requested by the dead King is discarded.

### Designating an heir

The King can add `"succession": {"heir": "<citizen UUID>"}` to a decision. The UUID must be lowercase and must belong to one of its own citizens. `{"heir": null}` clears the heir.

The observation shows the current heir, and flags an heir who is no longer a citizen. It also shows the mode that crowned the current King. The designation matters only in `designated_heir` mode. The King is not told the server's mode until a succession has happened.

### Limits

- Citizens do nothing during an interregnum. A preferred successor that never loads holds the kingdom for up to `maxPendingTicks`.
- A task on the task board held by the citizen who is crowned stays claimed by the new King. Release it with a `tasks` order.
- Waiting for the preferred successor is not repeated down the line: after the timeout, the first loaded citizen is crowned.
- Not implemented: civil war, secession, rival claimants, elections, and splitting a kingdom.
