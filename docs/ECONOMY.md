# Economy

## Logistics

Kings can name real containers as storage, count what they hold, and have citizens carry items between them. Nothing is created: every count is read from a real container, and every move is a physical transfer by a walking citizen.

### Storage registry

```json
{"storage":{"granary":{"x":10,"y":64,"z":-20,"category":"food"},"old_chest":""}}
```

- Each name (lowercase `a-z0-9_-`, up to 32 characters) must point at a block entity that is a container (chest, barrel, shulker box, furnace and so on). It must be inside the King's claim, in the King's dimension, and in a loaded chunk when the decision is applied. Otherwise the whole decision is rejected with the reason.
- `""` forgets a name. Forgetting an unknown name rejects the decision. At most 24 storages.
- `category` is a free label for the King's own use.
- Re-registering a name at the same position keeps its counts and clears a DESTROYED flag. Moving it clears the counts.
- A double chest is two containers. Only the half at the registered position is counted and used.

### Inventory index

Counts are taken only when a citizen is at a storage in a loaded chunk: with `inventory_storage`, and whenever `haul` or `build_project` uses it. The mod never reads unloaded chunks and does not refresh counts in the background. Only ordinary stacks (no custom names, enchantments or other components) are counted, the same stacks that can be moved.

The `storage` observation section (1200 characters) shows:
- totals over intact counted storages;
- each storage with its counts and age ("counted today", "counted 3d ago");
- "STALE" when counts are more than 2 days old;
- "never counted";
- "DESTROYED" when a citizen found the loaded position empty of any container.

### Reservations and hauling

| Action | Arguments / effect |
|---|---|
| inventory_storage | `name`. Walks within 3 blocks of the storage and records its contents and the day. |
| haul | `from` (storage), `to` (storage, or `project:<id>` for that project's storage), `item`, `count` 1–64 (default 1). If the hauler carries fewer than `count`, it reserves the shortfall at the source, walks there, takes it into its own inventory, then walks to the target and deposits all `count`. |

- A reservation is held while the hauler or builder walks to the source. Other workers see only the unreserved remainder, so two haulers do not set off for the same last items. Reservations expire after 2400 ticks and are not saved.
- Before leaving, availability is estimated from the live container if it is loaded, otherwise from the last count. On arrival it is checked again against the real container.
- Items the hauler already carries count toward the load. A haul interrupted by a restart therefore goes straight to delivery, and so does a hauler that happened to carry the item already.

### Failures

Failures are reported to the King in recent events:
- the source has too few unreserved items;
- the hauler has no room to carry the load;
- a storage is unloaded, farther than 64 blocks, not editable, or unreachable;
- a storage was destroyed (it is then marked DESTROYED in the index);
- the target is full. The report gives the remaining room, and the hauler keeps what it carries, so nothing is lost.

### Limits

- `haul` moves at most 64 items of one kind per action. It does not split a load across several storages or accept a partial delivery.
- Storage positions must be within 64 blocks of the worker when the action starts. Use `travel` for longer trips.
- Haulers carry items in their own villager inventory, so its capacity bounds each load.
- There is no standalone `reserve_items` primitive. Reservations are made automatically by `haul` and by `build_project` fetches.
- Not yet tested in game; only the reservation and index bookkeeping are unit-tested.
