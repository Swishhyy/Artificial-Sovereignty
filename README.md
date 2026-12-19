# Artificial Sovereignty

Autonomous, LLM-governed civilizations for **Minecraft 26.4 (Fabric)**. Each King is a physical villager controlled by a separate configured LLM. The King invents its own objectives, government, occupations, relationships and reusable worker state machines. Routine actions are deterministic Java, not LLM calls.

> **Experimental:** This is an early civilization runtime, not a completed Minecraft-playing intelligence. Use disposable worlds and back up your saves. World edits and combat have real effects.

## Getting started

1. Install Java 25, Minecraft 26.4, Fabric Loader 0.20.1 and the matching Fabric API.
2. Install the mod JAR on the server and client. Start once to generate `config/artificial-sovereignty/config.json`.
3. Configure and enable a King. For Ollama, run `ollama pull llama3.2` and ensure Ollama is running. The default example is disabled to avoid unrequested provider calls.
4. In Minecraft, administrators can open **`/sovereignty panel`**, edit providers/models/endpoints or enable a King. Explore newly generated chunks or use `/sovereignty spawn`. Kings spawn at least 256 blocks apart and scout for up to a day before founding their claim ([settlement](docs/SETTLEMENT.md)). Status includes claim coordinates, scouting progress and why a King has not been placed yet.
5. Check local laws with `@king_1 laws` or speak in ordinary chat using `@king_1 Hello, who are you?`.

For a two-King local game, see the [Ollama playtest setup](docs/CONFIGURATION.md#two-king-playtest).

## Runtime systems

- Per-King model and provider configuration: Ollama, OpenAI-compatible, native Anthropic/Gemini and administrator-defined CLI.
- Strategic reviews, event-triggered decisions, rolling request limits, failure backoff, and offline deterministic citizen behavior.
- Persistent King-authored behavior and building templates, behavior performance reports, individual citizen assignments, titles and delegation.
- Local observations; physical movement, mining, collecting, planting, harvesting, barter, smelting, crafting, building, transferring, equipping, eating, sleeping and combat.
- Real bread costs and inventory accounting; recruitment requires available safe, illuminated housing by default. Upkeep and starvation apply to embodied villagers.
- Independent government, claims, local laws, membership records, diplomatic messages and hostile/peaceful relationships subject to administrator protections.
- King death and succession with new personal memory/government, or permanent collapse.
- Bundled royal texture and deterministic procedurally generated citizen textures.
- Per-world state, event journals, request counters and in-game admin settings, and provider-reported token totals when available.

## Administration

| Command | Purpose |
|---|---|
| `/sovereignty status` | Kingdoms, claims and estimated population recommendation |
| `/sovereignty panel` | Operator configuration panel |
| `/sovereignty inspect <king>` | Citizen assignments, inventories, state and inference activity |
| `/sovereignty laws <king>` | Read a King's current laws |
| `/sovereignty addking <id>` | Create a disabled King configuration |
| `/sovereignty configure <king> <field> <value>` | Edit enabled/provider/model/endpoint/deathPolicy |
| `/sovereignty limit <field> <value>` | Change a population/review/request limit |
| `/sovereignty setting <rules/limits/world> <field> <value>` | Change validated server settings |
| `/sovereignty reload` | Reload server JSON config |
| `/sovereignty perf` | Measured MSPT/TPS, mod tick time, citizens per simulation tier, work budgets, saved-state sizes, CPU/heap and a recommendation ([PERFORMANCE.md](docs/PERFORMANCE.md)) |
| `/sovereignty spawn` | Try spawning enabled unspawned Kings near the operator |
| `/sovereignty review` | Request strategic review within the budget |
| `/sovereignty recruit` | Test normal cost-and-housing recruitment |
| `/sovereignty update status\|check\|download\|apply` | Opt-in updater for published GitHub releases; off by default ([UPDATES.md](docs/UPDATES.md)) |

With [Mod Menu](https://modrinth.com/mod/modmenu) installed (optional), the mod's **Configure** button edits this installation's local config files from the title screen; inside a world it points to the operator panel instead. See [the Mod Menu screen](docs/CONFIGURATION.md#mod-menu-configuration-screen). Not yet tested in game.

See [testing](docs/TESTING.md), [provider setup](docs/PROVIDERS.md), [configuration](docs/CONFIGURATION.md), [design](docs/DESIGN.md), [architecture](docs/ARCHITECTURE.md), [behaviors](docs/BEHAVIORS.md), [reliability and recovery](docs/RELIABILITY.md), [identity and appearance](docs/APPEARANCE.md), and [remaining work](docs/ROADMAP.md).
See [testing](docs/TESTING.md), [provider setup](docs/PROVIDERS.md), [configuration](docs/CONFIGURATION.md), [design](docs/DESIGN.md), [architecture](docs/ARCHITECTURE.md), [behaviors](docs/BEHAVIORS.md), [farming, livestock and medical help](docs/FARMING.md), [identity and appearance](docs/APPEARANCE.md), and [remaining work](docs/ROADMAP.md).
See [testing](docs/TESTING.md), [provider setup](docs/PROVIDERS.md), [configuration](docs/CONFIGURATION.md), [design](docs/DESIGN.md), [architecture](docs/ARCHITECTURE.md), [behaviors](docs/BEHAVIORS.md), [identity and appearance](docs/APPEARANCE.md), [dimensions](docs/DIMENSIONS.md), and [remaining work](docs/ROADMAP.md).

## Development

Clone and run `./gradlew build` (Windows: `gradlew.bat build`) with Java 25. Read [AGENTS.md](AGENTS.md) before contributing.

## License

MIT — Copyright (c) 2026 Swishhyy. See [LICENSE](LICENSE).
