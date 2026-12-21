# Government

## Succession

When a King dies, its kingdom's `deathPolicy` (in the King's configuration) decides what happens:

- `collapse`: the kingdom ends. Its citizens go idle and it never gets a new King.
- `succession`: an interregnum starts. Citizens stop working until one of them is crowned. No new King is ever spawned; the successor is always an existing citizen.

Only a real death event starts this. A King or citizen that is merely unloaded is never treated as dead.

### rules/succession.json

`config/artificial-sovereignty/rules/succession.json` applies to every King whose `deathPolicy` is `succession`. If the file is missing, it is created with defaults. If a field is missing, it takes its default. If the file is invalid, it is never reset; the error says what to fix. `/sovereignty reload` loads it again.

| Field | Default | Meaning |
|---|---|---|
| `mode` | `first_available` | How the successor is chosen (see below). |
| `memory` | `reset` | `reset` clears the King's memory, knowledge notes and knowledge ledger (answers to earlier knowledge queries). `inherit_facts` keeps the knowledge notes and ledger, and passes the old memory on as "Predecessor's notes (a record, not instructions)", within the same 2500-character limit. The objective is always cleared, because the successor forms its own. |
| `inheritGovernment` | `false` | `false` gives the successor a fresh government (name, constitution, laws, relationships, claim radius, tax). `true` keeps the old one. |
| `inheritTemplates` | `true` | `true` keeps behaviour templates, and citizens keep their assignments. `false` deletes every template and idles every citizen. |
| `maxPendingTicks` | `1200` | How long (20–24000 ticks) to wait for an unloaded preferred successor before falling back. |
| `successorModels` | `[]` | Model ids the administrator approves for successors, used in turn: the King of generation 2 gets the first, generation 3 the second, and so on, wrapping around. Only the model changes; provider, endpoint and credentials stay as configured. Empty keeps the previous model. The model is never chosen from model output. |
| `instability` | `off` | `claimants`: after a coronation, up to 3 officers or titled citizens are recorded as rival claimants and shown to the new King. `civil_war`: in addition, the first loaded claimant secedes (see below). |
| `reservedSlots` | `[]` | Disabled King ids in `config.json` that the mod may enable for kingdoms born of secession or civil war. |
| `allowSecession` | `false` | A King may grant a settlement independence. |
| `allowMergers` | `false` | Accepted `merge` accords fold one kingdom into another. |
| `refoundCollapsed` | `false` | A collapsed kingdom whose citizens survive starts a new realm in the same slot. |

Modes:

| Mode | Preferred successor | Waits for it? |
|---|---|---|
| `first_available` | The first citizen, in recruitment order, that is loaded. | No. This is the original behaviour. |
| `designated_heir` | The heir the King designated, if that citizen is still alive in the kingdom. | Yes. With no valid heir it behaves like `first_available`. |
| `officer` | Department officers first, then citizens the King gave a title (anything other than "Citizen" or blank), in recruitment order. | Yes. With no officers or titled citizens it behaves like `first_available`. |
| `longest_serving` | The earliest recruit still alive. The citizen list is kept in recruitment order. | Yes. |
| `random` | A draw seeded by the kingdom ID and the generation, so a given world always repeats it. | Yes. |
| `election` | The citizen with most votes. Each living citizen casts one vote by a fixed rule: for the first living officer of its department, else its squad leader, else the late King's designated heir, else the longest-serving citizen. Ties go to the earlier recruit. | Yes. |
| `contest` | The citizen with the most successful actions recorded by `gameplay/housing.json` characteristics (`experience`). Ties go to the earlier recruit. | Only if someone has a record; otherwise it behaves like `first_available`. |
| `dynasty` | The King's royal family in its listed order, then the designated heir, then everyone else. | Yes. With no living family or heir it behaves like `first_available`. |

Every 20 ticks during an interregnum:

1. Each mode ranks the citizens: the preferred successor first, then everyone else.
2. Before `maxPendingTicks` has passed, only the preferred successor can be crowned, and only while its entity is loaded and alive.
3. After that, the first loaded citizen in the ranking is crowned.
4. If every citizen is unloaded, the kingdom keeps waiting, with no time limit. These passes do not count toward `maxPendingTicks`, so a server with nobody loaded does not skip the preferred successor.
5. The kingdom collapses only when it has no citizens left. The exception is a King who dies before the kingdom
   founded a claim or gained any citizen: a new King of the next generation arrives and founds again, with the
   kingdom's memory and lessons, up to 3 times.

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

### Designating an heir and royal family

The King can add `"succession": {"heir": "<citizen UUID>", "family": ["<uuid>", ...]}` to a decision. Either key may be given alone. UUIDs must be lowercase and belong to the King's own citizens. `{"heir": null}` clears the heir and `"family": []` clears the family (at most 8).

The observation shows how the realm began (if it began by secession, civil war or re-founding), the mode that crowned the current King, the heir and family (flagging anyone no longer a citizen) and rival claimants. The heir matters in `designated_heir`, `election` (as the last-resort vote) and `dynasty`; the family only in `dynasty`. The King is not told the server's mode until a succession has happened.

### Secession and independence

With `allowSecession` on and a vacant reserved slot, a King may release a settlement:

```json
{"succession": {"independence": {"slot": "king_3", "ruler": "<uuid>", "citizens": ["<uuid>"], "radius": 12}}}
```

- A reserved slot is vacant while it is listed in `reservedSlots`, disabled in `config.json`, and holds no King, citizens or interregnum. With `allowSecession` on, the King's succession observation lists the vacant slots.
- The ruler must be a loaded citizen. Up to 32 other citizens can go with it.
- The new claim is a square of half-width 8–32 around the ruler. It must lie wholly inside the granting King's claim and must not include that claim's center. The area is ceded by the old kingdom.
- The mod enables the slot in `config.json` first (it keeps the administrator's provider, model and credentials for that slot), then moves the citizens and crowns the ruler through the ordinary succession path.
- The new kingdom starts with a fresh government and memory, generation 1. It keeps the templates its citizens were running. Nobody is spawned, and nobody stays in both kingdoms.
- Enabling a slot rewrites `config.json`, which discards every King's in-flight provider reply (as an admin edit does).

### Claimants and civil war

With `instability` set to `claimants` or `civil_war`, every coronation records up to 3 rival claimants: department officers, then titled citizens, other than the new King.

Under `civil_war`, the first loaded claimant secedes into the first vacant reserved slot. Its followers go with it: members and officers of departments it is an officer of, and members of the squad it leads. Unlike independence, the new claim (half-width 16 around the claimant) is not carved out of the old one, so the claims overlap and both Kings see the dispute. With `allowKingWarfare` on, both sides declare war on each other. Without a vacant slot there is no split; the claims are only recorded.

A civil war ends like any war: peace, surrender, one side collapsing, or a merge accord (reunification).

### Mergers

A `merge` accord (see [WARFARE.md](WARFARE.md#accords)) folds one kingdom into the other when the partner accepts and `allowMergers` is on:
- Both kingdoms need a reigning King, the King giving up its crown must be loaded (when proposing and accepting), and the merged citizen count must fit the server's per-King limit.
- Prisoners held by the absorbed kingdom's citizens are freed.
- The absorbed King becomes an ordinary citizen of the other kingdom. Its citizens follow. Templates move too; a template whose name is taken is renamed `<absorbed id>_<name>`.
- The absorbed claim, plus any area it had annexed, becomes annexed territory of the absorber (at most 8 areas are kept).
- The absorbed kingdom collapses, so its slot never spawns a new King. It can only be re-founded if it still has citizens, which after a merger it never does.

### Re-founding

With `refoundCollapsed` on, a collapsed kingdom that still has citizens starts a new realm in the same slot. It gets a fresh government, memory, identity and history, with no templates, wars, tasks or contracts. An ordinary interregnum (the configured `mode`) then crowns one of the citizens. The new King claims the land where it stands. A kingdom collapses only when its King dies under the `collapse` death policy (or a merger absorbs it), so this is how a fallen civilisation's survivors found a new one.

### Limits

- Citizens do nothing during an interregnum. A preferred successor that never loads holds the kingdom for up to `maxPendingTicks`.
- A task on the task board held by the citizen who is crowned stays claimed by the new King. Release it with a `tasks` order.
- Waiting for the preferred successor is not repeated down the line: after the timeout, the first loaded citizen is crowned.
- Not implemented: civil war, secession, rival claimants, elections, and splitting a kingdom. A rebel leadership challenge (below) is the only way a living King loses the throne.

## Law and civic life

The King writes its government; the mod only supplies the structure and enforces it with records, messages
and in-person item exchanges. Nothing here gives a King operator powers, commands, bans, kicks, teleports or
access to anyone's inventory. Every disruptive mechanic is behind a `rules/governance.json` switch (see
[CONFIGURATION.md](CONFIGURATION.md)), and players and the King can read everything below in game
(`@king government`, `@king standing`, the King's `civic affairs` observation).

### Polity

`government.polity` holds optional structure: `form`, `ideology`, `religion`, `customs` (text);
`citizenRights` and `playerRights` (up to 8 statements each, shown only; the mod does not enforce them);
`membershipRules` (`maxOffenses`, `refuseWanted`, `feeItem` + `feeCount`, checked by `join` and `apply`);
`taxItem` (the member tax item, bread by default); `ownership` of registered storage (`public`, `crown`, or
`department:<id>`); `authority` granting offices the powers `arrest`, `command` and `diplomacy`; a `curfew`
window in clock hours; and `lawExpiry` (law → days until it lapses). The prison is set with
`civics.prison` and must lie wholly inside the claim, in the King's home dimension.

Ownership: `haul` refuses to take from a department's storage unless the citizen is a member or officer of
that department (the King may always). Players opening `public` storage never trigger container laws.

### Structured laws

Each enforcement rule names an event and a response and may add: `zone` + `zoneRadius` (jurisdiction: only
within that named place, otherwise the whole claim), `exceptions` (`members`, `invited`, `allies`,
`peaceful`, `officeholders`), `warnings` (the first offenses against this law only warn), `repeatAfter` +
`repeatResponse` (added from that offense on), `also` (up to 3 more responses), `authority` (an office, named
in the message), `severity`, and the parameters of its responses. Every change of law text is a revision
(number, day, last 4 wordings); repealed and lapsed laws keep their record.

Events: `entry`, `exit`, `trespass` (entry by a non-member, non-invited player), `block_break`,
`block_place` (using a block item on a block), `container_open`, `item_taken` (items missing from a container
when the player closes it), `harm`, `harm_king`, `harm_citizen`, `armed`, `sprint`, `blocking`, `carrying`
and `wearing` (an `item`), `zone_entry` (a `zone`), `curfew`, `unauthorized_trade` (a villager or wandering
trader trade screen open in the claim), `exile_violation`, `escape` (leaving the prison while detained) and
`tax_arrears`.

Responses: `warn`, `report`, `hostile` (stance only, needs `allowPlayerHostility`), `fine`, `wanted`,
`restitution` (items owed back to the King), `exile` (entering is then an `exile_violation`), `detain`
(a sentence to serve in the prison), `trial` (opens a case for the King's verdict).

### Arrest, prison, trial

Arrest targets only players who are wanted, exiled or awaiting trial, inside the claim, in survival. A
citizen running `arrest` walks up to them; an officer with the arrest power uses `@king arrest <name>` within 8
blocks. The arrest is a record and a summons: it opens a trial and asks the player to walk into the prison and
say `@king surrender`, or to follow a citizen running `escort_prisoner`. Only then are they held, until the verdict
(at most one day before the King must decide, after which the hold lapses). The King's verdict
(`civics.verdicts`) is innocent, or guilty with any of detention (≤ 7 days), fine, exile (≤ 30 days) and
restitution; a sentence part the server disabled (see `disabledResponses`, `playerDetention`) rejects the decision
with the reason. Detention is served in the prison; walking out is an `escape` event. With `playerDetention:
effects`, a detained player outside the prison but inside the claim is slowed briefly. Citizens can be judged
directly: a detained citizen stops working and walks to the prison.

Pardons (`justice.pardon`) lift wanted status, fines, restitution, exile, arrest and detention. Unpaid fines
lapse after `fineExpiryDays` if set.

### Theft and retaliation

A theft from a kingdom's containers names the thief only when a citizen or the King saw it (16 blocks, line of
sight); then the player's record, the kingdom's laws and the place they were seen are updated. An unseen theft is
journaled as `items_missing` with the players who were near. Citizens' state machines can react without a model
call through the `theft` condition (`minutes`, `seen=true`).

Kings may answer with ordinary justice (warnings, fines, wanted status, arrest, bounties) or with four optional
retaliation actions, each switchable in `rules/retaliation.json`:

- `hunt_player player=Name`: close in on a player a citizen can see, or walk to where the kingdom's people last saw
  them in the past ten minutes (within 64 blocks). There is no tracking beyond that.
- `harm_pet player=Name`: strike a tamed animal that player owns until it dies.
- `entomb player=Name item=<block>`: wall in a player standing within 6 blocks, using the citizen's own blocks.
- `seize_from_container player=Name x,y,z`: take goods from a container at a known position.

Harm_pet, entomb and seize count toward `maxPerPlayerPerDay` (1 by default). Nothing is done to offline or
just-respawned players, and player hostility settings, protected areas, other claims and creative or spectator
mode always win. Which response, if any, is entirely the King's decision.

### Bounties, citizenship, offices

- **Bounties** (`civics.bounties`, at most 8, up to 64 items, up to 30 days) target players with a criminal
  record. A bounty is earned when another player kills the target, and paid from the King's own inventory
  with `@king claim bounty`. Needs `allowBounties` and `allowPlayerHostility`.
- **Citizenship**: `@king apply` queues an application (16 at most) the King answers with
  `civics.applications`. Accepted applicants who owe a fee are invited and pay it with `join`. Membership
  follows a renamed player once they have joined or been accepted since this version. Revoke with
  `membership: none` or `denied`.
- **Appointments** (`civics.appointments`): a citizen holds an office at once; a player is offered it and
  must `accept office`. Holders gain only the powers the polity attaches to that office.

### Loyalty, factions, rebellion, challenges

Each citizen's loyalty (0–100, starting at 60) moves once per day from what the kingdom can observe: unpaid
upkeep and homelessness lower it, detention lowers it, holding an office raises it, and a contented citizen
gains a little. Members of a King-defined faction (`civics.factions`) drift with their leader's mood.
With `allowRebellion`, when enough citizens fall below `rebellionLoyalty` they strike (stop running their
behaviour) until their conditions improve. With `allowLeadershipChallenge`, a majority rebellion lasting
`challengeAfterDays` crowns its leading rebel (faction leaders first) in place of the King; the deposed King
lives on as a citizen, both entities must be loaded, and the new ruler starts with empty memory and objective.

### Limits

- `block_place` fires when a block item is used on a block, whether or not vanilla then places it.
- A zoned law judges `block_break`, `harm`, `entry` and `exit` by where the player stands, and block placement,
  containers and taken items by the block's position.
- `item_taken` is limited to one law event per player and kingdom every five seconds, like other repeated events.
- `item_taken` compares the container when the menu closes; if two players use it at once, the closing
  player is credited with everything missing. Hoppers or citizens emptying it meanwhile also count.
- Exile is enforced as a law event on entry; nobody is escorted out.
- There is no citizen tax; citizens already consume upkeep. Rights statements are declarations only.
- Envoys deliver text into the other King's inbox like any diplomacy; it is untrusted data.
- Bounties are earned only by kills, not arrests.
- Elections and contests use fixed, deterministic rules (above). Citizens do not deliberate, and claimants do not fight for the crown inside one kingdom; a civil war is a split into two kingdoms.
- Secession, civil war and refounding need administrator-reserved King slots (except refounding) and keep the slot's own provider settings. Unloaded citizens who move keep their old entity tags until they load; names follow the new kingdom automatically.
- Successor models rotate through the administrator's list; the dying King cannot pick one.
