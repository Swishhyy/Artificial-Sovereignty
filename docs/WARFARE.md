# Military and warfare

Kings decide whether, when and against whom to fight. The mod supplies bounded physical combat primitives, squads and formal war records. It does not supply prescribed armies, ranks or strategy. All combat uses real held items, real arrows and vanilla damage.

## Who may be attacked

Every target is checked against the attacking kingdom's permission (`mayAttack`) when it is chosen and again on every blow or shot:

- **Monsters**: always permitted.
- **Players**: only with `allowPlayerHostility` on, a `hostile` stance toward that player, not in creative or spectator mode, and outside administrator protected areas.
- **Kings and citizens of other kingdoms**: only with `allowKingWarfare` on, a `hostile` stance toward that King (`king:<id>`), and outside protected areas.
- **Never permitted**: your own kingdom, and neutral, peaceful or allied Kings' people.
- Wandering villagers who belong to no kingdom and passive animals are never targets.

Targets are only chosen from loaded entities the citizen can see (line of sight) within 24 blocks. Nobody is tracked across the world. The older `move_to target=hostile:Name` keeps its existing 64-block pursuit rule.

## Primitives

| Primitive | Behaviour |
|---|---|
| `attack` | Approaches the nearest permitted target it can see (optional `name`) and lands one melee blow. Succeeds when a blow lands. Stays RUNNING while approaching or waiting for the cooldown. |
| `shoot` | Needs a bow or crossbow in the main hand and at least one arrow in inventory (any arrow type). Draws for 20 ticks (crossbow charge: 25), then spawns a real arrow projectile at the nearest visible permitted target within `range` (4–24, default 16). |
| `guard` | One watch of at least `watch` steps (10–120, default 60) at `x,y,z`. Engages permitted hostiles within `radius` (4–24, default 12) of the post and walks back afterwards. Succeeds only once the watch is over, nobody is in reach and the guard is back at its post. The post must be within 48 blocks. Without `x,y,z`, the post is where it stands, and a looped guard keeps the previous watch's post. Give `x,y,z` for a fixed post. |
| `patrol` | One lap of `route=x,z;x,z;...` or `places=a,b,...` (named places; 2–16 waypoints, every leg including the closing one at most 64 blocks). Engages permitted hostiles within `radius` (4–16, default 8). Succeeds after the lap. |
| `rally` | Walks to the citizen's squad rally point (same dimension, within 48 blocks). |
| `follow_leader` | Takes position `distance` (2–8, default 3) behind the squad leader's facing. Succeeds once in place. Fails if the leader is not loaded in the same dimension within 24 blocks. |

`guard` and `patrol` end on success so they never run into the per-state attempt cap. To keep a post or route manned, transition `onSuccess` back to the same state. Use `check_condition` interrupts (for example `health_below`) to break off and `retreat` or `eat`.

### Melee details

- **Damage**: the held item's `attack_damage` attribute modifiers applied to the player base of 1, then enchantment damage bonuses (for example Sharpness). Bare hands deal 1. Villagers have no attack attributes of their own, so the held item is the only source of damage.
- **Cooldown**: `ceil(20 / attack speed)` game ticks, where attack speed is the held item's `attack_speed` modifiers on the player base of 4. A sword (1.6/s) gives 13 ticks, a stone axe (0.8/s) 25, bare hands 5. Because citizens act about once per second, slow weapons wait and fast ones are never faster than the scheduler.
- **Wear and armor**: a landed blow calls the item's vanilla `hurtEnemy`/`postHurtEnemy`, so durability wears according to the item's weapon component and a broken weapon disappears. Damage goes through vanilla `hurtServer`, so the target's armor, enchantments, resistance and invulnerability frames apply.
- **Reach**: 2.5 blocks with line of sight.
- **Not reproduced**: player-only mechanics such as critical hits, sweep attacks and knockback bonuses.

### Ranged details

- Each shot removes one arrow from the citizen's own inventory. The arrow is spawned with vanilla `ProjectileUtil.getMobArrow`, so tipped and spectral arrows keep their effects. Aim follows the skeleton's trajectory (velocity 1.6, normal-difficulty spread).
- Arrows can be picked up after landing, since they came from a real inventory.
- The bow or crossbow loses 1 durability per shot. Infinity does not save arrows, and crossbow multishot and piercing are not modelled.
- Before releasing, the shooter holds fire if any entity it may not attack crosses the straight line to the target. Arrows fly in an arc and can miss, so a stray arrow can still hit something behind the target. That is vanilla projectile behaviour.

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

## Observation

The King's `military` section (at most 2000 characters) lists:
- each squad with leader, rally point and, for members that are loaded, held item, armor points, health and arrows. Unloaded members show as `unknown (not loaded)`, never as dead.
- wars this kingdom declared, and formal declarations other Kings made against it.
- the last 12 recorded combat outcomes.

**Combat outcome limits**
- Outcomes are currently melee kills only ("defeated X with iron_sword").
- Arrow hits and kills are not attributed, because the projectile resolves after the shot.

## Not yet tested in game

Unit tests cover cooldown maths, route parsing, squad and war validation, friendly-fire rules and save compatibility. The following still need a real server:
- melee damage, durability and armor interaction
- arrow spawning and pickup
- guard, patrol and formation movement
- the war correspondence flow
