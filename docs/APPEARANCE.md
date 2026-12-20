# Civilization identity and appearance

A King may give its kingdom a name and colors. They are cosmetic and for record-keeping: they change name tags and clothing, never rules, claims or diplomacy.

## The `identity` decision field

```json
{"identity":{"name":"Ashen Vale","colors":{"primary":"#aa3311","secondary":"#ffd700"},
  "emblem":"oak and anvil","settlementNames":{"home":"Old Hearth"},"citizenNaming":"trade, then birthplace"}}
```

- Each decision replaces the whole identity. `name` (1-48 characters) and both `colors` (`#RRGGBB`) are required.
- `emblem` (up to 32 characters), `citizenNaming` (up to 120), `settlementNames` (up to 16 entries, keys `[a-z0-9_-]{1,32}`, names up to 48), `banner`, `districts` and `customs` are optional.
- `customs`: up to 6 short texts (100 characters each) describing traditions or traits of the ruler and people, in the King's own words. They have no mechanics; they are shown to the King, in the admin panel's government row and on players' `/kingdom screen` (with the banner design). All are shown back to the King in the `your identity` section of its observation (up to 1200 characters). `emblem` and `citizenNaming` are notes to itself.
- `settlementNames` keys are matched against the kingdom's named places (the `places` field). A player inside the claim within 48 blocks of a named place with a settlement name sees it (see [Territory names](#territory-names)).
- `districts`: up to 8 entries, keys `[a-z0-9_-]{1,32}`, each `{"name":"Market Ward","x":100,"z":-50,"radius":20}` (radius 4-128, a square around x,z in the kingdom's home dimension).
- `banner`: `{"base":"white","layers":[{"pattern":"stripe_center","color":"red"}]}`. `base` and `color` are the 16 vanilla dye names; `pattern` is a vanilla loom pattern name (`stripe_center`, `border`, `cross`, `creeper`, `flower`, `globe`, ...); at most 6 layers, as in a loom. The design is only a record: real banners are made with `loom_banner` and raised with `place_banner`.
- Until the King designs its own banner, the kingdom's banner is drawn from its colours: the primary colour's nearest dye as the base, with a border and a diamond in the secondary colour. A King spawns with 16 of these (see `kingdom_banner` in [CONFIGURATION.md](CONFIGURATION.md)) and can set them up with `place_banner`, for example along its border; they still count as the kingdom's banners after it designs its own.
- Text may not contain control characters, Unicode format characters or `§`, which would add formatting to name tags. Unknown keys reject the whole decision.
- Restating the current identity changes nothing and adds no history entry.
- Saved as `identity` on the kingdom in `artificial-sovereignty.json`. Older saves load without it (or without `customs`), and the kingdom keeps the previous look.
- Succession: the identity belongs to the kingdom, so name, colors, banner and customs stay when a sovereign dies, is succeeded or is overthrown. The new King may restate or replace them.

## Personal names (`citizenNames`)

```json
{"citizenNames":{"<citizen UUID>":"Aldric","king":"Edmund","<other UUID>":""}}
```

Every King and citizen has a personal name. Until the King chooses one, it is a default derived from the villager's UUID (two or three syllables such as `Corelwyn`, about 4,600 combinations), so it is stable across saves, reloads and restarts without being stored, and readable rather than unique: two citizens can share a default name. The King names a citizen (up to 24 printable characters, at most 32 entries per decision) or itself with the key `king` (its own UUID works too); `""` returns to the default. Entries for UUIDs that are not the kingdom's citizens are skipped. Restating current names adds no history entry. Saved as `givenName` on the citizen (the King's on its behaviour record). The King sees its own and every citizen's name, marked `(default)` when not chosen, in the `citizen names` observation section.

Succession: a citizen who becomes King (heir or usurper) keeps its name; a deposed King keeps its name as a citizen. A newly spawned sovereign starts with its own default name, not its predecessor's.

## Name tags

Managed villagers keep the `AS ` prefix that the server and older clients recognise them by. Tags show names, not UUIDs:

- King: `AS King <personal name> [<identity name or king id>] #<generation>`
- Citizen: `AS <title> <personal name> [<identity name or king id>]`

Every 40 ticks the server corrects the name of each loaded managed villager to this form, so a new identity, title or name shows within about two seconds; tags from older versions (with a UUID fragment) are replaced the same way. This also replaces any name a player puts on a managed villager with a name tag. Unloaded villagers are renamed when they next load. The admin panel lists citizens by title and personal name and keeps the UUID as a separate field; its population row shows the King's name.

## Territory names

Every 40 ticks the server checks each online player. Inside a kingdom's claim it shows, above the hotbar, the kingdom's identity name (or king id), followed by the district the player stands in or else the nearest settlement (a named place with a settlement name within 48 blocks in the same dimension), e.g. `Ashen Vale - Market Ward`. The message is sent only when the label changes, so walking around one district shows it once. Leaving the claim shows nothing.

## Banners

| Action | Arguments / effect |
|---|---|
| loom_banner | At a real loom (x,y,z within 16 blocks, or the nearest loaded loom within `radius` 1-8, default 6). With `pattern` and `color` it adds that layer to the first carried banner with fewer than 6 layers. Without them it adds the next layer of the kingdom's identity banner to a carried banner of the design's base color that is plain or already woven part of the way (the most advanced one). One carried dye of the layer color is used up. Patterns outside vanilla's `#no_item_required` (in vanilla: creeper, skull, flower, mojang, globe, piglin, flow, guster, bricks and curly_border) also need their banner pattern item carried, which is kept, as in vanilla. |
| place_banner | x,y,z or the remembered block, within 16 blocks. Places one carried banner through vanilla's player-less placement (the dispenser path), so its patterns go onto the placed block: standing on a floor below, else hung on an adjacent wall. With an identity banner it only uses a finished banner of that design unless `any=true`. Needs edit rights. |

Plain banners are crafted as usual (`craft`), dyes and pattern items come from gathering or trade. A loom does not need edit rights; it is only used, not changed.

## Appearance data sent to clients

The server sends `artificial-sovereignty:appearance` (entity UUID, king id of up to 40 characters, role, primary and secondary colors; under 70 bytes) only to players who track that villager:

- when a player starts tracking a managed villager, which covers joining and walking into range;
- to everyone tracking it when its role, kingdom or colors change (checked every 40 ticks);
- with role `NONE` when a loaded villager stops being managed.

Roles are chosen on the server: the King is `ROYAL`; the default title `Citizen` is `COMMONER`; a title containing a military word (soldier, guard, warrior, knight, squad, archer, militia, sentry, sentinel, legion, spear, sword, marshal, army) is `SOLDIER`; a title naming a trade (see outfits below) is `COMMONER` unless it also has an office word (chief, head, master, overseer, foreman, steward, minister, lord, lady, chancellor, director, supervisor, warden, elder); any other title is `OFFICER`.

A second payload, `artificial-sovereignty:appearance_detail` (entity UUID and outfit), goes out beside it on its own channel, so clients from before it still decode the original payload. The outfit is read from the title: `FARMER` (farm, harvest, shepherd, herd, gardener, planter, rancher, beekeeper), `SMITH` (smith, forge, armorer, smelter, metal), `MINER` (miner, mine, quarr, digger, delver, prospector), `WOODCUTTER` (wood, lumber, forester, logger, carpenter, sawyer), `FISHER` (fish, angler, sailor, boat), `BUILDER` (build, mason, architect, construct, engineer), `SCHOLAR` (scholar, scribe, librar, clerk, cleric, priest, healer, sage, enchant, alchemist), `MERCHANT` (merchant, trader, hauler, courier, porter, carrier, cook, baker), else `PLAIN`. It is cosmetic and never limits what a citizen may do. The client then draws any commoner or officer holding a sword, spear, bow, crossbow, trident or mace as a soldier. Axes do not count, because woodcutters carry them.

Payloads contain nothing private. Kingdom colors are visible to everyone anyway, on clothing.

## Procedural skins (client)

Skins are original procedural pixel art on the vanilla villager UV layout:

- Every citizen gets a stable complexion, hair and cloth color from its UUID. Clothing is pulled 65% toward the kingdom's primary color, with trim in the secondary color.
- Outfits (commoners and officers): farmers a straw hat and braces, smiths a leather apron, miners a cap with a lamp, woodcutters a checked shirt, fishers a blue cap, builders a dusty cap and tool belt, scholars a stole in the trim color, merchants a satchel and strap.
- Officers add a collar and a diagonal sash in the secondary color, and a gold insignia with a mark in the kingdom's primary color.
- Soldiers also wear a small insignia in the secondary color with a gold mark on the tabard.
- Worn armor (the helmet, chest, legs and feet equipment slots, which vanilla sends to every tracking client) is painted onto the skin in its material color: leather in its dye color, chainmail, iron, gold, diamond, netherite, copper and turtle shell in fixed colors. Other items in those slots, including modded armor, are not drawn. A King's helmet is not painted, so the crown stays visible. Held tools and weapons are drawn by vanilla's villager held-item layer.
- Soldiers wear a steel helmet, a tabard in the primary color edged with the secondary, and a leather belt.
- Kings use the bundled `king.png` with a crown band painted at runtime in the primary color, with a gem in the secondary color (gold if the two match). The asset file is not modified. A King without an identity uses `king.png` unchanged.
- Until appearance data arrives, the client falls back to the name prefix and draws uncolored skins.

Generated textures are cached per skin (citizen, role, colors, outfit, armor colors). The cache holds at most 256 textures, evicts and releases the least recently used one, and is cleared on disconnect and on resource reload. Appearance data from the server is kept for up to 1024 villagers, least recently used first out.

## Limits

- Client rendering, the crown's position on the model, the soldier and officer details, outfits, insignia and painted armor have not been checked in game.
- Armor is painted, not modelled: the villager model has no armor layer, so armor has no 3D shape and no enchantment glint. Each new armor combination generates another texture (still within the 256-texture cache).
- Territory names appear only inside a claim, which exists only in the kingdom's home dimension. Districts are not checked against the claim; a district outside it is never shown. Only the Minecraft-free parts (validation, role and color selection, cache bounds, name format, save round-trip) have automated tests.
- The crown is painted on the top rows of both the head and the hat layer. If a resource pack's `king.png` puts other art there, the crown covers it.
- During a resource reload, a generated texture released while the texture manager is mid-reload may leak its GPU memory until the client exits. This is not checked.
- Nothing stops two Kings from choosing the same name or colors, or a name that looks like another King's id.
- The weapon check uses the held item the client sees. A soldier who puts its weapon away is drawn by its title alone.
