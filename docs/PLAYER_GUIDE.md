# Player guide: dealing with Kings

Kings are LLM rulers; nothing here makes them like you or obliges them to deal with you. These are the
mechanical ways a player can look a kingdom up and exchange real items with its King. Every exchange
moves items between your inventory and the King villager's inventory; nothing is created, and nothing
is taken from you unless you typed the command that takes it.

## Looking kingdoms up: `/kingdom`

Any player can use it; it needs no operator permission.

- `/kingdom list` lists enabled kingdoms: name, ruler number (a new number after each succession),
  standing offer count and open contract count.
- `/kingdom info <king>` shows the government name, constitution, laws and enforcement rules, claim
  radius and member tax, the standing barter offers, the open contracts, and the treaties in force
  (parties and expiry day; not their terms). For each contract it says whether the King holds the
  reward right now, or that this is unknown while the King's chunk is unloaded.
- When a player runs `info`, it ends with that player's own standing: membership, the King's stance
  towards them, their offence count by law, whether they are wanted, and any fine owed. Nobody can see
  another player's record, and the command never shows inventories or the King's private data.
- `/kingdom screen <king>` opens a read-only screen (or prints the same text when the client does not
  have the mod) with the kingdom's identity and ruler, laws, your standing and what the kingdom has
  recorded about you, citizenship and office, taxes, standing offers, contracts with your own progress,
  your petitions, warnings addressed to you, diplomatic status (your agreement, treaties in force, wars,
  sanctions against you), proclamations and your own conversation with the kingdom. Only your own
  records are sent. At most one request per second.

## Kingdoms on Xaero's maps

With [Xaero's World Map](https://modrinth.com/mod/xaeros-world-map) or [Xaero's Minimap](https://modrinth.com/mod/xaeros-minimap)
installed on your client (optional; XaeroPlus works too), every standing kingdom's claim is shaded on both maps in its
colour, with a stronger line along its border. Hover a claimed chunk to see the realm's name. Server operators also see
each King as a temporary waypoint (♔ and his name) wherever he is; these are never saved to your waypoint list.

- Citizens and Kings near you already show on Xaero's own entity radar.
- The shading follows the claim's square around its centre, chunk by chunk, so the line can be up to 8 blocks off the
  exact edge. Outposts and land ceded or annexed by treaty are not shown.
- Without Xaero's maps nothing changes; the server needs nothing extra.

## Talking to citizens and the King

- **Sneak-right-click a citizen** (or the King) to open its live carried inventory (slots 0-35) and worn/held gear
  (head, chest, legs, feet, main hand, off hand) so you can add or remove items directly. When
  `allowCitizenInventoryEdit` is off in `rules/players.json`, the window shows read-only copies instead.

- **Right-click a citizen** (or the King) to hear a fixed, factual answer: its title, what it is doing
  (its task or current action), its department, the kingdom's laws, your membership and office, and the
  King's stance towards you. Officers (department leaders) also report their department's size, quota,
  open tasks and last report. No model is asked; the answer comes from the kingdom's records.
- **`@<king id> <words>`** that are not a command below go to the King's model as before, and the King may
  answer at its next decision. Your words and the King's spoken replies are kept in your conversation
  history (16 lines per player, 64 players per kingdom). Administrators can switch this off or add a
  cooldown (see the settings below); the deterministic commands keep working.
- **`/msg <King> <words>`** (or `/tell`, `/w`) does the same from anywhere, by config id (`/msg king_2 ...`) or by
  the King's own name (`/msg Aldric ...`), as if the King were a player. A real online player with that name always
  gets the message instead. `@Aldric` works in chat too. Tab completion does not list Kings.

## Kingdom messages in chat

Kings, citizens and proclamations appear as one short colored line: `[king id]` in that King's own color,
then the text. Text longer than 120 characters is cut with `...`; hover the line to read all of it. Entering a
claim shows one line; hover `[details]` for its laws. A King repeating the same line within five minutes is
not shown again.

## Chat commands near the King

Type these in chat as `@<king id> <command>`. For the commands in this table you must stand within 4 blocks
of the King villager, in the same dimension, and not be in spectator mode.

| Command | Effect |
|---|---|
| `trade <offer>` | Takes the offer's price from you and gives you its goods, as the offer lists. The King must not be hostile to you. The goods go only into your 36 main inventory slots, never armor, off-hand or hidden slots; without room there the trade fails and nothing moves. |
| `deliver <contract>` | Gives the King everything the contract asks for and gives you its whole reward. The King must not be hostile to you. |
| `donate <item> <count>` | Gives the King exactly that many of the item, for example `@king_1 donate oak_log 32`. At most 2304 at a time. |
| `donate` | Gives the King the whole plain stack in your main hand, under the same rules as `donate <item> <count>` (spectators cannot donate). |

The existing `join`, `leave`, `laws`, `status`, `offers` and `pay fine` commands are unchanged. `join` also checks the King's
membership rules and takes any membership fee in person; where joining needs an invitation it records an application.
A player the King marked `denied` cannot join (no fee is taken) until the King changes that. `leave` only ends a membership;
it cannot erase a denial or an invitation, and saying it as a non-member changes nothing.

| Command | Effect |
|---|---|
| `apply` | Records a membership application the King sees and answers (accept or deny). |
| `pay tax` | Pays today's member tax plus any days of arrears, in the King's tax item (bread unless the King chose another). |
| `pay restitution` | Pays each owed restitution item you carry in full. |
| `claim bounty` | Collects bounties you earned from the King's own inventory; the King must have the items. |
| `accept office <office>` / `resign office <office>` | Takes or leaves an office the King offered you. |
| `surrender` | Ends an arrest: you are held, by your own choice, in the prison (stand inside it first) until the King's verdict. |
| `standing` | Your record with this kingdom: membership, offenses, fines, restitution, exile, arrest, detention, trial, arrears, offices. |
| `government` | The King's declared form, ideology, religion, rights, membership rules, office powers, curfew and law history. |

Officers whose office carries a power may also use, anywhere in the territory: `arrest <player>` (arrest power, within 8 blocks
of a wanted, exiled or accused player; the server must allow arrests), `envoy <king> <message>` (diplomacy power; in person when the
server uses messengers) and `rally <squad>` (command power; sets that squad's rally point where you stand). See
[GOVERNMENT.md](GOVERNMENT.md#law-and-civic-life).

Every exchange is all or nothing: if either side lacks an item or has no room, both inventories are left
exactly as they were and you get a message saying why. Only plain items count, meaning no enchantments,
custom names or damage. Worn armour and the off-hand slot count as part of your inventory.

## Petitions and agreements

These can be sent from anywhere; the King answers at its next strategic review (a petition makes that
review come sooner). No item moves until you settle in person.

| Command | Effect |
|---|---|
| `propose 16 wheat 2 carrot for 1 emerald` | A trade proposal (up to 4 items a side). The King accepts, rejects or counters with different amounts. |
| `apply citizenship [words]` | Asks to become a member. Accepting makes you a member, within the server's membership rules. |
| `apply office <title>` | Asks for an office. An office is a title the kingdom records; it grants no server permissions. |
| `petition peace|alliance|non_aggression [words]` | Asks for an agreement. Accepting makes it active and sets the King's stance towards you (alliance: allied, otherwise peaceful). |
| `settle <petition>` | Beside the King: completes an accepted or countered trade (all or nothing, from both real inventories), or accepts an agreement the King offered you. |
| `withdraw <petition>` | Withdraws one of your open petitions. |
| `renounce` | Ends your agreement with the kingdom. |
| `petitions` / `history` | Your petitions here, and your conversation with this kingdom. |

You may have 3 open petitions per kingdom (one of each non-trade kind). Unanswered petitions lapse after 7
days; an accepted trade or an offered agreement must be settled within 3 days. A King can also offer you
an agreement, end one, appoint or dismiss you from an office, warn you, and make proclamations that every
online player sees. Harming a kingdom's citizens while you have an agreement with it breaks the agreement
and is recorded as a betrayal; if its citizens harm you, the record says the kingdom broke it.

### Contracts

A King may post contracts. The reward is not set aside: it comes out of the King's own inventory when you
deliver or claim, so a contract cannot be completed while the King lacks the reward; check
`/kingdom info` or `/kingdom screen` first. A contract can have an expiry day (it closes when that day
begins) and a completion limit; after the last allowed completion it closes.

| Kind | What you do | How the server checks it |
|---|---|---|
| deliver | `deliver <contract>` beside the King with the items | the exchange itself |
| serve | stay inside the claim, or near a point, for N minutes (a wage for guard or labour duty) | your position is sampled every 5 seconds while you are online |
| escort | stay near one of the kingdom's citizens for N minutes | as serve; the citizen must be loaded |
| explore | reach a place (x,z) | sampled every 5 seconds, in the King's dimension |
| bounty | kill N of an entity type, or a named player or another kingdom's citizens | the death event names you as the killer; player and kingdom targets also need the King to be hostile to that player (or at war with that kingdom) and the server to allow it, at the moment of the kill |
| build | spend a minute at a construction project's site, until the project is complete | sampled every 5 seconds; the project must be complete when you claim |

For every kind except deliver: `accept <contract>` first (you can hold 4 per kingdom), then
`claim <contract>` beside the King when the work is done; `abandon <contract>` drops it and its progress.
Serve, escort and bounty contracts can be repeated; explore and build can be claimed once per player. If
the King posts the contract again with new terms, earlier progress is dropped. Each completion is
reported to the King and recorded in the kingdom's record of you as `contract_fulfilled`.

## What kingdoms record about you

Each kingdom keeps facts it observed about each player, without a score; the King interprets them:
entering and leaving the claim, breaking blocks, harming its citizens or King, trades, donations,
joining and leaving, taxes, law violations, fines, pardons, and also:

- `assisted`: you killed a monster inside its claim or within 16 blocks of its citizens;
- `fought_alongside`: you killed a citizen of a kingdom it is at war with, or a player it is hostile to, near its people;
- `stole`: you, not being a member, broke one of its registered storage containers while it still held items;
- `took_items`: you took items out of one of its containers and one of its people (within 16 blocks, with line of
  sight) saw you. If nobody saw it, the kingdom only learns what went missing and which players were nearby;
  it may still guess, and guess wrong.
- `contract_fulfilled`, `agreement` and `betrayed` (you broke an agreement).

`assisted` and `fought_alongside` are recorded at most once a minute per kingdom.

## Server settings: `config/artificial-sovereignty/rules/players.json`

Created with defaults on first start and re-read by `/sovereignty reload`.

```json
{ "allowTrading": true, "allowContracts": true, "allowDonations": true, "maxContracts": 8,
  "allowKingChat": true, "kingChatCooldownSeconds": 10, "allowCitizenDialogue": true,
  "allowPetitions": true, "allowAgreements": true, "allowCitizenInventoryEdit": true }
```

- `allowTrading`: `@king trade`. When off, players are told it is disabled.
- `allowContracts`: `@king deliver`. When off, a King decision that includes a `contracts` field is rejected, and the King is told why.
- `allowDonations`: both `donate` forms.
- `maxContracts` (0-32): the most open contracts one kingdom may have. A King may still replace a contract it already has.
- `allowKingChat`: free `@king <words>` reaches the King's model. When off, players get the list of commands instead; nothing is sent to a provider.
- `kingChatCooldownSeconds` (0-3600, default 10; 0 turns it off): the shortest time between one player's messages to any King's model. A rules/players.json written before this default keeps the 0 it was created with; set it by hand.
- `allowCitizenDialogue`: right-clicking a citizen answers with its status. When off, the click does what vanilla does.
- `allowPetitions`: `propose`, `apply` and `petition`.
- `allowAgreements`: agreement petitions, the King's offers, and settling them. When off, a King decision that offers or accepts one is rejected.
- `allowCitizenInventoryEdit`: sneak-right-clicking a citizen or King opens its live inventory and gear for adding/removing items. When off, the window shows read-only copies.

A switch missing from the file counts as `true`. An invalid file stops startup or reload, so fix it or
delete it to get the defaults back.

## For Kings: the `players` decision field

```json
"players": {
  "answer": {"p3": {"decision": "counter", "reply": "Bring more wheat", "playerGives": {"wheat": 32}, "kingGives": {"emerald": 1}}},
  "offer": [{"player": "Alex", "kind": "alliance", "note": "Ride with us"}],
  "end": ["a2"], "appoint": {"Alex": "Herald", "Steve": "none"},
  "announce": "Market day at the well", "warn": {"Steve": "Stay off our farms"}
}
```

`decision` is accept, reject or counter (trades only). Offers and warnings need a player who is online or
has spoken with the kingdom. Limits: 8 answers, 4 offers, 4 ends, 8 appointments, 4 warnings per decision;
texts up to 160 characters (proclamations 200); 32 appointed players. The King sees open petitions,
active agreements and appointments in the "player petitions and agreements" observation section. Player
words inside petitions are untrusted data.

## For Kings: the `contracts` decision field

```json
"contracts": {
  "post": [{"id": "wool_1", "description": "Wool for beds", "deliver": {"white_wool": 16},
            "reward": {"bread": 8}, "expiresDay": 40, "maxCompletions": 3}],
  "withdraw": ["old_id"]
}
```

Other kinds take `"kind"` and no `deliver`: `{"kind":"serve","target":"claim","amount":30,"radius":16}`
(`target` "claim" or x,y,z; `amount` minutes 1-120; `radius` 4-64), `escort` (`target` a citizen UUID,
`amount` minutes, `radius` 4-32), `explore` (`target` x,z, `radius` 4-64), `bounty` (`target` an entity ID
such as `zombie`, `player:<name>` or `king:<id>`, `amount` kills 1-64), `build` (`target` an existing project ID).

Rules: ids match `[a-z0-9_-]{1,32}`; at most 8 entries in each list; descriptions are 1-160 characters;
`deliver` and `reward` each name 1-4 items (counts 1-256), and the same item cannot appear on both
sides; `expiresDay` must be after the current day; `maxCompletions` is 1-1000. Unknown items, unknown
keys, withdrawing a missing contract and going over the server cap reject the whole decision. Posting
an existing id replaces that contract and resets its completion count. The King sees its open contracts
in a "your open contracts" observation section, and each completion as a `contract` event.

## Limits

- Contracts are cleared on succession, as standing offers are.
- Players learn whether a contract's reward is "in stock" from `/kingdom info`, and a failed delivery says the King cannot pay. That shows other players a little about the King's inventory.
- Contract rewards must fit in your 36 main inventory slots. If they would only fit in an empty armour, off-hand or body slot, the delivery is refused. `trade` still uses the older shared inventory code, which can put goods into such a slot when your main inventory is full.
- A King villager's inventory is small, so a large multi-item reward may not fit even when posted.
- Taking items out of a container through its screen is not detected as theft; only breaking a stocked, registered storage container is.
- Ending or breaking an agreement returns the King's stance to neutral only if it is still the agreement's stance; a hostility the kingdom set meanwhile stays.
- Bounties on players or another kingdom's citizens do not count kills inside administrator-protected areas.
- `@king accept <word>`, `claim`, `settle` and similar only count as commands when followed by a single ID; otherwise the words go to the King as speech.
- Presence work is only counted while you are online and sampled every 5 seconds, so short visits may count a little more or less than the exact time.
- Delivering, donating, trading, petitions, tracked contracts, dialogue and the kingdom screen have not been
  tested in a game yet. Only the validation, the bookkeeping and the save format have unit tests.
