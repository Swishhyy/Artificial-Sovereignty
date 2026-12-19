# Diplomacy between Kings

Kings decide their own foreign policy. The mod records what they declare, carries their messages under
the server's communication rules, and checks a small set of machine-readable treaty clauses. It never
tells a King whom to trust, and Kings may lie, refuse, break treaties or change their minds.

Treaties themselves (`treaties` decision field: propose, accept, reject, break, free-text terms, expiry)
and war declarations (`military` field) are described in [BEHAVIORS.md](BEHAVIORS.md#justice-reputation-and-treaties)
and [WARFARE.md](WARFARE.md). This page covers what was added on top of them.

## What a King knows about other kingdoms

A King's observation lists only the kingdoms it legitimately knows of ("other kingdoms you know of"):

- kingdoms it met in person, received correspondence from, or whose ambassador or citizens it dealt with;
- kingdoms named in its relationships, at war with it, or party to one of its active treaties;
- kingdoms whose claim one of its explorers or scouts saw (geography `claim` features).

A location is given only when one of its own people saw the claim ("claim seen at x,z"); otherwise it
says "location unknown". Standing offers are listed only for known kingdoms. Before this change every
King saw every other kingdom's claim centre and offers; old saves keep their relationships, wars and
treaties, so existing contacts stay known.

Other kingdoms' populations, inventories, plans and strength are never shown except through scout reports.

## Reconnaissance

The `scout` primitive (optional `radius` 8-24, default 16) looks around the citizen running it. One look
feeds both the military intel list (see [WARFARE.md](WARFARE.md#primitives)) and, per foreign kingdom seen:

- how many of its citizens are in line of sight, and how many of them hold a weapon;
- where its King stands, if the King is in sight;
- inside that kingdom's claim only: containers and beds within 8 blocks (4 up or down) of the scout;
- how many players are in sight.

Reports are dated and replace the previous report on that kingdom (16 kingdoms at most). A separate
`reconnoiter` primitive existed in early wave-3 builds; it was merged into `scout`. The King sees
them in the "reconnaissance" observation section with their age. A report is what one citizen saw from
one spot at one moment, not a census.

## Meetings, messengers and ambassadors

- **Meetings.** When two Kings stand within 4 blocks of each other, both kingdoms record a meeting
  (once per pair per game day), note the contact, and get an early review. In `messenger` mode this is
  also when treaties and declarations can be exchanged.
- **Messengers.** Unchanged: `send_message king=<id>` and `move_to target=king:<id>`.
- **Ambassadors.** `"foreign":{"ambassadors":{"<king id>":"<citizen uuid>"}}` accredits one of the
  King's citizens (not the King) to another kingdom; `"none"` recalls it. At most 8. While an accredited
  ambassador that is still a citizen stands within 4 blocks of the other King, correspondence, treaty
  answers and war declarations between the two kingdoms pass in `messenger` mode as if the Kings had met.
  Moving the ambassador there is up to the King's own behaviour templates.

## Typed treaty terms

A King can attach machine-readable clauses to a treaty **it proposes in the same decision**:

```json
"treaties": {"propose": [{"id": "t1", "with": "king_2", "terms": "King 2 sends bread for our protection"}]},
"foreign": {"terms": {"t1": {"type": "tribute", "payer": "king_2", "items": {"bread": 16}, "everyDays": 3,
                              "endsIf": ["tribute_missed"]}}}
```

The partner receives the clauses with the proposal. They bind nobody until the partner accepts the
treaty, except an ultimatum's deadline. The free text stays what the Kings meant; the clauses are only
what the server checks.

| type | extra keys | what the server checks |
|---|---|---|
| non_aggression, peace | — | an attack by one party's citizens on the other's citizens, or a war declaration between them, is a violation |
| defense, alliance | — | as above; also, when one party's citizens are attacked by a third kingdom, the other party is told |
| vassalage | payer, items, everyDays | as alliance, plus a recurring delivery |
| tribute | payer, items, everyDays | a recurring delivery from `payer` to the other party |
| trade | payer, items, everyDays, returnItems | `payer` delivers `items`, the other party delivers `returnItems`, each period |
| territory | maxRadius `{"<party>": 8-256}` | a party whose claim radius exceeds its cap is in violation |
| ultimatum | deadlineDay, onExpiry `war` or `none` | if the partner has not accepted by `deadlineDay`, the proposal ends; with `war`, the proposer declares war, but only if the server allows war between Kings at that moment |

`endsIf` (optional) lists `violation`, `tribute_missed` and/or `war`: when that event happens the treaty
ends as broken by the party responsible.

Violations and missed payments are written to both kingdoms' foreign-affairs records, delivered to both
Kings as correspondence and shown in the "foreign affairs" observation section. A lasting condition (a
war, an oversized claim) is reported once per treaty; attacks at most once per treaty, attacker and day.
Defence alerts reach the ally only when word could reach it: always outside `messenger` mode, and in
`messenger` mode only through an ambassador of either side standing beside the other King.

Limits: 4 typed treaties per decision; 32 kept per kingdom. Items are 1-4 item IDs with counts 1-256.
`everyDays` is 1-30. A deadline must fall before the proposal would lapse (7 days).

### Tribute

Payments are physical. A citizen of the paying kingdom runs `pay_tribute treaty=<proposer>:<id>` while
standing within 4 blocks of the recipient King with this period's items in its own inventory; the
items move into the King's inventory all at once or not at all. Periods count from the day the treaty
was accepted. A period that ends unpaid is recorded as missed once. Payments and misses are kept in the
proposer's records and shown to both Kings. Getting the items and walking there is up to the payer's
own behaviour templates (for example `haul`, `transfer_items`, `move_to target=king:<id>`).

## Stances and the events behind them

`government.relationships` takes `neutral`, `wary`, `peaceful`, `allied` or `hostile` per `king:<id>` or
`player:<name or uuid>`. `wary` has no mechanics beyond `neutral`; it lets a King record distrust without
hostility. Server settings still decide what a stance allows (for example `hostile` toward players needs
`allowPlayerHostility`, and war between Kings needs `allowKingWarfare`); protected areas, claims and treaties
are enforced as before. No stance is ever set or suggested by a score: Kings start neutral and change stance
only by decision (or through a law response or ultimatum they chose).

A stance may carry the King's reason: `"king:b":{"stance":"hostile","reason":"killed our farmer"}` (reason up
to 160 printable characters). Every change a decision makes is journaled as `stance` (`king:b neutral ->
hostile (killed our farmer)`) and kept in the last 12 "your stance changes" lines of the foreign-affairs
observation.

The facts a King can weigh, all recorded by the server rather than reported by a model:

- **Harm to its citizens or King by players**: the player's ledger entry (`harmed_citizen`, `harmed_king`)
  in the player-records section, plus a `damage` journal line. The responsible player is the damage source's
  causing entity, so arrows, tridents, thrown potions and TNT count against whoever shot, threw or lit
  them, and a tamed animal's attack counts against its owner. Harm with no attributable cause (lava, fire
  spread, falls, a hazard someone placed earlier) is recorded as an environmental hazard. Killing a
  citizen is attributed the same way.
- **Attacks between kingdoms**: the first attack each day between two kingdoms' people (citizens or King,
  including by projectile) is recorded for both, "citizens of b attacked ours near x,z" and "our citizens
  attacked citizens of a", in the "attacks between kingdoms" lines, and journaled for the victim as
  `foreign_attack`. Treaty partners still get their violation and defence-pact notices.
- **Thefts and gifts**: `stole` (a non-member breaking a stocked registered container), `took_items`,
  `donated`, `traded` and contract facts in the player ledger; plunder, razing and capture in war are recorded
  in both kingdoms' combat records and journals.
- **Broken promises**: `betrayed` for a player who broke an agreement, treaty violations and broken
  treaties in the violations lines, and missed deal deliveries as `breach`.

## Sanctions

`"foreign":{"sanction":["king:<id>","player:<name>"],"lift":[...]}` (at most 64 in force). This is
the kingdom's only embargo list: the former `economy.embargo` was merged into it, and old saves' embargo
entries are moved here on load. A sanction works in both directions for trade between Kings: neither
kingdom's citizens can use the `trade` primitive on the other's offers, and deals between them cannot be
proposed, accepted or delivered while either side sanctions the other. A
sanctioned player cannot `trade` (chat or kingdom desk), `deliver`, accept or claim contracts, or file petitions with that
kingdom, and sees the sanction on their kingdom screen. Sanctions are not hostility: they never permit
attacks.

## Testing status

Validation, the daily checks, tribute periods and the save format have unit tests
(`PlayersDiplomacyWave3Test`); reasoned stances, stance and incident histories, and the embargo migration
have unit tests in `IdentityDiplomacyWave3bTest` and `LogisticsEconomyWave3Test`. Damage attribution
(projectiles, pets, TNT), the incident record, meetings, ambassadors, the merged `scout`, tribute
hand-over, attack detection and the information boundary have only been compiled, not exercised in a
running game yet.

Known limits:

- Typed terms are looked up by treaty key. If a King re-proposes a treaty with the key of one that ended
  earlier the same day, the old clauses can still apply until the next daily check drops them.
- Attack detection covers citizens hurting citizens. Damage from arrows counts when the arrow's shooter is
  a citizen; damage from fire, lava or falling blocks a citizen caused does not.
- Meetings and defence alerts are deduplicated in memory, so a restart can repeat one notice that day.
- A King that names another King in its relationships (`king:<id>`) counts as knowing that kingdom, so a
  guessed ID reveals that kingdom's standing offers (not its location).
- Tribute is not turned into tasks automatically: the paying King must write a behaviour that gathers
  the items and runs `pay_tribute`; due and missed payments are shown in its observation.
