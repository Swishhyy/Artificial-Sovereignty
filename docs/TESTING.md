# Testing the mod

Use a **disposable world**: the mod can break/place real blocks and citizens can fight. Back up existing saves.

1. Install Minecraft 26.4, Fabric Loader 0.20.1, matching Fabric API and Java 25.
2. Put the normal (not sources) JAR in mods on client and server. Start once to create config.
3. Run `ollama pull llama3.2` and `ollama serve`, or configure another provider.
4. Set `kings[0].enabled` true in `config/artificial-sovereignty/config.json`. In-game administrators can open `/sovereignty panel` and change provider/model/endpoint/enabled/death policy.
5. Start a new world or explore fresh chunks. Existing worlds also have a near-player spawn fallback.
6. Use `/sovereignty status`, `/sovereignty review`, and chat `@king_1 Hello`. Watch the world data event journal and server console. The default starts with one King; offer or place a safe illuminated unused bed to test recruitment. Citizens must be assigned a behavior template to act.
7. Inspect state with `/sovereignty inspect king_1` and laws with `/sovereignty laws king_1`. Test another King with a different unique ID and provider config.

## Verification

- `./gradlew build`: Java 25 compile, client compile, JUnit unit regressions, normal and sources JARs.
- `bash scripts/server-smoke.sh`: dedicated development server and mock local-provider smoke test in an isolated smoke-run directory (fresh generated chunks, separate Kings, paid recruitment, physical crafting, crop harvest, bilateral barter, furnace smelting, decision application planting, door operation, offline restart, succession and collapse). This is not a substitute for in-game client testing.
- Test the following in a disposable world: provider failure/recovery, duplicate spawns, actual gathering/crafting and upkeep, reload persistence, citizen and King death, state machine transitions, skin rendering, hostile/peaceful relations, protected zones and multi-King correspondence.
- A successful build does not certify the navigation, rendering, model quality, or every vanilla block/recipe interaction.
