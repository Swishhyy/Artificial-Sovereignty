# Artificial Sovereignty

Autonomous, LLM-governed civilizations for **Minecraft 26.4 (Fabric)**. Each King is a physical entity with ordinary survival limitations; the King's LLM decides how to organize its civilization, design villager behaviors, interact with players and negotiate with other Kings. The mod supplies mechanics, action primitives and their consequences—not professions, strategies or scripted goals.

> **Development status:** Foundation only. This is not yet a playable civilization mod. Entity spawning, world integration, the in-game config screen and diplomacy are not implemented.

## Development setup

1. Install **JDK 25** and clone this repository.
2. Run `./gradlew build` (Windows: `gradlew.bat build`).
3. Run the Fabric development client or server through your IDE.
4. On first launch, the mod creates example settings under `config/artificial-sovereignty/`. AI connections are **disabled** unless configured. Never commit API keys.

See [architecture](docs/ARCHITECTURE.md), [design rules](docs/DESIGN.md), [roadmap](docs/ROADMAP.md) and [example behavior](docs/BEHAVIORS.md).

## Design at a glance

- **One LLM per King** (provider/model selected in config). The LLM makes strategic decisions; deterministic code runs routine work and enforces rules.
- **King-created state machines**, built from constrained action primitives. Kings can build, save, improve and reassign villager templates. No predefined occupations or required progression.
- **Discovery over guidance**: minimal starting instructions, observable world facts and searchable knowledge. The King chooses objectives.
- **Economy is physical**: configurable recruitment cost (5 bread), upkeep (1 bread per villager per Minecraft day), a dedicated safe bed and light level 5 at the bed. Resource changes must eventually be reconciled against actual inventories.
- **Multiple independent Kings** with persistent memory and their own policies, supporting player relations, diplomacy and warfare.
- **Hybrid simulation** is planned for unloaded chunks, without duplicating resources or bypassing Minecraft requirements.

The Java foundation currently includes configuration loading, provider clients, a validated behavior-machine representation, a bounded behavior interpreter, an economy planner, and local event journaling. These modules are not yet wired to Minecraft entities.

## License

MIT — Copyright (c) 2026 Swishhyy. See [LICENSE](LICENSE).
