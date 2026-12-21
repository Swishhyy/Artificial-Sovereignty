# Artificial Sovereignty 0.1.1.3 — changes since 0.1.1.2

- **Crafting works from any wood:** `craft` accepts any planks, makes planks and sticks from carried logs, puts down a
  crafting table when none is near, and with `storage=<name>` fetches missing materials first. It now says what is missing.
- **New `fetch` action** (the opposite of `store`) and two starter jobs: `crafter` (makes tools for storage) and
  `seed_gatherer` (wheat seeds from grass). `miner` now gets or crafts its pickaxe and `field_maker` its hoe and seeds.
- **Far storage:** citizens walk home to a storage more than 64 blocks away instead of failing.
- **Starter beds and chest never go on tree leaves,** where they were lost as soon as the tree was felled.
- **A labour job a King names for himself goes to a citizen** (idle ones first) instead of being dropped.
- **Decrees stay in force:** the King sees the order at every review until you send another or `decree <king> clear`.
- **Getting past obstacles on unclaimed land:** blocked travellers may dig natural ground, leaves included, and bridge or
  pillar there. Never other claims or protected areas; `wildernessPaths: false` in `rules/world-access.json` turns it off.
- Lighting a Nether portal no longer sometimes carries the lighter through it.
- Kings are told when hunting is switched off, plans with more than 8 steps keep the first 8, a wrong field name falls back to
  the only field, and the same failure at different coordinates is journaled once.

Existing installs keep their old `miner` and `field_maker`: delete those two files from
`config/artificial-sovereignty/library/jobs/` to get the new ones. Kingdoms keep jobs they already adopted.

# Artificial Sovereignty 0.1.1.2 — changes since 0.1.1.1

- **Decrees about kingdoms the King has not met:** a decree that names another kingdom by its id now tells the King that
  kingdom exists (its location still has to be scouted), and every decree says to turn a long order into plan steps
  instead of refusing because it cannot be finished yet.
- **King speech is no longer cut at 200 characters:** chat and the journal keep the full 500 a King may say.

# Artificial Sovereignty 0.1.1.1 — changes since 0.1.1.0

- **Responsive mob self-defence & unarmed punching:** active fights now step every 5 ticks (instead of waiting for routine
  20/60/200-tick job intervals), lock on immediately when a mob damages a member, and play a visible arm swing on every
  strike (including bare-hand punches at 1.0 damage / 5-tick cooldown). Melee reach is now 3.0 measured to the target's
  bounding-box edge, sight/leash expanded to 10/24 blocks, transient pathing hiccups no longer cancel fights, `drawWeapon`
  equips the strongest carried weapon, and `mayAttack` now permits all hostile `Enemy` mobs (slimes, magma cubes, phantoms,
  ghasts, hoglins, etc.), `defend` entries, and active mob retaliation.
- **Editable citizen & King inventories:** sneak-right-clicking a citizen or King now opens its live 36-slot carried
  inventory and 6 equipment slots (head, chest, legs, feet, main hand, off hand) so players can add or remove items
  directly without duplication, with armor slot validation and guaranteed drops on death. Controlled by
  `"allowCitizenInventoryEdit": true` in `rules/players.json` (set to `false` for read-only peeking).

# Artificial Sovereignty 0.1.1.0 — changes since 0.1.0.9

- **Citizens and Kings resume work at dawn:** all 11 starter library jobs with a `night` state (`settle_in`, `hold_court`,
  `farmer`, `field_maker`, `fisher`, `get_home`, `herder`, `hunter`, `rancher`, `shepherd`, `woodcutter`) now return to
  their work state on `onSuccess` and `onFailure` instead of looping on `night` forever, and `sleep` refuses clear daytime
  unless already sleeping. Existing installs should clear `config/artificial-sovereignty/library/jobs/` so the fixed
  library files copy fresh.
- **Self-defence works for every member:** fixed a modulo phase-lock in `SelfDefense` (`tickCount % 10`) that kept ~90% of
  Kings and citizens from scanning for or fighting hostile mobs on their 20/60/200-tick schedule.
- **Realm vitals and chunk loading:** `realm vitals` is now `ESSENTIAL` in the observation budget, counts food in loaded
  non-treasury storage chests, factors hungry members (`hungerDays > 0`) into the food score, and recognizes offhand
  items plus bows, crossbows, maces and tridents as weapons. Spawned and newly promoted Kings now receive chunk tickets
  and updated `kingSeen` coordinates immediately.
- **Server tick and cleanup optimizations:** cached enabled King IDs for O(1) per-tick `isControlled` checks, reused
  worker scheduling scratch state with an empty fast-path, stopped unconditional per-tick `dirty.mark()` on unchanged
  citizens, and cleared static `SelfDefense`/`CitizenMotion` maps on server stop.
- **Repo and decree hygiene:** untracked committed `logs/*.log.gz` files, added `logs/` and `*.log.gz` to `.gitignore`,
  scrubbed local workstation paths from dev wave reports, and changed missing decree errors to report a relative path.

# Artificial Sovereignty 0.1.0.9 — changes since 0.1.0.8

- **Realm vitals:** every King review now opens with a 0-100 scorecard for food, health, armour, weapons, shelter
  and safety, worked out from the loaded King and citizens (their health, worn armour, carried weapons and food, beds,
  and who was hurt or killed in the last 3 days). It names the weakest vital and what raises it, so the King has a
  concrete target for its plan instead of idling. Unloaded members are left out, not counted as empty.

# Artificial Sovereignty 0.1.0.8 — changes since 0.1.0.7

- **Kingdoms on Xaero's maps:** with Xaero's World Map or Minimap installed (optional, client side), every kingdom's
  claim is shaded in its colour with a border line and its name on hover, and operators see each King as a temporary
  waypoint anywhere in the world. See the player guide for the limits.

# Artificial Sovereignty 0.1.0.7 — changes since 0.1.0.6

- **A King who spawns and is left behind no longer freezes:** Kings are kept loaded wherever they are, but the spot was
  only recorded while the King was loaded. A King whose chunk unloaded before that (a player walked away right after
  he spawned) was never reloaded, so he could not found his realm, survey sites or act. The spot is now recorded at
  spawn, and older saves fall back to where he spawned or to his claim.

# Artificial Sovereignty 0.1.0.6 — changes since 0.1.0.5

- **Long decrees from files:** Minecraft's chat box stops at 256 characters, which cut decrees off mid-sentence. Write
  a long order in `config/artificial-sovereignty/decrees/NAME.txt` (up to 2000 characters) and send
  `/sovereignty decree king_2 file:NAME`. Decrees reach the King up to that length (other triggers stay at 500).

- **Every hostile mob is a threat, and is fought:** creepers, spiders (at night), skeletons, slimes and every other
  hostile mob now target citizens and Kings like players, not just zombies, skeletons and illagers. Members attack any
  hostile mob they see within 8 blocks without being told (creepers excepted: melee sets them off), and the King is
  told hostile mobs hunt its people. `defend` now only adds extra types such as wolves.

# Artificial Sovereignty 0.1.0.5 — changes since 0.1.0.4

- **One bad field no longer wastes a decision:** when a decision fails validation and dropping a single top-level
  field (a malformed law, say) makes the rest valid, the rest is applied at once and the King is told which field to
  send again. Only when no single field explains it is the King asked to correct the whole decision. This saves a
  model call and keeps the plan, jobs and speech that were fine.
- **Long plan steps and lessons are shortened** at a word boundary to 140 characters instead of rejecting the decision.
- **A King lost before founding is replaced:** a King who dies before founding a claim or gaining a citizen (a zombie on
  the first night, say) no longer collapses the kingdom. A new King of the next generation arrives and founds again,
  keeping memory and lessons, up to 3 times. Needs `deathPolicy: "succession"`.
- **Shared failures are written once:** when many citizens fail the same way (ten homeless citizens failing to sleep),
  the journal records it once per 10 minutes instead of once per citizen.
- **Kings take turns for request slots:** the King that has waited longest gets the next shared slot. Before, a slow,
  often-retried King could keep a third King from ever being asked (0 requests in a live test).
- **Clearer journal:** job-step failures and notices name the citizen ("Aldric (uuid)") instead of a bare UUID, and
  `collect_items` says why it failed (nothing dropped nearby, pockets full, special item).

# Artificial Sovereignty 0.1.0.4 — changes since 0.1.0.3

- **Firm ground for beds and torches:** beds and torches are no longer placed on ice, sand or gravel, and torches not
  within 2 blocks of ice (their light melts it). This covers the founding beds, `place` and building projects; the
  King is told why and to use stone, dirt or planks.

# Artificial Sovereignty 0.1.0.3 — changes since 0.1.0.2

- **Name tags:** a realm that has not chosen a name yet shows "King Aldric" and "Aldric". "Fallen King" and "Exiled" now
  appear only after a kingdom collapses.
- **Homes:** Kings are told to pick a home that suits the land (a lit cave, a hill dug-out, a walled keep, a tower), and a
  new `dwelling` knowledge entry lists the facts: light stops spawns, 2-high walls stop zombies, spiders climb, creepers
  break most blocks.
- **Message Kings like players:** `/msg king_2 ...`, `/tell Aldric ...` and `/w` reach a King by config id or by
  his own name, from anywhere. A real player with that name always wins. `@Aldric` works in chat as well as `@king_2`.
- **Chunk loading:** every King keeps his area loaded, always, and is woken at his last seen spot after a restart.
  Citizens no longer each load chunks; only those that wander out of range of the claim and the King do (at most
  `strayLoaders`, default 8, per kingdom), so a scout or a lost citizen keeps moving and can walk home.
- **Slow models:** the default request timeout is now 180 seconds instead of 90, so local models and CLI providers
  stop timing out on full reviews. An explicit `requestTimeoutSeconds` in `server/providers.json` still wins.

# Artificial Sovereignty 0.1.0.2 — changes since 0.1.0.0

- **Plans and lessons:** Kings keep a multi-step `plan` across reviews and set up what the next step needs. They write
  one-line `lessons` that are shown at every later review and inherited by successors.
- **Kings lead, citizens labour:** a King with citizens holds court instead of felling trees, and labour jobs given to
  himself are refused (`rules.kingLabours` re-enables them).
- **Self-defence:** members fight back at mobs that hurt them; `defend` lists mob types to attack on sight. Never players.
- **Getting unstuck like a player:** pillar up with carried blocks (up to 20), dig down, dig through natural ground, bridge
  small gaps, drop off tree canopies.
- **Animals:** new `rancher` job (lure two animals to a pen and breed them), `hunt keep=N` keeps a breeding stock, and
  shears, rods, bows and animal food go into the hand automatically.
- **Knowledge:** `obtain:ITEM` lists every way to get an item so Kings weigh routes (mine, trade, loot, scout).
- **Players and operators:** messages to a busy King are queued and answered in turn; a player message skips the review
  spacing; the chat cooldown default is 10 seconds; `/sovereignty decree <king> <order>` gives a binding order.
- **Releases:** tagged releases publish the JAR for the auto-updater.

Not yet tested with a real model in a long game: plans, lessons, self-defence and the rancher job.

# Artificial Sovereignty 0.1.0.0 — release notes

Fabric mod for Minecraft 26.4 (Java 25, Fabric Loader 0.20.1+, Fabric API 0.169.4+26.4). Mod Menu 22 is optional. MIT licence.

Install `artificial-sovereignty-0.1.0.0.jar`, not the `-sources` JAR. Setup, providers and Ollama on Windows are covered in [INSTALLATION.md](INSTALLATION.md).

## What it does

Each configured King is an LLM-controlled citizen (the mod's own player-shaped mob) living under survival rules. The King observes its surroundings and decides its own name, aims, government, laws and relationships. Citizens run deterministic state machines that the King writes; no model call is made per citizen, per block or per tick. Minecraft supplies the physical world and its consequences.

## Implemented

- **Kings and providers:** per-King Ollama, OpenAI, OpenAI-compatible, Anthropic, Gemini or administrator-configured CLI. Retries, fallback providers, request, token and cost budgets, health and latency reporting. Credentials stay on the server.
- **Decisions:** strict validation, with any partial change rolled back if a decision fails. One correction request per rejection. Unknown fields are dropped and reported. Misplaced job states are moved into place.
- **Behavior engine:** named states, retries, timeouts, interrupts, variables, parameterised and inherited templates, versions and rollback, performance reports per template.
- **Tasks and departments:** a task board, delegated authority and budgets.
- **World actions:**
  - travel over long distances, with persistent geographic memory
  - felling, mining, farming and livestock
  - crafting and smelting, using the game's own recipes and workstations
  - building from blueprints, construction projects
  - storage with item reservations and hauling
- **Kingdoms and settlement:**
  - scouting and founding a claim
  - housing checks and recruitment, which costs real bread and needs a real bed
  - upkeep and starvation
- **Rule and relations:**
  - government, laws and enforcement
  - criminal records and justice
  - player reputation, contracts and trading in person
  - treaties, diplomacy and war
  - military squads with equipment-aware combat
- **Succession and identity:**
  - succession modes, collapse and re-founding
  - Nether portals
  - civilization identity and colors
  - procedurally generated citizen skins plus a royal skin
- **Persistence and performance:** versioned saves with rotating backups and corruption recovery. Simulation tiers by distance, per-tick work budgets, and `/sovereignty perf`.
- **Kingdom life (0.1.0.0):**
  - an optional starter library of 13 jobs and 5 buildings Kings adopt by name, editable under `config/artificial-sovereignty/library/`
  - Kings spawn with 16 banners in their kingdom's colours to mark their land with `place_banner`
  - clicking a position in the admin panel types the matching `/tp` command into your chat box
  - a default `settle_in` routine (cut wood, replant, explore when no trees are near, sleep at night) for any King or citizen without a job, so idle bodies work between reviews
  - Kings review every 5 real minutes by default (`limits.reviewIntervalMinutes`), instead of once per game day
  - kingdoms keep living with no player nearby: `server/loading.json` keeps each claim and each citizen's surroundings simulated
  - library jobs can be named directly in `assignments`, `assign` and `kingBehavior`; `"all"` in `assignments` covers every citizen not named
  - common decision slips (an `adopt` list, dye-named colours, `recruit` above 1, a storage name without a chest yet) are read or noted instead of rejecting the whole decision
  - jobs can head for remembered places (`travel nearest=forest`) and put goods away (`store`)
  - cooked meat, fish and other vanilla foods pay upkeep (`gameplay/farming.json` `vanillaFoods`)
  - upkeep and recruitment draw on the kingdom's registered chests and barrels
  - theft is pinned on a player only when a citizen saw it; a `theft` condition lets jobs react without a model call
  - optional retaliation actions (`hunt_player`, `harm_pet`, `entomb`, `seize_from_container`), each switchable in `rules/retaliation.json`, limited per player per day
  - memory: a 100 MB detailed journal per kingdom, permanent daily summaries, full-history `recall`, and permanent `standings` (enemies, partners, debts)
  - sneak-right-click a citizen to see its inventory (read-only)
  - stalled Kings are asked less often, to save tokens
- **Administration:**
  - `/sovereignty` operator commands and admin panel
  - `/kingdom` for players
  - Mod Menu configuration screens (optional)
  - example configurations in `config-examples/`

## Testing performed

See [development/TESTING_MATRIX.md](development/TESTING_MATRIX.md). In short:

- **Unit tests:** 524 pass.
- **Dedicated server:** three smoke scenarios with a scripted mock provider pass locally and in CI. They cover economy, crafting, travel, military, logistics, war, housing, succession, collapse and restart persistence.
- **Client:** starts to the title screen in CI under Xvfb.
- **Real model:** `qwen3:8b` on local Ollama, two Kings. A King had decisions accepted, designed jobs, recruited a citizen and sent diplomacy within 15 minutes. Many decisions from this small model are still rejected and corrected.
- **Benchmarks:** one measured scenario so far (1 King, 11 working villagers: 0.23 ms average tick, 20 TPS); see [development/BENCHMARKS.md](development/BENCHMARKS.md). Larger scenarios not yet run.

## Known limitations

- **Real client:** skins, the admin panel, the Mod Menu screens and the kingdom screen have not been checked in a real client.
- **Paid providers:** OpenAI, Anthropic, Gemini and CLI providers are only unit tested.
- **Small local models:** they produce many rejected decisions. Larger models are expected to do better, but this hasn't been measured.
- **Horses:** citizens only ride horses that players tamed and saddled, because taming is player-only in vanilla.
- **Empty servers:** vanilla pauses an empty dedicated server after 60 seconds. Set `pause-when-empty-seconds=0` for unattended runs.
- **Long sessions:** multi-hour civilization runs have not been done yet.

More in [development/KNOWN_ISSUES.md](development/KNOWN_ISSUES.md).
