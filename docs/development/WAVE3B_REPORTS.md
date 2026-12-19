# Wave 3b agent reports (verbatim)

What each wave-3b agent said it did, left undone, and what to check in the game test pass.

## feature/w3b-client-admin

### summary
I branched feature/w3b-client-admin from 02d6bae and made 4 commits. `gradlew build --offline` passes with 460 tests (455 before, 5 new). Nothing was run in a game.

**Issue #13: what waves 1-3 already had.** The Journal tab already showed newest events first, with server-side paging (20 entries), a King selector, filters (text, category, importance, day range, citizen), a scrolling list, tooltips for cut lines and click-to-open full text.

**Issue #13: what I added.**
- **Console view:** the Journal tab now shows one entry per event as `D<day> category: summary`, wrapped to the panel width and colored by type. Red is errors and rejections, orange is warnings (budget, shortage, war), cyan is speech, proclamations and diplomacy, yellow is other notable events, gray is routine. The color rules are in a new shared class `chat/MessageTone` (`RowList.showConsole`; `SovereigntyScreen` picks it for the Journal tab).
- **Short chat lines:** new `world/chat/KingdomChat` formats every kingdom line as `[king]` in a fixed per-King color, then one line of at most 120 characters. Longer text is cut with `...` and shown in full on hover.
  - Covers King speech, citizen `send_message`, proclamations, claim entry (the laws moved to a hover on `[details]`) and the reply to a rejected decision.
  - The rejection reply no longer says "inspect server logs"; it tells the player the reason is in the panel Journal.
  - Edits in SovereigntyGame are only calls into the new class; the now-unused `SovereigntyGame.broadcast(String)` is deleted.
- **King messages in the Journal:** every King message is written to the Journal as `king_message`. It is marked routine in `EventImportance`, so it does not push other events out of long-term memory.
- **Repeat filter:** a King saying the same public line again within 6000 ticks is kept out of chat (`chat/RepeatGate`); it is still journaled.

**Audit findings.** I checked each one against the code first; all were still present.
- **Skin cache:** `CACHE_LIMIT` now equals `AppearanceBook.ENTRY_LIMIT` (1024), with a `shortcut:` comment on the limit.
- **Panel rate limit:** `AdminRequestLimiter` uses a 500 ms wall-clock interval instead of server ticks. The client spaces requests 600 ms apart and re-sends a request once if no answer arrives within 2 s.
- **Field editor:** unchanged values are sent, so reverting works, and a value is no longer marked saved before the server answers.
  - Removing the unchanged-value check would have let a `[redacted]` endpoint be written back over the real one (the docs relied on that check). Values containing `AdminText.REDACTED` are now never sent.
- **State leaking across servers:** `AdminPanelState.clear()` runs on disconnect, and dashboard views no longer change the selected King.
- **AdminView nulls:** null list elements and map keys are dropped, and null map values become empty text, including inside settings.
- **Dead data generator:** removed the class, the `fabric-datagen` entrypoint in fabric.mod.json and the `configureDataGeneration` block in build.gradle.
- **Smoke scripts:** new `scripts/smoke-lib.sh` (run directory, server.properties, Python choice) is sourced by all three `server-smoke*.sh`. New `scripts/smoke_common.py` holds the RCON, launch, startup wait, forceload and kill helpers; the three scripts and `live-model-session.py` import it.
  - Its startup timeout now raises a `RuntimeError` instead of `queue.Empty`.
  - The generated server.properties are byte-identical to before (I diffed them). All scripts pass `bash -n` and `py_compile`.

**Docs:** ADMIN_GUIDE (console, a new Chat section, request pacing, field-editor rules, limits), PLAYER_GUIDE (chat format) and TESTING (the shared smoke helpers, marked as syntax-checked only).

**Main files touched** (all under `C:\Users\dylan\OneDrive\Documents\GitHub\Artificial Sovereignty\.claude\worktrees\wf_923d6f93-a4c-5`):
- New: `src/main/java/com/swishhyy/artificialsovereignty/chat/{MessageTone,ChatText,RepeatGate}.java`, `src/main/java/com/swishhyy/artificialsovereignty/world/chat/KingdomChat.java`, `scripts/smoke-lib.sh`, `scripts/smoke_common.py`, `src/test/java/com/swishhyy/artificialsovereignty/KingdomChatTextTest.java`
- Changed: `DecisionExecutor`, `SovereigntyGame`, `PlayersHandler`, `EventImportance`, `AdminView`, `AdminRequestLimiter`, `AdminPanelState`, `ArtificialSovereigntyClient`, `FieldEditorScreen`, `RowList`, `SovereigntyScreen`, `CitizenAppearance`, `AppearanceBook`, `AdminPanelTest`, build.gradle, fabric.mod.json, the 3 smoke scripts, `live-model-session.py`, and the docs above.

### alreadyDone
Issue #13 was partly done by waves 1-3: the Journal tab already had newest-first paging (20 per page), the King selector, text/category/importance/day/citizen filters, a scrolling list, tooltips for cut lines and click-to-open full text. Provider errors and exhausted budgets were already journaled. Every audit finding (skin cache, rate limit, field editor, state leak, AdminView nulls, data generator, duplicated smoke helpers) was still present in 02d6bae.

### notDone
- **"All Kings" console view:** not added. The console shows one King at a time through the existing selector, which the issue's "useful King filtering" wording allows.
- **Provider status in the console:** no new events. Existing `llm_error` and `provider_budget_exhausted` events show there, and the Dashboard keeps its per-King health line.
- **"Health to chat" button:** the Providers tab still sends provider health to chat, as before.
- **Adaptive skin cache:** the cache is fixed at 1024 rather than resizing with the population (noted in a `shortcut:` comment).
- **Other chat lines:** law, tax and trade messages to individual players (LawEnforcement, CivicDaily, PlayerPolicies) are unchanged. They are replies to one player, not broadcasts.
- **Server-side `[redacted]` check:** the server does not reject a `[redacted]` endpoint; only the client refuses to send one.

### hooksNeeded
None.

### verifyLater
- **Journal console:** in a running client, open `/sovereignty panel`, go to Journal and check that entries wrap, colors match the event types, the mouse wheel scrolls, clicking an entry opens its full text, and paging and filters still work. Check at GUI scale 4 too.
- **King speech:** make a King speak a message over 120 characters. It should show as one `[king]` line in the King's color with `...`, the hover should show the full text, and the Journal should have a `king_message` entry. The same public line again within 5 minutes should not appear in chat.
- **Other chat lines:** walk into a claim and expect one "Entering <id>." line with the laws on hover over `[details]`. Check the proclamation and citizen `send_message` formats.
- **Panel under lag:** under server lag (or clicking Next then Prev quickly), the panel should not get stuck on "Loading...".
- **Field editor:** save qwen3, then save llama3.2 back; the second save should be sent. A value the server rejects should not look saved after reopening. Saving an endpoint shown as `[redacted]` should send nothing.
- **Server switch:** leave server A, join server B, open the panel; nothing from A should show, and King IDs should be B's. With King south selected, click Enable twice; the selection should stay on south.
- **Skins:** with a few hundred citizens in view, skins should not flicker and the log should have no skin-load warnings.
- **Smoke scripts:** run all three `server-smoke*.sh` and `live-model-session.py`, on Windows Git Bash and in CI. The `pwd -W` Windows path and the `smoke_common` import are untested at runtime.
- **Data generator removal:** confirm the client still starts.

### risks
- **Merge conflicts:** likely in fabric.mod.json, where the Mod Menu agent adds an entrypoint next to the removed `fabric-datagen` line. Also in the SovereigntyGame import block, and with any other branch that calls the deleted `SovereigntyGame.broadcast(String)` (a one-line switch to `KingdomChat.broadcast`).
- **King prompt:** King messages are now journaled, so each King sees its own recent messages among its routine recent events. That adds some prompt text.
- **Request retry:** if the server rejects a request as invalid, the client's single retry makes that chat error appear twice.
- **Field editor after Save:** the editor keeps showing its original values when paged or resized until it is reopened.
- **Smoke scripts:** they are only syntax-checked; a runtime import or path problem would first show in the test pass or in CI.
- **Hover text:** hover detail only appears in vanilla chat, not in the server console log.

## feature/w3b-identity-diplomacy

### summary
I branched from 02d6bae and made three commits. `gradlew build --offline` passes with 462 tests (455 before; 8 added, 1 removed). Nothing was run in a server or client.

**Already done in waves 1-3:**
- Kings could already set stances through `government.relationships`.
- The player ledger already records facts the King sees: `harmed_citizen`, `harmed_king`, `stole`, `took_items`, `donated`, `traded` and `betrayed`.
- Treaty violations and broken treaties were already logged.
- Arrows and thrown potions were already blamed on their shooter or thrower, because the damage source names them.
- Identity already had the kingdom name, colours, emblem, banner design with `loom_banner`/`place_banner`, districts and settlement names. `citizenNames` already let the King name citizens.

**Unify the overlaps (commit 3809750):**
- The `foreign` sanctions list is now the only embargo list. `TradeLog.sanctioned` checks both directions and is used by the `trade` primitive in SovereigntyGame, by DealsHandler and by DeliverToKingAction. The player trade path in PlayerPolicies uses it too.
- `economy.embargo` is now rejected with a message telling the King to use `foreign.sanction`/`lift`.
- Old saves: `LegacySanctions.migrate`, called from `WorldStateStore.parse`, moves any saved embargo list into the sanctions. The old field is then cleared so it is not written again. Anything over the 64-sanction limit is dropped with a log warning.
- `scout` now does everything `reconnoiter` did: it fills both the military intel list and the per-kingdom reconnaissance reports (King in sight, containers and beds inside a foreign claim). `ReconnoiterAction` and its primitive entry are deleted.
- "Armed" in `scout` now means holding a weapon, not holding any item.

**#11, stances from events (commit ce187b2):**
- A relationship can be `{"stance":"hostile","reason":"..."}` (reason up to 160 characters) as well as a bare stance. `StanceOrder` validates it; `KingDecision` and `GovernmentPlan` use it.
- `StanceChanges.record` is a one-line hook in DecisionExecutor. Every change journals a `stance` event like "king:b neutral -> hostile (reason)" and adds it to a "your stance changes" list in the foreign-affairs observation.
- New stance `wary`: it behaves like `neutral` and only records distrust. It is accepted by the `relation` condition and the prompt.
- New `Culprit.of(DamageSource)` blames a tamed animal's attack on its owner. Lit TNT counts against whoever lit it. It is used in both damage hooks and the kill hook.
- `DiplomacyWatch` records the first attack each day between two kingdoms' people for both kingdoms ("attacks between kingdoms"). The victim gets a `foreign_attack` journal entry and an early review.
- No scores anywhere; hostility settings and treaty enforcement are untouched.

**#15, names and identity (commit 97ebead):**
- `PersonalNames` gives every citizen and King a readable default name derived from its UUID (about 4,600 combinations), so it stays the same across reloads without being stored. A name the King gives always wins.
- `citizenNames` now accepts the key `"king"` (or the King's own UUID) for the King's name, through `KingNames`.
- Succession: heirs and usurpers keep their names; a deposed King keeps its name as a citizen; a newly spawned King gets its own default name (one-line reset in SovereigntyGame).
- Name tags are now `AS King <name> [<realm>] #<generation>` and `AS <title> <name> [<realm>]`, with no UUID fragment. The "AS " / "AS King " prefixes are kept; `AppearanceSync` rewrites old tags within 40 ticks.
- `identity.customs`: up to 6 entries of up to 100 characters for traditions or traits.
- Where names and customs show:
  - **King's view:** its identity summary, plus a citizen-names section with its own and every citizen's name, marked `(default)` until chosen.
  - **Admin panel:** citizen rows titled by name with the UUID kept as a field, the King's name in the population row, the identity in the government row.
  - **Players' `/kingdom screen`:** the King's name, the banner design and the customs.
- Kingdom identity is kept through succession. Old saves without `customs` load.

**Files:**
- New: `diplomacy/StanceOrder.java`, `diplomacy/StanceChanges.java`, `identity/PersonalNames.java`, `world/diplomacy/Culprit.java`, `world/diplomacy/LegacySanctions.java`, `world/identity/KingNames.java`, `src/test/.../IdentityDiplomacyWave3bTest.java`.
- Deleted: `world/diplomacy/ReconnoiterAction.java`.
- Changed in my areas: ForeignAffairs, ForeignField, EconomyRecords, EconomyField, EconomyHandler, TradeLog, DealsHandler, DeliverToKingAction, LogisticsObservation, ScoutAction, DiplomacyWatch, KingdomIdentity, IdentityField, CitizenNamesField, NameTags, CitizenNamesHandler, CitizenNamesObservation, AppearanceSync.
- Small hooks in shared files: SovereigntyGame (trade check, damage hook, King name tags), DecisionExecutor (1 line), KingdomState (comment only), PrimitiveCatalog, ActionRegistry, Government, GovernmentPlan, KingDecision, KingPrompt, ConditionCatalog, PlayerPolicies, PlayerInteractions, PlayerView, CivicDaily, CitizenRows, CivilizationRows, WorldStateStore.
- Docs: DIPLOMACY, APPEARANCE, ECONOMY, WARFARE, BEHAVIORS, RESUME_STATE.
- Tests updated: LogisticsEconomyWave3Test, IdentityAppearanceTest, IdentityWave3Test, PlayersDiplomacyWave3Test.

### alreadyDone
Waves 1-3 already covered:
- Stance setting through `government.relationships`.
- Player-ledger facts: `harmed_citizen`/`harmed_king`, `stole`, `took_items`, `donated`, `traded`, `betrayed`.
- Treaty violation and broken-treaty logs; missed deal deliveries logged as breaches.
- Blaming projectiles and thrown potions on their shooter or thrower (through the damage source).
- Plunder journaled for both kingdoms.
- Kingdom identity (name, colours, emblem, banner design with `loom_banner`/`place_banner`, districts, settlement names) and King-given citizen names.
- Hostility, protection and treaty enforcement.

### notDone
- Harm with no attributable cause (lava or fire someone placed earlier, fall damage) is still recorded as an environmental hazard; the server has no owner to blame.
- The `harmed_*` facts in the player ledger still have no detail saying how the harm was done (for example "by arrow" or "by wolf").
- `CivicAuthority`'s player-kills-player handler still uses the raw damage source, so a pet killing a player is not blamed on its owner there. That file is outside my area.
- No separate "ruler traits" field: traits of the ruler go in `customs`.
- Default names ignore the King's `citizenNaming` style; the King applies its style by naming citizens itself.
- I did not add a compatibility alias for `reconnoiter`, because it only existed in unreleased wave-3 builds.
- The advisor was rate-limited, so this has had no second review.

### hooksNeeded
None beyond what is committed. The small hooks are in SovereigntyGame, DecisionExecutor, WorldStateStore, PrimitiveCatalog and ActionRegistry; review them at merge time.

### verifyLater
In the game test pass:
1. **Arrow:** shoot a citizen as a player. The King's player-records section should show `harmed_citizen` for you and a `damage` journal line naming you.
2. **Pet:** tame a wolf and let it hit a citizen. It should be recorded against you, not "Wolf". Repeat with TNT you lit.
3. **Kingdom attacks:** have two kingdoms' citizens fight. Both foreign-affairs sections should show one "attacks between kingdoms" line per day, and the victim should get a `foreign_attack` journal entry and an early review.
4. **Stance with reason:** a decision with `{"stance":"wary","reason":"..."}` should produce a `stance` journal entry with the reason and a "your stance changes" line; the `relation` condition should accept `wary`.
5. **Sanctions:**
   - Load a save from an earlier wave-3 build that has `economy.embargo`. It should become `foreign.sanctions`, and the saved file should no longer contain `embargo`.
   - With king A sanctioning king B, trade, deals and deliveries should fail in both directions, and a sanctioned player's chat `trade` should be refused.
   - `economy.embargo` in a decision should be rejected with the message pointing to `foreign`.
6. **Scout:** a citizen running `scout` inside a foreign claim should update both the military intel list and the reconnaissance section (King position, containers and beds). `reconnoiter` should be rejected as an unknown primitive.
7. **Name tags:** they should read `AS King <name> [<realm>] #<generation>` and `AS <title> <name> [<realm>]`, and old tags with a UUID fragment should be rewritten within about 2 seconds. The client role styling (royal/commoner) should still work.
8. **Names in the panels:** `citizenNames {"king":"Edmund"}` should rename the King's tag, admin population row and `/kingdom screen`. Check succession: an heir keeps its name, a newly spawned King gets a fresh default, and a deposed King keeps its name as a citizen.
9. **Customs:** identity customs should appear in the admin government row and on `/kingdom screen` together with the banner.

### risks
- **Merge conflicts:** small edits in shared files may conflict with other branches: SovereigntyGame (trade case, damage hook, King name-tag calls), DecisionExecutor (1 line), KingPrompt (relationships example and stance list, which the prompt-compaction work will also touch), KingDecision relationships validation, PrimitiveCatalog (scout text, reconnoiter removed) and ActionRegistry.
- **Name tag format changed:** the UUID fragment is gone. The server and the client mixin only check the "AS " / "AS King " prefix, but anything external that parsed the old tag would break.
- **Names can collide:** two citizens can share a default name. The admin panel keeps the UUID as a field, and the King still refers to citizens by UUID.
- **Sanction overflow:** if an old save's embargo plus its existing sanctions exceed 64, the extra entries are dropped with only a log warning.
- **Sanctions now block more:** they used to stop only the other side's `trade`; now they also block deals and deliveries in both directions. That is intended, but it changes behaviour for wave-3 saves that used sanctions.
- **Scout counts fewer armed people:** "armed" now means holding a weapon, so scout reports show fewer armed people than before.
- **Unverified in game:** none of the Minecraft-side code (damage attribution, incident recording, scout merge, name tags, admin and player views) has run in a game; only the Minecraft-free logic is unit-tested.

## feature/w3b-audit-core

### summary
I fixed the core-file audit items on branch feature/w3b-audit-core, cut from 02d6bae, in 4 commits. `gradlew build --offline` passes with 462 tests, 0 failures (455 before plus 7 new in AuditCoreTest). Nothing has been tested in game.

Per item (all paths under src/main/java/com/swishhyy/artificialsovereignty/):

- **#1 Admin permission level:** every COMMANDS_MODERATOR check is now COMMANDS_GAMEMASTER (level 2). That covers SovereigntyCommands, AdminCommands, ProviderCommands and the panel request check in SovereigntyGame.onAdminRequest. `/sovereignty status` now needs level 2 too. A test fails the build if COMMANDS_MODERATOR appears anywhere in src/main, so it also catches other agents' new commands at merge.
- **#2 Chat spending the budget:** wave 3 already had a per-player setting (players.json `kingChatCooldownSeconds`, checked in PlayerDesk.mayAskKing), but it defaulted to 0, meaning no limit. The default is now 60 seconds. `leave` from a non-member and `join` from an existing member now return early with no event or save. A repeated `apply` (also reached by `join` in invitation mode) now does nothing instead of writing an event, saving and pulling the review forward (CivicCommands).
- **#3 Death loses items:** new world/CitizenRemains takes the 8-slot inventory and any equipment vanilla did not drop off the villager first, then spawns the items, so nothing is duplicated. Curse of Vanishing items still vanish. This runs from onDeath.
- **#4 Removal without death:** a ServerEntityEvents.ENTITY_UNLOAD hook handles a managed villager whose removal reason `shouldDestroy()` (for example lightning turning it into a witch, or a discard) the same way as a death: succession or citizen removal, plus its items. The items drop on the next tick, because spawning entities inside the removal callback is not safe. Unloading, changing dimension and server stop never count. I checked that the mod never discards and re-creates a villager itself.
- **#7 Prompt truncation:** new KingDecision.MAX_OBJECTIVE_CHARS (500) and MAX_MEMORY_CHARS (2500) are used by validation, DecisionExecutor, Succession.MAX_MEMORY and the review prompt.
- **#8 Journal page:** wave 3 already reads eventMemory in AdminSnapshotBuilder and CivilizationRows. I deleted the dead KingdomState.history field and its resets in Succession and Realignment; Gson ignores the old key in existing saves.
- **#9 Failures pulling reviews forward:** new world/ReviewPacing, with a test. Action failures and finished behaviors pull the review in no sooner than 2400 ticks (two minutes) after the King's last request. Other pull-ins are unchanged.
- **#10 CLI timeout:** the process's descendants are killed before the process itself.
- **#14 Denied membership:** `join` is refused for a denied player before any fee is taken (CivicCommands.join, plus a check in PlayerPolicies). `leave` now only removes "member".
- **#16 Friendly-fire scan:** mayAttack finds a villager's kingdom with one lookup in the `managed` map instead of scanning every worker list.
- **#17 Config edits during a request:** a King whose reply is dropped has nextReviewTick set to 0, so it reviews at the next pass. The request budget is no longer reset on config edits; in-flight requests release their slot when they finish, and only a world start resets it.

Appendix:
- **Upkeep 7-day cap:** new economy/UpkeepReckoning, with tests. It now really caps: at most 7 days are charged, older unpaid days are forgiven, and lastUpkeepDay is set to today.
- **Failed diplomacy in a decision:** now writes a `diplomacy_undelivered` event.
- **`assignments` vs `assign`:** restating a citizen's running template now keeps its args and progress. A finished citizen restarts with its args kept. Unknown templates already produced `assignment_skipped` (wave 3).
- **Two donation paths:** the private held-stack donate was deleted. Bare `donate` now builds `<item> <count>` and goes through PlayerCounter.donate, so spectators are refused there too.
- **ModConfiguration.validate NPEs:** missing fields, a null provider, deathPolicy or communication, and an endpoint without a scheme now give a validation error.
- **Looser primary validation:** new config/ProviderBindings holds the environment-variable-name check and the 1-32 argument CLI check. Both config.json Kings and providers.json fallbacks use it.
- **PopulationEconomy dead methods:** netDailyBread and canRecruit are deleted, along with their asserts in FoundationTest.

Docs updated: ADMIN_GUIDE, ARCHITECTURE (marked not yet tested in game), BEHAVIORS, CONFIGURATION, MEMORY, PERFORMANCE, PLAYER_GUIDE, PROVIDERS.

Files touched beyond the owned list, each with small edits: AdminCommands, ProviderCommands, world/governance/CivicCommands, succession/Succession, succession/Realignment, llm/KingDecision, llm/ProviderSettings, players/PlayerSettings, and the FoundationTest and PlayersDiplomacyWave3Test tests.

### alreadyDone
Already covered by waves 1-3 before this work:
- #8: the admin Journal and dashboard already read eventMemory; only the dead history field was left.
- #2: the per-player chat cooldown setting already existed (defaulted to 0).
- An unknown template in assignments already logged assignment_skipped.
- #5: FriendlyFireGuard is already registered, in another agent's file and not touched here.

### notDone
Not done, outside this key or deliberately skipped:
- **Guaranteed main-hand drop:** audit #3 also suggests setGuaranteedDrop in WorldActions.equip, SelectToolAction and the ArmorActions comment. Those files are not mine. The CitizenRemains death hook already covers held items.
- **Crash-rollback dangling UUIDs** (#4 case 2, moving state saves to the world-save hook) and existing saves already frozen by an earlier witch conversion are not addressed.
- **Unknown citizen UUIDs** in `assignments` are still ignored silently.
- **Petitions:** a withdraw-and-refile loop can still pull reviews forward. Petitions are capped per player but not rate-limited.
- **Spawn and settlement** (#18) were left to the spawning agent. #5, #6, #11-#13, #15 and #19-#20 are in files owned by other agents.
- **No unit tests** cover join/leave/denied, restated assignments, the #17 invalidation, or the death and removal drops. These need Minecraft or a GameTest.

### hooksNeeded
none

### verifyLater
Checks for the game test pass:
1. A level-1 op is refused on `/sovereignty status`, `panel`, panel page clicks, `provider test` and `configure`. A level-2 op is allowed. The console and the smoke scripts still work.
2. `/kill` a citizen and a King that carry items in their inventory and hand: the items drop once, with no duplicates. Under succession the King's treasury lands on the ground.
3. Summon lightning on a managed villager: it becomes a witch, a `king_death` or `citizen_death` event is logged with the "removed from the world" text, its items drop on the next tick, and succession or recruitment continues.
4. Changing dimension, chunk unloading and a server stop never trigger removal.
5. Repeat `@king hi` within 60 s: the second message gets "Wait Ns". `@king leave` as a non-member and a repeated `@king apply` add no events.
6. A King marks a player denied: `@king join` is refused and no fee is taken; `@king leave` keeps the denial.
7. Change a setting while a request is in flight: the King reviews again within about a pass, and `/sovereignty perf` shows pending requests within the configured concurrency.
8. A citizen running a template that keeps failing: the King's request rate stays at about one per 2 minutes or slower.
9. A config.json with a pasted key in apiKeyEnvironmentVariable, or a missing deathPolicy, gives a clean "Cannot load" error instead of an NPE.
10. A CLI King with a wrapper that times out leaves no child processes running.
11. The review prompt shows the full 2500-character memory.

### risks
Risks to know before merging:
- **Merge conflicts likely:** SovereigntyGame, DecisionExecutor and PlayerPolicies changed in several places. Other agents' new COMMANDS_MODERATOR uses will fail the new guard test at merge, which is intended.
- **Upkeep:** forgiving unpaid days beyond 7 is a gameplay choice (the audit offered dropping the cap or documenting it). It is easy to reverse in UpkeepReckoning.
- **Chat cooldown on existing servers:** a players.json created earlier keeps `kingChatCooldownSeconds: 0`, so #2 stays open there until an admin edits it (documented). mayAskKing stamps the cooldown before request() can refuse, so a message refused as "busy" still costs the player 60 seconds.
- **Stricter validation can stop loading:** an existing config.json with a non-variable-name apiKeyEnvironmentVariable, a bad cliCommand, or an endpoint without a scheme will now fail to load (refused, never reset) and must be fixed by hand.
- **Removal hook depends on unverified behaviour:** it assumes Fabric's ENTITY_UNLOAD fires on permanent removal with getRemovalReason() set. That and the AFTER_DEATH timing relative to vanilla drops were not checked in game. If the event does not fire on removal, #4 stays unfixed, though nothing is duplicated.
- **Restated assignments:** restating a running template in `assignments` no longer restarts it; a King must use `assign` or republish the template to restart.
- **CLI kill limit:** descendants are only killed while the wrapper process is still alive.

## feature/w3b-modmenu

### summary
I added an optional Mod Menu integration, so the mod now has a Configure button. The build passes with 463 tests (455 before plus 8 new). Nothing has been run in a game.

**Mod Menu dependency**
- The newest Mod Menu for Minecraft 26.4 on the Terraformers maven is `22.0.0-rc.3`, a release candidate. It is the first version that requires 26.4; 21.0.3 is for 26.3.
- In `build.gradle` it is `clientCompileOnly` with `transitive = false`, and the repository only serves `com.terraformersmc`. The version is set in `gradle.properties`.
- `fabric.mod.json` lists it under `suggests` (not `depends`) and adds the `modmenu` entrypoint. A grep confirms `client/modmenu/ModMenuIntegration` is the only class that references Mod Menu, and Mod Menu is not bundled into the built jar.

**On the title screen (no world open)** the screen edits this installation's own config files. It has the eight pages you asked for: General, AI Providers, AI Settings, Kingdoms, World, Performance, Gameplay and Diagnostics.
- Kings can be added, removed, enabled and configured. Booleans and fixed-choice fields (provider, death policy, communication, membership) are toggle buttons; tooltips show each default.
- Edits stay in a draft until Save. Save checks every changed file with that file's own validation and writes nothing if any of them is invalid; the reason shows at the bottom. Text that can't be read (letters in a number field) turns red and never enters the draft.
- Cancel discards the draft. Reset to Defaults resets the page's single values in the draft and keeps Kings, lists and maps.
- A file that fails to load is shown with its error and is never rewritten.
- It reuses the existing config system (`SettingsScopes`, `SettingsFile`) rather than adding a new one. Seven files the operator panel doesn't offer (updates, dimensions, navigation, construction, economy, farming, warfare) are declared only in the new editor, so the operator panel is unchanged.
- The new logic is in `world/admin/LocalSettingsDraft` and `world/admin/SettingsCategory`, with tests in `LocalSettingsDraftTest`.

**API keys:** the config still stores only the environment variable name. A value that doesn't look like a variable name, such as a pasted key, is rejected and never written. The screen shows only whether the variable is set on your machine, never its value.

**Test connection and Discover models:** these already existed for in-world commands (`ModelList`, `InferenceClient.listModels`, `/sovereignty provider <king> test`), and the screen reuses them. They ask the King's configured endpoint for its model list, with a 10-second timeout, off the render thread. Results from a closed screen are ignored. Picking a discovered model sets it in the draft. Model-list parsing already had tests.

**Inside a world (singleplayer or multiplayer)** the screen doesn't edit files or show any server values, because the running server would overwrite them. It explains this and offers an "Open operator panel" button, which sends `/sovereignty panel` through the existing permission-checked panel. Mod Menu classes only load on the client, so a dedicated server never touches them.

**Docs:** new "Mod Menu configuration screen" section in `docs/CONFIGURATION.md`, plus short mentions in `README.md` and `docs/ADMIN_GUIDE.md`. All say it is untested in game and built against a release candidate.

Files touched: `build.gradle`, `gradle.properties`, `src/main/resources/fabric.mod.json`, `README.md`, `docs/CONFIGURATION.md`, `docs/ADMIN_GUIDE.md`. New files: `src/client/java/com/swishhyy/artificialsovereignty/client/modmenu/ModMenuIntegration.java`; `SovereigntyConfigScreen.java`, `ServerSettingsNoticeScreen.java` and `ModelPickerScreen.java` in `src/client/java/com/swishhyy/artificialsovereignty/client/config/`; `LocalSettingsDraft.java` and `SettingsCategory.java` in `src/main/java/com/swishhyy/artificialsovereignty/world/admin/`; `src/test/java/com/swishhyy/artificialsovereignty/LocalSettingsDraftTest.java`.

### alreadyDone
Before this branch, model-list parsing (`ModelList`, already tested), model discovery against the configured endpoint (`InferenceClient.listModels`), the `/sovereignty provider <king> test` and model commands, the operator panel with redacted set/unset key display, and `SettingsScopes`/`SettingsFile` validation already existed. The new screen reuses them.

### notDone
- **Editing in a world:** the screen only points to the operator panel. It has no in-world editor of its own, so a singleplayer world with cheats off can't use it.
- **Lists and maps:** CLI commands, starting items, protected areas, fallbacks and prices stay file-only. King IDs can't be renamed.
- **Mod Menu in the dev client:** I did not add Mod Menu to the dev client's runtime, so you'll need to test with your real Mod Menu install.
- **Status files:** I did not update `RESUME_STATE.md`, to avoid merge conflicts with the other agents.

### hooksNeeded
None. No edits to SovereigntyGame, WorldActions, DecisionExecutor, KingdomState, PrimitiveCatalog, DecisionFields, ModConfiguration or SettingsScopes; no registry names added.

### verifyLater
In the game test pass, with Mod Menu 22.x on 26.4:
1. Confirm the Configure button appears, and that the game still starts with Mod Menu removed.
2. On the title screen, open Configure and check every page fits at several GUI scales, the tabs wrap, and paging works.
3. Type a bad value (letters in a number field, or maxVillagersPerKing above maxTotalVillagers) and confirm the field turns red or the error shows, and Save writes nothing.
4. Add a King, remove a King and toggle enabled, then Save and check `config/artificial-sovereignty/config.json`.
5. Set apiKeyEnvironmentVariable to something that looks like a key and confirm Save refuses it. Diagnostics should show set/unset only.
6. With Ollama running, Test connection and Discover models should list qwen3:8b; pick it and check the model field. Stop Ollama and confirm the test fails within about 10 seconds without freezing the game.
7. Start a singleplayer world and confirm the saved values are in force.
8. In a world, Configure should show the notice; Open operator panel should open the panel as an operator, and do nothing useful otherwise.
9. Start a dedicated server and check that no client class loads.

### risks
- **Untested:** Mod Menu `22.0.0-rc.3` is a release candidate, and none of the screens have been opened in a real client.
- **Per-King overrides:** Save doesn't check edits against `king-overrides.json`. If edited succession or player settings conflict with an override, the error only shows at world start ("previous settings kept").
- **Opening the screen writes files:** it creates any missing settings files with defaults (as the server does) and migrates old ones.
- **Test connection is a model listing,** not a real request to the model. An OpenAI-compatible server without a /models route fails the test even if chat works. CLI Kings can't be tested from this screen.
- **Removing a King** leaves its saved kingdom state in existing worlds. The tooltip and docs say so.
- **Stale world check:** the screen decides "world open" from `minecraft.level` and `getSingleplayerServer()`. If the integrated server is still shutting down, it shows the notice instead of the editor.

## feature/w3b-audit-actions

### summary
All the world-action and item-transaction audit findings are fixed on branch feature/w3b-audit-actions (7 commits, not pushed). I checked each finding against the wave-3 code first, and every one still reproduced. `gradlew build` passes with 464 unit tests (455 before plus 9 new). Nothing was run in a server or client.

What I did per item:
- **#5 arrows:** Wave 3's FriendlyFireGuard only cancelled damage to the shooter's own or allied kingdom. Players, neutral kingdoms' citizens and anyone in a protected area could still be hit. Now `Engagement.shoot` registers each arrow with `FriendlyFireGuard.track(arrow, context.mayAttack())`, and the guard cancels arrow damage to anyone the shooter's kingdom may not attack. With friendlyFire on, own and allied citizens can still be hit. I did not need to touch SovereigntyGame.
- **#6 malformed IDs:** `GatheringSupport.id` and the WorldActions `id` helper now go through `RegistryIds.id`, which uses tryParse and throws IllegalArgumentException. A bad ID like "Stone" now fails one step with a reason instead of ending the citizen's whole behavior.
- **#11 trades:** When the buyer is a player, `Barter.exchange` now runs `InventoryExchange.execute`, which refuses goods landing outside the 36 main slots. Trades between two villagers are unchanged.
- **#12 collect_items:** Only items where `mayEdit` allows are picked up. If the only matching drops are still under pickup delay, the step keeps running and waits instead of failing.
- **#13 light_portal:** Every block of the opening is checked before the citizen walks or spends the igniter.
- **#19 build_project:** Positions the kingdom may not edit are skipped and counted in the failure reason. A new `BuildOrder` class puts positions whose block the builder already carries first, then lowest layer.
- **Stale build index:** A new saved field `CitizenState.blueprintKey` ties the build progress to the build's arguments and anchor, and `assign()` clears it.
- **Double chest:** `StorageAccess.containerAt` returns the combined 54-slot chest when the other half is loaded. Registered storage and `transfer_items` both use it. I also changed `DepartmentBudget` to match either half, otherwise the unregistered half would have bypassed department budgets.
- **use_portal:** `Portals.nearest` now only reads block by block in chunk sections whose palette can hold a portal block. I did not use the audit's POI suggestion because the POI index only covers nether portals and would drop end and configured portals.
- **#20 tests:** New tests cover ItemExchange, the Barter player exchange, BuildOrder (including the reservation it leads to), build progress keys and malformed IDs.

Docs updated: BEHAVIORS, WARFARE, DIMENSIONS, CONSTRUCTION, ECONOMY, PLAYER_GUIDE, and a status section at the end of docs/development/AUDIT_2026-12-19.md.

### alreadyDone
Wave 3 had only part of #5: FriendlyFireGuard (ALLOW_DAMAGE) cancels damage to the attacker's own or allied kingdom. Before, it let through damage to players, neutral kingdoms' citizens and anyone in a protected area; the new arrow tracking now cancels citizen arrow damage to all of these. None of the other items was covered by waves 1-3.

### notDone
- **Tests for PhysicalInventory, FurnaceWork's slot code and InventoryExchange:** I tried bootstrapping Minecraft in a test. Bootstrap starts, but `new ItemStack` fails with "Components not bound yet", because item components need the data registries of a running server. These remain covered only by the game test pass.
- **Other `Identifier.parse` calls outside my files:** SitesHandler, FarmProductionSection, FoodUpkeep and SovereigntyGame's starting supplies still use it. I left them to their owners.
- **Thrown potions:** they are not covered by the new arrow check.
- **light_portal smoke-test marker:** the `known_bug` in scripts/server-smoke-wave2.sh:233 (the lighter walks into the new portal and vanilla carries it to the nether) is a different problem. This branch does not fix it.
- **Commit grouping:** the one-line WorldActions ID change landed in commit dd90bc7 instead of 69868d1.

### hooksNeeded
SovereigntyGame needs one fix that I left alone (another agent owns the file). In `mayEdit` (about lines 1043-1047), the second `if` returns false whenever `!inClaim(state, level, position)`. That means the `ForeignEdits.allows(...)` branch in the first `if` can never allow anything, so dimensions.json foreign edits (outposts in other dimensions, end portal frames) are refused. Since collect_items now also depends on mayEdit, it is refused there too. Suggested fix: remove `!inClaim(...)` from the second `if`, keeping its `allowWorldEdits` and `WorldAccessSettings` checks.

Optional cleanup: make the private `SovereigntyGame.mayAttack` find the victim's kingdom with the `managed` map instead of looping over every worker list. The audit flags this as a speed issue; it is not needed for the arrow fix.

### verifyLater
In the game test pass:
1. **Arrows:** a citizen archer shoots at a hostile mob with an allied or neutral player, a creative player and a squadmate standing about 1 block from the target. Bystanders take no arrow damage and the mob does.
2. **Bad ID:** a template with mine_block block="Stone" fails that one state and takes its onFailure branch. The citizen does not stop for good.
3. **Trade:** a player with all 36 main slots full runs `trade <offer>`. It fails, nothing moves and the armor slots are untouched. With room, the goods land in the main slots.
4. **collect_items:**
   - A player dies inside a protected area and a citizen runs collect_items nearby. Nothing is taken.
   - Shear followed by collect_items still collects the wool (it waits out the pickup delay).
5. **light_portal:** an obsidian frame straddling the claim or protected-area edge is refused and the flint and steel is not used.
6. **build_project:**
   - A project overlapping spawn protection builds every other position, then fails with a reason naming the skipped count.
   - A builder carrying 64 oak_planks places planks even when the lowest open position needs glass that is not in storage.
7. **build primitive:** a state that times out partway through building a hut, followed by building a wall elsewhere, starts the wall at its first block.
8. **Double chest:**
   - Register storage at one half of a double chest. inventory_storage counts all 54 slots and haul fills the second half.
   - transfer_items at the unregistered half is limited by the department budget.
9. **use_portal:** behaves as before near a lit nether portal and an end portal, and a failing search causes no TPS spike.

### risks
- **collect_items finds nothing outside the claim.** It now needs mayEdit, so it picks up nothing anywhere when allowWorldEdits is off, and nothing outside the King's claim. Combined with the SovereigntyGame bug in hooksNeeded, nether expeditions and piglin bartering can no longer gather drops. This is documented in DIMENSIONS.md.
- **Waiting on undroppable items.** An item that can never be picked up (vanilla's never-pickup delay) makes collect_items wait until the runtime's step cap, then fail.
- **Arrows reloaded mid-flight.** An arrow whose chunk unloads and reloads while it is flying is no longer tracked and only gets the old friendly-fire check (marked with a shortcut comment).
- **Who arrows now spare.** A stray citizen arrow now deals no damage to anything mayAttack refuses, including animals and golems.
- **Double chest edges:**
  - The other half is used even if it lies across a claim edge.
  - Registering both halves under two names counts the same items twice.
  - On older saves, the first count may log the other half's contents once as a change made outside logistics.
- **Build order:** a builder now places blocks it carries before lower blocks of other materials. Each position must still be supported, but the layer order is looser than before.
- **Older saves:** they have no blueprintKey, so a build in progress restarts its index at 0 once. Placed blocks are skipped, so nothing is placed twice.
- **Files outside my list:** I edited CitizenState (one field, one method, one line in assign) and DepartmentBudget (either-half match), so expect possible merge overlap with whoever owns those.

## feature/w3b-prompt

### summary
Both items are done on feature/w3b-prompt, cut from 02d6bae. `gradlew build --offline` passes with 469 tests (455 before, 14 new). Nothing was run in a server, client or real model.

**(1) Prompt size**
- **Before and after:** the system prompt went from 56,929 to 14,098 characters. Before, primitives took 27,601, decision fields 22,797 and the recipe table 2,536.
- **What the prompt holds now:** the existing parts are unchanged (base JSON shape, core rules, the live-query list, admin rule values). The large references became one-line index entries:
  - each of the 118 primitives with a summary taken from the start of its full text, cut to 56 characters (`KingReference.SUMMARY_CHARACTERS`);
  - one line of all condition names;
  - each optional field with its JSON shape: its top-level keys, `list of {keys}`, or `name → {keys}` for maps keyed by names the King chooses;
  - a line naming the items `craft item=` accepts.
- **Full detail on demand:** new `llm/KingReference` answers knowledge queries `primitive:NAME` (full text plus the publish-time checks, from a new `ArgumentRule.describe()`), `field:NAME` (not case-sensitive, since terms arrive lower-cased) and `condition:NAME`. `primitive:craft` adds the basic recipe inputs.
  - The routing is a small hook in `DecisionExecutor`.
  - The full texts stay in `PrimitiveCatalog` and `DecisionFields`, which docs and tests still use.
- **Craft list kept:** `craft item=` only resolves through `SurvivalRecipes`, so dropping the recipe table would have broken it. The item names stay in the prompt.
- **Pointers added:** prompt lines point to `primitive:trade` for top-level `offers` and to `primitive:barter_piglin` for the other-dimension rules, because those facts only live inside those two entries.
- **Rejected decisions:** they still name the field and give an example. The correction message now also tells the King to leave an unclear part out and send a `field:`/`primitive:` query.
- **Knowledge notes (new `knowledge/KnowledgeNotes`):** answers that overflow the 5,000-character notes are no longer cut mid-way.
  - Answers that don't fit after earlier ones are listed as "Not answered for length".
  - A single answer longer than the whole budget is clipped with a marker.
- **Observation budget:**
  - New `providers.json` setting `maxObservationSectionCharacters`, default 12,000, valid 2,000 to 1,000,000. An overload keeps the old 13-argument constructor compiling.
  - `ObservationBudget` (pure, unit-tested) trims or drops the lowest-priority sections first, using the priority list in `ObservationPriority`. Sections it doesn't list count as NORMAL.
  - The observation then names what was left out or trimmed. A new `section:LABEL` query (`SectionQuery` plus `ObservationSections.section`) returns that section in full.
  - The admin panel's section view is not budgeted.
- **Tests:** `KingPromptBudgetTest` checks the prompt stays under 16,000 characters and that every primitive, field and condition appears in it. It also covers the reference answers, the observation budget, the jobs section, the notes overflow and the settings validation.
- **Bug fixed along the way:** `lava_nearby`, `mob_nearby` and `in_dimension` were evaluated by the world but missing from `ConditionCatalog`, so any template using them was rejected when published. I added them.

**(2) Issue #12 (jobs)**
- **Already in waves 1-3:** Kings create, edit, retire and assign templates through validated decisions, and the panel showed each citizen's template and state.
- **Missing, now added:**
  - A King-facing `jobs` section in the observation: each job with its holders and their current states, and how many citizens have no job. It is never dropped first.
  - A prompt line defining jobs (behavior templates the King invents) versus blueprints.
  - The panel's Templates page is now labelled "Jobs" (the wire name stays `templates`), and the Citizens row field is now "job".
  - A new Blueprints page (`BlueprintRows`): each design's block count, parts, parameters and material totals.
- **No built-in job list,** in line with the project rules.

**Files touched**
- New: `llm/KingReference`, `knowledge/KnowledgeNotes`, `world/observation/{ObservationBudget, ObservationPriority, SectionQuery, JobsSection}`, `world/admin/BlueprintRows`, and the test `KingPromptBudgetTest`.
- Small hooks in existing files: `KingPrompt`, `CorrectionPrompt`, `ProviderSettings`, `PrimitiveCatalog` (a getter and the craft text), `PrimitiveArguments` (a getter), `ArgumentRule.describe`, `ConditionCatalog` (3 conditions), `DecisionExecutor` (the knowledge loop), `SovereigntyGame` (2 lines), `ObservationSections`, `AdminPage`, `AdminSnapshotBuilder`, `CitizenRows`, the client `SovereigntyScreen`, and `AdminPanelTest`.
- Docs: `BEHAVIORS.md` (reference queries, jobs and blueprints), `PROVIDERS.md` (prompt size, observation budget) and `ADMIN_GUIDE.md` (Jobs and Blueprints pages).

### alreadyDone
Waves 1-3 already let Kings create, edit, retire and assign behavior templates through validated decisions (`behavior`, `templates`, `assignments`, `assign`), and the panel already showed each citizen's template and interpreter state. Blueprints were already reported to the King separately (`building blueprints` ids and a `blueprint materials` section), but the panel never showed them. Before this branch, the prompt had no reference query kinds and the observation had no total budget.

### notDone
- I did not add a per-King override for the observation budget; it is global only.
- The fixed start of the observation (inventory, citizens, reports, memory, government, offers, nearby blocks) is not covered by the new budget. That part also prints government, memberships and generation twice, which I left alone. `maxContextCharacters` still trims the whole request as before.
- Reference answers are not saved to the knowledge ledger, so they don't take up the known-facts space.
- I did not edit RESUME_STATE or IMPLEMENTATION_TRACKER; that's left for you at merge time.

### hooksNeeded
None beyond what's committed. The only shared-file hooks are the `SovereigntyGame` render call (passes `providers.settings().maxObservationSectionCharacters()`) and the `DecisionExecutor` knowledge loop (KingReference, then SectionQuery, then the existing live answers).

### verifyLater
- With qwen3:8b on Ollama, check that a King asks `primitive:NAME` / `field:NAME` and then writes valid states from the answer. Check that the summaries alone are enough to avoid repeated rejections, and that `section:LABEL` returns a section that was left out.
- With many sections active (for example a mature kingdom), confirm the observation ends with "observation budget: left out ..." and stays within about 12k for the sections.
- In the admin panel, check the Jobs tab (it was the Templates tab: graph drawing and the "All jobs" button) and the new Blueprints tab (king selector, material totals). Check the Citizens rows show "job", and that the tab bar now wraps neatly with 10 tabs.
- Publish a template using `check_condition condition=lava_nearby` or `in_dimension` and confirm it is accepted and evaluated.
- `craft item=bread` still works, and `primitive:craft` lists the recipes.

### risks
- **Merge:** the prompt index has about 1,900 characters to spare under the 16k test budget, about 25-30 more primitive or field lines. If other branches push it over, lower `KingReference.SUMMARY_CHARACTERS` (no hand-written list to update).
- **Merge conflicts:** `DecisionExecutor` (knowledge loop rewritten), `ObservationSections` (`render` now takes a budget; a new section registered through the old 3-argument `register` gets NORMAL priority), `ProviderSettings` (new 14th component; the 13-argument overload is kept), and the `AdminPage` enum (BLUEPRINTS added; any exhaustive switch needs the case).
- **Model behaviour:** small models may not use the query mechanism; answers arrive one review later and cost a review cycle. Long field references (up to about 2.3k) mean only 2-3 fit per review's 5,000-character notes.
- **Wording:** summaries are machine-cut, so some are terse (for example "harvest: remembered position or x,y,z.").
- **Unverified:** the 12,000 default observation budget is a guess, not measured against a real model.

## feature/w3b-settlement

### summary
The branch feature/w3b-settlement (from 02d6bae) covers issues #7, #8, #9, #10 and audit item #18. `gradlew build --offline` passes with 471 unit tests (455 before). Nothing was run in a server or client.

**What I did, by item**

- **Spawn code moved:** King spawning, valid ground, starter beds and claim founding now live in `world/settlement/KingFounding`. SovereigntyGame keeps only a small `Host` hook and calls `founding.spawn(...)` and `founding.tickUnfounded(...)`.

- **#9, minimum separation:** new file `settlement.json` with `minKingdomSeparation` (default 256, 0 turns it off). It measures distance between kingdom centers, or to the spawn point of a King that is still scouting. It is enforced on automatic spawns, on `/sovereignty spawn`, and on the King's chosen site. The old "claim radius + 40" and "protected area + 32" checks are kept. When a King cannot be placed, `/sovereignty status` shows `not spawned (last site rejected: <reason>)` and the King waits for a better site.

- **Audit #18, Nether roof:** no automatic spawns in any dimension with a ceiling (`hasCeiling()`). The status line gives that as the reason. Spawn ground must also be open, solid and free of hazards such as lava, fire, magma or cactus.

- **#10, scouting before settling:**
  - New settings `scoutingDays` (default 1 in-game day, 0 turns it off) and `scoutRadius` (default 128).
  - A new King spawns without a claim. A saved `SettlementRecord` holds its spawn point, deadline, chosen site and up to 6 surveyed spots.
  - Each survey is read-only and counts biome, logs, water, stone, surface relief, ground validity and whether another kingdom is too close.
  - New "founding" observation, and a new decision field `"settle":{"x":..,"z":..}`. The site must be within the radius and keep the separation. It is founded once the King stands within 32 blocks of it.
  - When time runs out, the claim is founded where the King stands if valid, otherwise at the spawn point. Starter beds and starting recruits wait for founding.
  - A `settle` that arrives after founding is ignored with a `settle_ignored` event rather than rejecting the whole decision.
  - Old saves have no scouting record and behave exactly as before. Only a brand-new kingdom scouts; a King respawned for an existing kingdom is founded at once, as before.

- **#8, King with zero citizens:**
  - On each housing check the game works out what would stop `recruit`: claim not founded, per-King or total population cap, no valid bed (only where beds are required), or too little bread.
  - New "recruitment" observation, always shown while the King has no citizens. It also states that the King's own `kingBehavior` can use every primitive.
  - A `recruitment_status` event is written only when the blocker changes, so a blocked King adds no events or requests.
  - When recruiting becomes possible for a King with no citizens, it reviews within 40 ticks, and starting recruits that used up their 10 attempts get one more.
  - A failed `recruit` now records the actual blocker instead of a generic message.
  - The King's own behavior already ran, and reviews already happened, without citizens; a King stuck on the old 10-attempt limit was the real dead end.

- **#7, survival:**
  - New "harm and deaths" observation: the last 3 days of harm and deaths, counted by cause. The cause is an entity type (never a player name) or a damage type such as fall or lava.
  - `citizen_death` and `king_death` events now include the cause and position.
  - New condition `hurt_recently` (seconds 1–60), so a behavior can react to a hit without a model request per hit.
  - New knowledge entry "survival" with damage facts.
  - New file `survival.json`. `escapeHazards` (default on): a member in lava, fire or magma walks to the nearest safe spot within 4 blocks.
  - `eatBelowHealth` is off by default (0), so eating when hurt stays the King's decision unless an administrator turns it on. When on, it eats cooked food before bread and never harmful foods.
  - Retreat and defence keep the existing permission rules: protected areas, claims, peace and the player-hostility setting.

**Files**

- New packages:
  - `src/main/java/com/swishhyy/artificialsovereignty/world/settlement/`: `KingFounding`, `SpawnGround`, `SiteSurvey`, `SettlementRecord`, `Separation`, `SettlementSettings`, `SettleField`, `SettleHandler`, `FoundingSection`, `RecruitmentCheck`.
  - `src/main/java/com/swishhyy/artificialsovereignty/world/survival/`: `SurvivalSettings`, `SurvivalLedger`, `SurvivalRecorder`, `SurvivalReflex`, `SurvivalConditions`, `HurtMemory`.
- Tests: `src/test/java/com/swishhyy/artificialsovereignty/SettlementTest.java` and `SurvivalTest.java`.
- Docs: new `docs/SETTLEMENT.md`, which ends with a game-test checklist. Updated `CONFIGURATION.md`, `BEHAVIORS.md`, `ECONOMY.md`, `TESTING.md` and `README.md`.
- Smoke scripts: `server-smoke.sh`, `server-smoke-wave1.sh` and `server-smoke-wave2.sh` now write a `settlement.json` that turns separation and scouting off, because their scenarios place Kings side by side and use their claims immediately.

**How to check it in the game test pass** (full list in `docs/SETTLEMENT.md`)

1. With default settings and two Kings, the second appears at least 256 blocks from the first, and status shows the rejection reason meanwhile.
2. In the Nether with an unspawned King, no King appears on the roof.
3. A new King shows the founding observation; sending `settle` near it founds the claim there. Check status shows `at x,z` and that it survives a restart.
4. Let scouting time run out: the claim is founded, then starter beds and starting recruits follow.
5. Give a King zero citizens and no bread: the blocker appears in the observation and the journal. Add bread and a bed: it reviews within a few seconds.
6. Put a citizen in lava and on magma: it steps out. A template with a `hurt_recently` interrupt to `retreat` reacts to a hit without a model request.

### alreadyDone
- **#7:** wave 3 already had `retreat`, `assess_threat`, `eat`, `treat`, `raise_shield`, `equip_armor`, and the conditions `health_below`, `hostile_nearby`, `alarm`, `dark` and `night`. It also had the threats and injured observations, the cliff check in navigation (`cliffOnLine`, safe drop of 3 blocks), floating in water and lava, and defence permission checks. Starvation is already handled: daily upkeep pays from carried bread.
- **#8:** reviews already ran on schedule with zero citizens. The King's own `kingBehavior` already ran on every kingdom pass. A finished `kingBehavior` already pulled the next review to within 40 ticks. What was missing was seeing the blocker and recovering once the 10 starting-recruit attempts were used up.
- **#9:** only the old "claim radius + 40" check existed. I kept it.
- **#10:** wave 3 had nothing for choosing a site; the King's spawn point simply became its claim center.

### notDone
- #7 "avoid repeated deaths from the same hazard": nothing changes routes away from a place where members died. The King only sees the cause and position in the observation and death events.
- #7 movement safeguards: no new fall protection was added; the existing navigation checks are unchanged.
- The hazard escape only steps to a safe spot within 4 blocks. It does not flee creatures and does nothing if vanilla pathfinding finds no route.
- A behavior that ends with an error (`behavior_error`) still does not trigger an earlier review. That was already the case and I did not change it.
- The `config-examples/` sets have no `settlement.json` or `survival.json`; the defaults apply. The test suite validates every example file, so I left them alone.

### hooksNeeded
Edits to shared files, each a small hook:
- **SovereigntyGame:**
  - Spawn/settlement code moved into `KingFounding`, with a `foundingHost()` adapter.
  - Calls to `founding.spawn`; the old founding block replaced by `founding.tickUnfounded`.
  - Status line suffix; settings load/activate/reload for settlement and survival; clearing in-memory state on server stop.
  - `recruitBlocker` and `recruitFailure`; recruit refuses without a founded claim; `RecruitmentCheck.update` on housing checks.
  - `onDamage` and `onDeath` take the `DamageSource`, with survival recording, `dirty.mark` and cause and position in death events.
- **DecisionExecutor:** the recruitment-failure message.
- **KingdomState:** new `settlement` and `survival` fields, a `scouting()` helper and a transient `recruitmentBlocker`.
- **Registries (one line each):** `DecisionFields` and `DecisionHandlers` (`settle`); `ConditionCatalog` and `ConditionRegistry` (`hurt_recently`); `ObservationSections` ("founding", "recruitment", "harm and deaths").
- **PrimitiveCatalog:** the `check_condition` text mentions `hurt_recently`.
- **KnowledgeCatalog:** a survival entry.
- **SettingsScopes:** settlement and survival added to the admin panel.
- **ControlledVillagerMixin:** one line calling `SurvivalReflex.tick`. No new mixin.
- **Terrain:** class and `hazard()` made public; new `UNLOADED` constant.
- **Three smoke scripts:** one added line each.

No new action classes, and WorldActions was not edited.

### verifyLater
- The game-test checklist in `docs/SETTLEMENT.md`.
- Whether real models use `settle`: they may ignore it and let the deadline decide.
- That scouting Kings actually walk using `explore`/`travel` in `kingBehavior`.
- That starter beds are placed when a claim is founded late, after scouting.
- `scripts/live-model-session.py` keeps the defaults: its `--separation` of 320 satisfies 256. A King that walks out of its force-loaded 64-block square unloads, and its claim is only founded on its next loaded pass.
- `recruitment_status` events can repeat each time the carried bread count changes (at most once per housing check); see whether that is noisy.
- That `SurvivalReflex` runs every 10 ticks from the controlled-villager mixin and does not fight with the action's own pathing.

### risks
- With default settings a lone new King spends up to 20 minutes (one in-game day) where it can only walk and `settle`: no building, housing or recruiting. Set `scoutingDays` to 0 for the old behaviour.
- A second King now needs about 256 blocks of distance, so in small or unexplored worlds it may stay unspawned until a player travels far enough.
- Any new smoke scenario that puts Kings side by side or needs a claim at once must write `settlement.json` with both values at 0.
- `/sovereignty spawn` follows the same separation rules, so near the first King it can place nothing; its reply shows why.
- With beds not required, recruiting is still refused until the claim is founded (this behaviour changed).
- `HurtMemory` and the reflex meal cooldown are kept in memory only and reset on restart.
- For merging: the `Terrain` class and `Terrain.hazard` are now public, with a new `Terrain.UNLOADED` constant. `onDamage` and `onDeath` now take the `DamageSource`.