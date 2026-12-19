# Civilization identity and appearance

A King may give its kingdom a name and colors. They are cosmetic and for record-keeping: they change name tags and clothing, never rules, claims or diplomacy.

## The `identity` decision field

```json
{"identity":{"name":"Ashen Vale","colors":{"primary":"#aa3311","secondary":"#ffd700"},
  "emblem":"oak and anvil","settlementNames":{"home":"Old Hearth"},"citizenNaming":"trade, then birthplace"}}
```

- Each decision replaces the whole identity. `name` (1-48 characters) and both `colors` (`#RRGGBB`) are required.
- `emblem` (up to 32 characters), `citizenNaming` (up to 120) and `settlementNames` (up to 16 entries, keys `[a-z0-9_-]{1,32}`, names up to 48) are optional. They are stored and shown back to the King in the `your identity` section of its observation (up to 1200 characters). Nothing else interprets them: `citizenNaming` is a note to itself, and settlement keys need not match a named place.
- Text may not contain control characters, Unicode format characters or `§`, which would add formatting to name tags. Unknown keys reject the whole decision.
- Restating the current identity changes nothing and adds no history entry.
- Saved as `identity` on the kingdom in `artificial-sovereignty.json`. Older saves load without it, and the kingdom keeps the previous look.

## Name tags

Managed villagers keep the `AS ` prefix that the server and older clients recognise them by:

- King: `AS King <identity name or king id> #<generation>`
- Citizen: `AS <title> [<identity name or king id>] <first 8 UUID characters>`

Every 40 ticks the server corrects the name of each loaded managed villager to this form, so a new identity or title shows within about two seconds. This also replaces any name a player puts on a managed villager with a name tag. Unloaded villagers are renamed when they next load. Kingdoms without an identity are normalised too: Kings gain the `#<generation>` suffix and fresh recruits change from `AS Citizen <king id> <uuid>` to the bracketed form.

## Appearance data sent to clients

The server sends `artificial-sovereignty:appearance` (entity UUID, king id of up to 40 characters, role, primary and secondary colors; under 70 bytes) only to players who track that villager:

- when a player starts tracking a managed villager, which covers joining and walking into range;
- to everyone tracking it when its role, kingdom or colors change (checked every 40 ticks);
- with role `NONE` when a loaded villager stops being managed.

Roles are chosen on the server: the King is `ROYAL`; the default title `Citizen` is `COMMONER`; a title containing a military word (soldier, guard, warrior, knight, squad, archer, militia, sentry, sentinel, legion, spear, sword, marshal, army) is `SOLDIER`; any other title is `OFFICER`. The client then draws any commoner or officer holding a sword, spear, bow, crossbow, trident or mace as a soldier. Axes do not count, because woodcutters carry them.

Payloads contain nothing private. Kingdom colors are visible to everyone anyway, on clothing.

## Procedural skins (client)

Skins are original procedural pixel art on the vanilla villager UV layout:

- Every citizen gets a stable complexion, hair and cloth color from its UUID. Clothing is pulled 65% toward the kingdom's primary color, with trim in the secondary color.
- Officers add a collar and a diagonal sash in the secondary color.
- Soldiers wear a steel helmet, a tabard in the primary color edged with the secondary, and a leather belt.
- Kings use the bundled `king.png` with a crown band painted at runtime in the primary color, with a gem in the secondary color (gold if the two match). The asset file is not modified. A King without an identity uses `king.png` unchanged.
- Until appearance data arrives, the client falls back to the name prefix and draws uncolored skins.

Generated textures are cached per skin (citizen, role, colors). The cache holds at most 256 textures, evicts and releases the least recently used one, and is cleared on disconnect and on resource reload. Appearance data from the server is kept for up to 1024 villagers, least recently used first out.

## Limits

- Client rendering, the crown's position on the model and the soldier and officer details have not been checked in game. Only the Minecraft-free parts (validation, role and color selection, cache bounds, name format, save round-trip) have automated tests.
- The crown is painted on the top rows of both the head and the hat layer. If a resource pack's `king.png` puts other art there, the crown covers it.
- During a resource reload, a generated texture released while the texture manager is mid-reload may leak its GPU memory until the client exits. This is not checked.
- Nothing stops two Kings from choosing the same name or colors, or a name that looks like another King's id.
- The weapon check uses the held item the client sees. A soldier who puts its weapon away is drawn by its title alone.
