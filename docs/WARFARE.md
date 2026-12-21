# Military and warfare

Kings decide whether, when and against whom to fight. The mod supplies bounded physical combat primitives, squads and formal war records. It does not supply prescribed armies, ranks or strategy. All combat uses real held items, real arrows and vanilla damage.

## Who may be attacked

Every target is checked against the attacking kingdom's permission (`mayAttack`) when it is chosen and again on every blow or shot:

- **Monsters**: always permitted.
- **Players**: only with `allowPlayerHostility` on, a `hostile` stance toward that player, not in creative or spectator mode, and outside administrator protected areas.
- **Kings and citizens of other kingdoms**: only with `allowKingWarfare` on, a `hostile` stance toward that King (`king:<id>`), and outside protected areas.
- **Never permitted**: your own kingdom, and neutral, wary, peaceful or allied Kings' people.
- Wandering villagers who belong to no kingdom and passive animals are never targets.

Targets are only chosen from loaded entities the citizen can see (line of sight) within 24 blocks. Nobody is tracked across the world. The older `move_to target=hostile:Name` keeps its existing 64-block pursuit rule.

## Self-defence

Every hostile mob treats citizens and Kings the way it treats players: zombies, skeletons, creepers, spiders (at
night, as with players), illagers, slimes and the rest target them. Mobs that are neutral to players (endermen,
zombified piglins, piglins) stay neutral.

Every member fights back at a mob that hurt it in the last 5 seconds, ahead of its job, and returns to the job when the
mob dies or gets more than 16 blocks away. Members also attack any hostile mob they see within 8 blocks, except
creepers, which explode when struck. The King's `defend` field (`{"defend":["wolf"]}`, `[]` clears) adds other mob
types to attack on sight. Players are never included: they follow the King's relationships and the server's hostility
settings.

## Primitives

| Primitive | Behaviour |
|---|---|
| `attack` | Approaches the nearest permitted target it can see (optional `name`) and lands one melee blow. Succeeds when a blow lands. Stays RUNNING while approaching or waiting for the cooldown. |
| `shoot` | Needs a bow or crossbow in the main hand and at least one arrow in inventory (any arrow type). Draws for 20 ticks (crossbow charge: 25), then spawns a real arrow projectile at the nearest visible permitted target within `range` (4–24, default 16). |
| `guard` | One watch of at least `watch` steps (10–120, default 60) at `x,y,z`. Engages permitted hostiles within `radius` (4–24, default 12) of the post and walks back afterwards. Succeeds only once the watch is over, nobody is in reach and the guard is back at its post. The post must be within 48 blocks. Without `x,y,z`, the post is where it stands, and a looped guard keeps the previous watch's post. Give `x,y,z` for a fixed post. |
| `patrol` | One lap of `route=x,z;x,z;...` or `places=a,b,...` (named places; 2–16 waypoints, every leg including the closing one at most 64 blocks). Engages permitted hostiles within `radius` (4–16, default 8). Succeeds after the lap. |
| `rally` | Walks to the citizen's squad rally point (same dimension, within 48 blocks). |
| `follow_leader` | Takes the citizen's slot of the squad formation behind the squad leader. Without a formation it stands `distance` (2–8, default 3) straight behind the leader's facing. A squad leader whose squad is in a platoon lines up behind the platoon officer. Succeeds once in place. Fails if the one to follow is not loaded in the same dimension within 24 blocks. |
| `hold_formation` | Needs `x,y,z`. Every squad member, the leader included, holds its slot of the squad formation around the point (a circle of spacing 2 if the squad has none), facing `facing` (north/south/east/west, default north). Engages permitted hostiles within `radius` (4–24, default 8) of the point and succeeds after `watch` steps (10–120, default 60), like `guard`. |
| `escort` | See [BEHAVIORS.md](BEHAVIORS.md): `target=king`, `citizen:<uuid>` or `player:<name>`; stays within `distance` and engages permitted hostiles within `radius` of the escorted one. |
| `scout` | Counts what the scout can see from where it stands (line of sight, `radius` 8–24, default 16): people of each other kingdom and how many of them hold a weapon, a foreign King in sight, non-spectator players, monsters and, inside a foreign claim, containers and beds within 8 blocks. The summary goes to the King's intel list (newest 8); the same look updates the per-kingdom reconnaissance reports (see [DIPLOMACY.md](DIPLOMACY.md#reconnaissance)). |
| `request_reinforcement` | Raises the kingdom's alert at the caller's position with the number of permitted hostiles it can see within `radius` (4–24, default 16). An alert lives 5 minutes (6000 ticks); each caller has one live alert, the kingdom keeps 6. |
| `answer_alert` | Walks to the newest live alert of the kingdom (same dimension, within 64 blocks, not the caller's own) and succeeds on arrival. Fails when there is none. |
| `equip_offhand` | See [CRAFTING.md](CRAFTING.md): moves a carried shield (or torch, totem) into the empty off hand; `unequip_offhand` stows it. A held shield is raised automatically while closing in and between blows. |
| `drink` | Drinks one carried potion (optionally one whose contents include `effect=<id>`, e.g. `healing`) after two steps. Vanilla effects apply and the glass bottle returns to inventory (or drops if full). |
| `throw_potion` | Throws one carried splash or lingering potion (optional `effect`) as a vanilla projectile, either at the nearest visible permitted enemy within `range` 5–10 (default 8, optional `name`) or with `target=self` at its own feet (beneficial potions only). Holds the throw when anyone it may not attack is within 5 blocks of the target. |
| `hand_over` | `to=<UUID>` (a citizen of the same kingdom or the King), `item`, `count` 1–64. Walks to them (within 48 blocks) and moves real stacks, components included, from its inventory into theirs. What does not fit stays with the giver. |
| `raze` | Needs `allowWarDestruction`. Breaks one block at `x,y,z` (or the remembered block) inside the claim of a King this kingdom declared war on, at survival speed with the held tool, and keeps the real drops. Never block entities (containers), unbreakable blocks, protected areas, or anything when `allowWorldEdits` is off. |
| `plunder` | Needs `allowWarPlunder`. Takes real items (`item`, or the first plain item; `count` 1–64, default 64) from a container at `x,y,z` inside such a claim into its own inventory, up to what fits. Same area rules as `raze`. |
| `besiege` | `x,y,z` inside the claim of a King this kingdom declared war on (not in a protected area). Holds that position like `guard` (`radius` 4–24, `watch` 10–120). Every step at the position keeps the siege alive. Standing within 8 blocks of the enemy claim's center with no enemy King or citizen in sight occupies the seat. Changes no blocks. |
| `capture` | Needs `allowCapture` (default on). Takes the nearest visible citizen (never a King) of a kingdom this kingdom declared war on prisoner. It strikes only while the target's health is above both 6 and the weapon's base damage plus 3, so the blows are meant not to kill. Once the target is that low it walks up and takes it. |

Templates test military state with `check_condition`: `condition=alert` succeeds while another citizen's reinforcement alert is live (optional `radius` 1–128 limits it to nearby alerts in this dimension). `condition=objective` succeeds when the citizen's squad has an objective (optional `place=` or `king=` must match).

`guard` and `patrol` end on success so they never run into the per-state attempt cap. To keep a post or route manned, transition `onSuccess` back to the same state. Use `check_condition` interrupts (for example `health_below`) to break off and `retreat` or `eat`.

### Melee details

- **Damage**: the held item's `attack_damage` attribute modifiers applied to the player base of 1, then enchantment damage bonuses (for example Sharpness). Bare hands deal 1. Villagers have no attack attributes of their own, so the held item is the only source of damage.
- **Cooldown**: `ceil(20 / attack speed)` game ticks, where attack speed is the held item's `attack_speed` modifiers on the player base of 4. A sword (1.6/s) gives 13 ticks, a stone axe (0.8/s) 25, bare hands 5. Because citizens act about once per second, slow weapons wait and fast ones are never faster than the scheduler.
- **Wear and armor**: a landed blow calls the item's vanilla `hurtEnemy`/`postHurtEnemy`, so durability wears according to the item's weapon component and a broken weapon disappears. Damage goes through vanilla `hurtServer`, so the target's armor, enchantments, resistance and invulnerability frames apply.
- **Reach**: the held item's vanilla `attack_range` (2.5 blocks without one), with line of sight.
- **Not reproduced**: player-only mechanics such as critical hits, sweep attacks and knockback bonuses.

### Shields and spears

- A citizen holding an item with vanilla `blocks_attacks` (a shield) in its off hand raises it while closing in and between blows, and lowers it to strike, draw a bow or throw. Vanilla blocking then applies to frontal damage.
- Melee reach comes from the held item's vanilla `attack_range` component, so spears reach farther. A target inside a spear's minimum reach makes the fighter step back first. Without the component the reach is 2.5 blocks.
- Spear charge (riding) damage is not reproduced.

### Ranged details

- Each shot removes one arrow from the citizen's own inventory. The arrow is spawned with vanilla `ProjectileUtil.getMobArrow`, so tipped and spectral arrows keep their effects. Aim follows the skeleton's trajectory (velocity 1.6, normal-difficulty spread).
- Arrows can be picked up after landing, since they came from a real inventory.
- The bow or crossbow loses 1 durability per shot. Infinity does not save arrows, and crossbow multishot and piercing are not modelled.
- Before releasing, the shooter holds fire if any entity it may not attack crosses the straight line to the target. Arrows fly in an arc and can miss. A stray arrow that hits anyone the shooter's kingdom may not attack (a player it is not hostile to, a creative or spectator player, anyone in a protected area, a neutral kingdom's citizen, animals) deals no damage. With `friendlyFire` on, own and allied citizens can still be hit. Limit: an arrow still in flight when its chunk unloads and reloads is no longer tracked and only the friendly-fire rule applies to it.

## Squads and war: the `military` decision field

```json
{"military": {
  "squads": {"north": {"members": ["<uuid>", "<uuid>"], "leader": "<uuid>", "rally": {"x": 10, "y": 64, "z": -5}}},
  "war": {"declare": ["king_b"], "peace": ["king_c"]}
}}
```

**Squads**
- `squads` replaces every squad; `{}` disbands all.
- Limits: at most 8 squads of 16 members. A citizen (or your King) may be in only one squad, and the leader must be a member.
- The rally point is recorded in the kingdom's home (claim) dimension.
- Squads grant no powers. They only give `rally` and `follow_leader` something to refer to.

**War declarations**
- `declare` needs `allowKingWarfare`. The target must be another enabled, standing kingdom. Re-declaring an existing war only re-asserts the hostile stance; it is not announced again.
- Declaring sets your stance toward `king:<id>` to `hostile`. It records a formal declaration in both kingdoms' history (category `war`) and delivers it to the other King's inbox as correspondence.
- It does not change the other kingdom's stance; that King decides its own response.
- In messenger communication mode, a new declaration needs your King to stand beside the other King, as for treaty correspondence.
- `peace` is unilateral and never needs the other King nearby. It ends your declaration, resets a `hostile` stance toward that King to `neutral` (even one set through `government.relationships` without a declaration), and is recorded and delivered the same way. With nothing to end it does nothing.
- At most 4 entries per list; the same King cannot be in both lists.
- An invalid entry rejects the whole decision with a reason.

### Platoons, objectives and formations

```json
{"military": {
  "squads": {"north": {"members": ["<uuid>", "<uuid>", "<uuid>"], "leader": "<uuid>",
                       "objective": {"text": "hold the ford", "place": "ford", "king": "king_b"},
                       "formation": {"shape": "wedge", "spacing": 2}}},
  "platoons": {"first": {"squads": ["north"], "officer": "<uuid>"}}
}}
```

- `objective`: free text (at most 160 characters), plus an optional named place and King. It is shown to the King and templates test it with `check_condition condition=objective` (optional `place=` or `king=` must match). It grants nothing and is not enforced.
- `formation`: `line`, `column`, `wedge` or `circle`, `spacing` 1–6 (default 2). Followers take distinct slots relative to the leader's facing. Circles ring the leader or the held point.
- `platoons`: at most 4. Each groups squads (a squad in at most one platoon) under an officer, who must be the King or a citizen. Replacing `squads` drops platoons that name a squad that no longer exists.

### War aims, surrender and prisoners

```json
{"military": {
  "war": {"declare": ["king_b"], "aims": {"king_b": "the river ford"}, "surrender": ["king_c"]},
  "prisoners": {"release": ["<uuid>"]}
}}
```

- `aims` (at most 200 characters each) need a war with that King, existing or declared in the same decision. Both Kings see them. An empty aim removes it.
- `surrender` needs a war in either direction. It ends this kingdom's declaration and hostile stance, is recorded as a surrender in both combat records and histories, and is delivered to the victor. The victor decides what to do next. Nothing forces it to stop.
- A prisoner (see `capture`) stops running its template and walks beside its captor. It goes free, recorded in both histories, when the captor dies, is unloaded, changes dimension or is more than 16 blocks away, or when the captor's King releases it. Prisoners are never targeted. A kingdom holds at most 16.

### Accords

Accords are binding agreements. The proposer keeps them. Their effects apply the moment the partner accepts.

```json
{"military": {"accords": {
  "propose": [{"id": "truce", "with": "king_b", "terms": "free text", "peace": true,
               "cede": {"by": "partner", "x": 120, "z": -40, "radius": 8}, "merge": "partner"}],
  "accept": ["king_c:offer1"], "reject": ["king_d:deal"], "withdraw": ["old"]
}}}
```

- `peace`: ends both kingdoms' declarations and hostile stances toward each other, and frees the prisoners each holds from the other.
- `cede`: the giving party (`proposer` or `partner`) hands over a square of half-width 4–32 at x,z. It must lie wholly inside that party's claim in its home dimension, must not include its claim center, and each kingdom may hold at most 8 transferred areas. The area leaves the giver's claim and joins the receiver's. Edit rights, claim lookups and observations follow it. Needs `allowTerritoryTransfer`, which is on by default.
- `merge`: that party's kingdom folds into the other (see [GOVERNMENT.md](GOVERNMENT.md#mergers)). Needs `rules/succession.json` `allowMergers`.
- `terms` are free text both Kings read. Nothing enforces them.
- Proposing needs the same envoy rule as declarations. A kingdom has at most 4 open proposals and keeps 8 accords. Effects are re-checked at acceptance; if they no longer hold, the acceptance is rejected with the reason. If an earlier order in the same decision changed a kingdom, the accord is marked `failed` with the reason instead.

### Sieges and occupation

`besiege` keeps a siege record in the attacker's military state. Every besieger that held its position in the last 2 minutes (2400 ticks) counts toward it. With none left the siege lapses, and a new one is announced the next time someone besieges. Both Kings see active sieges. Occupation of the seat is announced once and ends as soon as a besieger on the seat sees a defender. A siege or occupation changes nothing by itself. Kings act on it with accords (cession, merger), surrender or peace.

## rules/warfare.json

`config/artificial-sovereignty/rules/warfare.json` is created with defaults, loaded at start and by `/sovereignty reload`. Missing fields take their defaults.

| Field | Default | Meaning |
|---|---|---|
| `friendlyFire` | `false` | When false, damage that a kingdom's King or citizen deals to its own kingdom or to a kingdom it calls `allied` is cancelled (blows, arrows, thrown potions). |
| `allowWarDestruction` | `false` | `raze` may break blocks in the claim of a King the kingdom declared war on. |
| `allowWarPlunder` | `false` | `plunder` may take items from containers in such a claim. |
| `allowCapture` | `true` | `capture` may take prisoners. |
| `allowTerritoryTransfer` | `true` | Accepted accords may cede claim areas. |

All of these sit on top of `config.json`: `allowKingWarfare` still gates declarations and attacks, protected areas still refuse every war act, and `allowWorldEdits=false` still refuses `raze` and `plunder`.

## Observation

The King's `military` section (at most 3000 characters) lists, most important first:
- wars this kingdom declared (with aims), and declarations other Kings made against it (with their aims);
- sieges of our claim, accords offered to us, and how many of our citizens others hold prisoner;
- our sieges, live reinforcement alerts, the prisoners we hold, our accords, territory gained and given up, scout intel and the last 12 combat records;
- other kingdoms' claims that overlap ours (a territory dispute, for example after a civil war);
- platoons, then each squad with leader, rally point, formation, objective and, for members that are loaded, held and off-hand items, armor points, health and arrows (`NO ARROWS` for a bow or crossbow holder without any). Unloaded members show as `unknown (not loaded)`, never as dead.

**Combat outcome limits**
- Outcomes are currently melee kills only ("defeated X with iron_sword").
- Arrow hits and kills are not attributed, because the projectile resolves after the shot.

## Limits

- Combat records list melee kills, sieges, occupations, captures, surrenders and raids. Arrow and potion hits are not attributed.
- Capture's non-lethal blows assume the weapon's base damage plus 3 for enchantments. Unusual damage sources (fire aspect burning, other attackers, poison) can still kill the target.
- Where two claims overlap (a civil war), war acts consult whichever claim the server finds first at that position, so `raze`, `plunder` and `besiege` may refuse there.
- Friendly fire is judged by the attacker's kingdom and stance at the moment of damage. Damage dealt by citizens of collapsed kingdoms to each other is also cancelled.
- Sieges, occupations and accords do not move citizens or force anything. The only effects are the recorded state, cession, merger, peace and prisoner release described above.
- Crossbow multishot and piercing, and player-only blocking effects such as disabling shields with axes, are not modelled for citizens.

## Not yet tested in game

Unit tests cover cooldown maths, route parsing, squad, platoon, formation and accord validation, territory transfer, sieges, friendly-fire rules and save compatibility. The following still need a real server:
- melee damage, durability, armor and shield interaction, spear reach
- arrow and potion spawning, drinking and pickup
- guard, patrol, hold_formation, escort and follow_leader movement
- raze, plunder, capture and prisoner leading
- sieges and occupation, the war correspondence flow and accords between two live Kings
