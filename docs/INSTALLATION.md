# Installation

## Requirements

- Minecraft Java Edition 26.4
- Fabric Loader 0.20.1 or newer and Fabric API for 26.4
- Java 25
- Optional: Mod Menu for 26.4 (adds a Configure button; the mod works without it)
- An LLM provider: a local Ollama install, or an OpenAI, OpenAI-compatible, Anthropic, Gemini or administrator-configured CLI provider

Use `artificial-sovereignty-<version>.jar`, not the `-sources` JAR.

## Windows, single player, with Ollama

1. Install Java 25 and the Fabric installer for Minecraft 26.4. Put Fabric API and the mod JAR in `%APPDATA%\.minecraft\mods`.
2. Install Ollama from ollama.com and pull a model, for example:

   ```powershell
   ollama pull qwen3:8b
   ```

   The mod asks Ollama for a context window of at least 16k tokens. An 8B model at that size fits a 12 GB GPU; on smaller GPUs use a 4B model.
3. Start Minecraft once and create a **new, disposable world**. Close it. Open `%APPDATA%\.minecraft\config\artificial-sovereignty\config.json` (or press Configure in Mod Menu) and enable a King with `"provider": "ollama"`, `"model": "qwen3:8b"`, `"endpoint": "http://127.0.0.1:11434"`. Ready-made files are in [config-examples/single-ollama](../config-examples/single-ollama).
4. Enter the world and walk into newly generated land. The King appears near you, scouts for up to one in-game day and founds its claim. `/sovereignty status` shows what it is doing.

## Dedicated Linux server

1. Install Java 25 (for example the Temurin 25 package) and the Fabric server launcher for 26.4.
2. Put Fabric API and the mod JAR in `mods/` on the server. Players need the same mod JAR on their clients to see skins, name tags and the admin panel; the simulation runs on the server only.
3. Start the server once, stop it, then edit `config/artificial-sovereignty/`. See [config-examples/dedicated-server](../config-examples/dedicated-server).
4. Keep API keys in environment variables, never in the config files. The config holds only the variable's name (`apiKeyEnvironmentVariable`), for example:

   ```sh
   export OPENAI_API_KEY=...   # in the service unit or start script, not in config
   ```
5. Give yourself operator level 2 or higher for `/sovereignty` commands.

## Saves and backups

Kingdom state is saved in `<world>/data/artificial-sovereignty.json`, with up to 8 rotating backups next to it. A file that cannot be loaded is kept and the newest loadable backup is used. Each King's memory (day files and long-term files) is in `<world>/data/artificial-sovereignty/memory/`. Back up the whole world before trying the mod: Kings and citizens really break, place and take blocks and items.

## What is sent to providers

Each strategic review sends the King's system prompt and its observation: the King's own inventory, citizens, reports, memory, laws, nearby blocks, messages addressed to it and players' chat messages addressed to it (with player names). Nothing else from your computer is sent. Remote providers may log and bill these requests; see [PROVIDERS.md](PROVIDERS.md) for costs, limits and privacy. Ollama keeps everything on your machine.

## Every player needs the mod

Kings and citizens are the mod's own mob (`artificial-sovereignty:citizen`), so every client that joins a server running the mod must have the same mod JAR and Fabric API installed; a vanilla client cannot connect. Worlds saved by earlier versions, where Kings and citizens were vanilla villagers, are converted automatically the first time each one loads: same UUID, name, tags, health, inventory and equipment.
