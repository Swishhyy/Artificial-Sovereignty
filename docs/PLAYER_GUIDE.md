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

## Chat commands near the King

Type these in chat as `@<king id> <command>`. You must stand within 4 blocks of the King villager, in the
same dimension, and not be in spectator mode.

| Command | Effect |
|---|---|
| `trade <offer>` | Takes the offer's price from you and gives you its goods, as the offer lists. The King must not be hostile to you. |
| `deliver <contract>` | Gives the King everything the contract asks for and gives you its whole reward. The King must not be hostile to you. |
| `donate <item> <count>` | Gives the King exactly that many of the item, for example `@king_1 donate oak_log 32`. At most 2304 at a time. |
| `donate` | Gives the King the whole stack in your main hand (an older command, still supported). |

The existing `join`, `leave`, `laws`, `status`, `offers` and `pay fine` commands are unchanged. `join` also checks the King's
membership rules and takes any membership fee in person; where joining needs an invitation it records an application.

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

### Contracts

A King may post contracts: "bring these items, receive this reward". The reward is not set aside. It
comes out of the King's own inventory when you deliver, so a contract cannot be completed while the King
lacks the reward; check `/kingdom info` first. A contract can have an expiry day (it closes when that day
begins) and a completion limit; after the last allowed completion it closes. Each completion is reported
to the King and recorded in the kingdom's record of you (as a trade). Donations are recorded as
donations. What a King makes of those records is up to the King.

## Server settings: `config/artificial-sovereignty/players.json`

Created with defaults on first start and re-read by `/sovereignty reload`.

```json
{ "allowTrading": true, "allowContracts": true, "allowDonations": true, "maxContracts": 8 }
```

- `allowTrading`: `@king trade`. When off, players are told it is disabled.
- `allowContracts`: `@king deliver`. When off, a King decision that includes a `contracts` field is rejected, and the King is told why.
- `allowDonations`: both `donate` forms.
- `maxContracts` (0-32): the most open contracts one kingdom may have. A King may still replace a contract it already has.

A switch missing from the file counts as `true`. An invalid file stops startup or reload, so fix it or
delete it to get the defaults back.

## For Kings: the `contracts` decision field

```json
"contracts": {
  "post": [{"id": "wool_1", "description": "Wool for beds", "deliver": {"white_wool": 16},
            "reward": {"bread": 8}, "expiresDay": 40, "maxCompletions": 3}],
  "withdraw": ["old_id"]
}
```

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
- Delivering, donating and trading have not been tested in a game yet. Only the validation, the
  bookkeeping and the save format have unit tests.
