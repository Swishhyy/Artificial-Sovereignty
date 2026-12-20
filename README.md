# Artificial Sovereignty

Autonomous, LLM-governed civilizations for **Minecraft 26.4 (Fabric)**. Each King is a physical citizen (the mod's own player-shaped mob) controlled by a separate configured LLM. The King invents its own objectives, government, occupations, relationships and reusable worker state machines. Routine actions are deterministic Java, not LLM calls.

> **Experimental:** This is an early civilization runtime, not a completed Minecraft-playing intelligence. Use disposable worlds and back up your saves. World edits and combat have real effects.

## Getting started

1. Install Java 25, Minecraft 26.4, Fabric Loader 0.20.1 and the matching Fabric API ([installation](docs/INSTALLATION.md)).
2. Install the mod JAR on the server and client. Start once to generate `config/artificial-sovereignty/config.json`.
3. Configure and enable a King. For Ollama, run `ollama pull qwen3:8b` and ensure Ollama is running. The default example is disabled to avoid unrequested provider calls.
4. In Minecraft, administrators can open **`/sovereignty panel`**, edit providers/models/endpoints or enable a King. Explore newly generated chunks or use `/sovereignty spawn`. Kings spawn at least 256 blocks apart and scout for up to a day before founding their claim ([settlement](docs/SETTLEMENT.md)). Status includes claim coordinates, scouting progress and why a King has not been placed yet.
5. Check local laws with `@king_1 laws` or speak in ordinary chat using `@king_1 Hello, who are you?`.

For a two-King local game, see the [Ollama playtest setup](docs/CONFIGURATION.md#two-king-playtest).

## Runtime systems

- Per-King model and provider configuration: Ollama, OpenAI-compatible, native Anthropic/Gemini and administrator-defined CLI.
- Strategic reviews, event-triggered decisions, rolling request limits, failure backoff, and offline deterministic citizen behavior.
- Persistent King-authored behavior and building templates, behavior performance reports, individual citizen assignments, titles and delegation.
- Local observations; physical movement, mining, collecting, planting, harvesting, barter, smelting, crafting, building, transferring, equipping, eating, sleeping and combat.
- Real bread costs and inventory accounting; recruitment requires available safe, illuminated housing by default. Upkeep and starvation apply to embodied citizens.
- Independent government, claims, local laws, membership records, diplomatic messages and hostile/peaceful relationships subject to administrator protections.
- King death and succession with new personal memory/government, or permanent collapse.
- Bundled royal texture and deterministic procedurally generated citizen textures.
- Per-world state, event journals, request counters and in-game admin settings, and provider-reported token totals when available.

## Administration

Operators (level 2+) use `/sovereignty status`, `inspect <king>`, `panel`, `review`, `perf` and `reload`; players use `/kingdom list|info|screen` and talk to Kings in chat with `@<king> ...`. The full list is in [COMMANDS.md](docs/COMMANDS.md).

With [Mod Menu](https://modrinth.com/mod/modmenu) installed (optional), the **Configure** button edits this installation's local config files from the title screen; inside a world it points to the operator panel. Not yet tested in game.

## Documentation

Start with [Installation](docs/INSTALLATION.md), [Configuration](docs/CONFIGURATION.md) and [Troubleshooting](docs/TROUBLESHOOTING.md). All guides:

[Admin Guide](docs/ADMIN_GUIDE.md) · [Appearance](docs/APPEARANCE.md) · [Architecture](docs/ARCHITECTURE.md) · [Behaviors](docs/BEHAVIORS.md) · [Commands](docs/COMMANDS.md) · [Configuration](docs/CONFIGURATION.md) · [Construction](docs/CONSTRUCTION.md) · [Crafting](docs/CRAFTING.md) · [Design](docs/DESIGN.md) · [Dimensions](docs/DIMENSIONS.md) · [Diplomacy](docs/DIPLOMACY.md) · [Economy](docs/ECONOMY.md) · [Farming](docs/FARMING.md) · [Government](docs/GOVERNMENT.md) · [Installation](docs/INSTALLATION.md) · [Knowledge](docs/KNOWLEDGE.md) · [Memory](docs/MEMORY.md) · [Mining](docs/MINING.md) · [Performance](docs/PERFORMANCE.md) · [Player Guide](docs/PLAYER_GUIDE.md) · [Providers](docs/PROVIDERS.md) · [Reliability](docs/RELIABILITY.md) · [Roadmap](docs/ROADMAP.md) · [Settlement](docs/SETTLEMENT.md) · [Testing](docs/TESTING.md) · [Troubleshooting](docs/TROUBLESHOOTING.md) · [Updates](docs/UPDATES.md) · [Warfare](docs/WARFARE.md)

## Development

Clone and run `./gradlew build` (Windows: `gradlew.bat build`) with Java 25. Read [AGENTS.md](AGENTS.md) before contributing.

## License

MIT — Copyright (c) 2026 Swishhyy. See [LICENSE](LICENSE).
