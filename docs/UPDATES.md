# Updates

Artificial Sovereignty can check the official GitHub repository for a newer release, download it, check it, and install it when the game stops. The updater is **off by default** and nothing contacts GitHub until an administrator turns it on.

## Settings (`server/updates.json`)

`config/artificial-sovereignty/server/updates.json` is created on first start:

| Field | Default | Meaning |
|---|---|---|
| `enabled` | `false` | Allow any contact with the GitHub Releases API. |
| `checkOnStartup` | `true` | When enabled, check once in the background at game start. |
| `autoInstall` | `false` | When enabled, download, check and schedule installation without a command, both after the startup check and for a jar that is already staged. |
| `includePrereleases` | `false` | Also consider releases GitHub marks as prereleases. |

The file is re-read by every update command, so a change takes effect without `/sovereignty reload`. An invalid file is logged and the updater treats itself as disabled; game start continues.

The repository is the fixed constant `Swishhyy/Artificial-Sovereignty`. Models, players, release text and configuration cannot change it.

## Commands

`/sovereignty update status|check|download|apply` needs operator permission level 3 (`COMMANDS_ADMIN`). A singleplayer world without cheats does not grant it, so there the toast and chat notice are the only parts you will see.

- `status`: the running version, the Minecraft version, the last result, and the release notes of an available update (shortened to 600 characters, control and formatting codes removed).
- `check`: ask GitHub for the newest suitable release. The reply includes its tag and notes.
- `download`: check if needed, download the jar, check it, and stage it in `<gameDir>/artificial-sovereignty-updates/`.
- `apply`: check the staged jar again, copy the running jar to `artificial-sovereignty-updates/backup/`, and schedule the replacement for when the game stops.

Network and file work runs on a background thread. The command answers "started" at once and replies with the result later. Every result is also written to the log, which is where a dedicated server console sees it.

On a client, the first time you join a world after a check finds a newer release, a toast and a chat line appear. They describe **this install's** mod jar. On a multiplayer server, `/sovereignty update` acts on the server's jar, not on yours.

## Release convention

Maintainers must follow this convention, or the updater ignores the release:

- **Tag:** `v<modVersion>+mc<minecraftVersion>`, for example `v1.2.0+mc26.4` or `v1.3.0-beta.1+mc26.4`. `<modVersion>` is a version with three or four numbers (such as `0.1.0.0`), optionally followed by a prerelease suffix, and must match `version` in the jar's `fabric.mod.json`. A tag for `mc26.4` suits every 26.4.x game. A tag for `mc26.4.1` suits only 26.4.1. Releases for any other Minecraft version are skipped.
- **Jar asset:** exactly one asset named `artificial-sovereignty-<modVersion>.jar`. `-sources` and `-dev` jars never match that name.
- **Optional checksum:** `artificial-sovereignty-<modVersion>.jar.sha256`, holding the lowercase or uppercase hex SHA-256 as its first token (the output of `sha256sum`). When it is present, the download must match it.

Releasing is one step: set `version` in `gradle.properties`, merge it, then push the matching tag (for example `git tag v0.1.0.1+mc26.4` then `git push origin v0.1.0.1+mc26.4`). The `release` workflow checks that the tag matches `gradle.properties`, builds, and publishes the release with the jar and its `.sha256` checksum.

Without `includePrereleases`, the updater reads `/releases/latest`, which is a single release. If that release targets another Minecraft version, the answer is "no update", even if an older release would suit. With `includePrereleases`, it reads the newest 10 releases and picks the highest suitable version.

## What is checked

- **API:** HTTPS to `api.github.com` only, at most 1 MB. Each request may wait 30 s for an answer, and the whole exchange, body included, is abandoned after 40 s. GitHub answers 404 while the repository has no published release; that is reported as "No published release found.". A private repository returns the same 404.
- **Downloads:** the asset link must be `https://github.com/Swishhyy/Artificial-Sovereignty/releases/download/...`. Redirects are followed by hand, at most 5. Every hop must be plain HTTPS (default port, no user info) to exactly `github.com`, `objects.githubusercontent.com` or `release-assets.githubusercontent.com`. GitHub currently redirects asset downloads to `release-assets.githubusercontent.com`. If GitHub moves to another host, downloads fail safely until the allow-list is updated.
- **Jar:** at most 32 MiB, abandoned after 2 min 10 s. The listed size is checked before download and the size is enforced again while streaming. The jar must be a readable archive: every entry is read and CRC-checked, with at most 20,000 entries and 256 MiB uncompressed. It must contain a `fabric.mod.json` with `id` `artificial-sovereignty` and the release's version. The published SHA-256 is checked when one exists.
- **Before applying:** the staged jar is checked again and must be strictly newer than the running version.

A `.sha256` file from the same release proves only that the download is intact. It does not prove who made it: anyone who can publish releases on the repository can publish both files. Jars are not signed.

## Installing at shutdown, and its limits

A loaded jar cannot be replaced while the game runs, so `apply` registers a JVM shutdown hook. When the game stops, the hook does this:

1. It deletes the running jar. A copy was already saved in `backup/`.
2. Only if that worked, it moves the staged jar into the same `mods` folder.
3. If the move fails, it restores the backup.

The mods folder never holds two copies of the mod. A hook runs only on a normal exit, not if the process is killed.

**Windows:** the running jar is usually still locked while the JVM shuts down, so step 1 commonly fails there. Nothing is changed. The exact manual steps are written to `artificial-sovereignty-updates/INSTALL-INSTRUCTIONS.txt` and printed to standard error: delete the old jar (a copy is in `backup/`) and move the staged jar into `mods`. Linux and macOS normally allow the replacement.

If the game is not running from a jar, for example a development run, `apply` refuses. A staged jar that is not newer than the running version is never applied.

At the next start, a staged jar is reported in the log. With `autoInstall` it is scheduled again. A staged jar that is not newer than the running version, for example one you already copied in by hand, is deleted.

## Testing status

Unit tests cover tag parsing, version order, asset selection, the host allow-list, jar validation on in-memory jars, checksum parsing, staging, and the shutdown replacement on temporary folders. The real GitHub round trip, the toast, the command replies and the shutdown hook on Windows and Linux have not been game-tested yet.
