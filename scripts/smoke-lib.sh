# Shared setup for the dedicated-server smoke scripts. Source it; do not run it.
# Provides: SMOKE_LIB_DIR (exported, so the Python heredocs can import smoke_common.py from it),
# PYTHON (python3 or python) and smoke_prepare_run_dir.

# pwd -W gives a Windows path under Git Bash, which a native Windows Python can use.
SMOKE_LIB_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && { pwd -W 2>/dev/null || pwd; })
export SMOKE_LIB_DIR

PYTHON=python3
if ! python3 -c 1 >/dev/null 2>&1; then PYTHON=python; fi

# smoke_prepare_run_dir <dir> [extra server.properties lines, each ending in \n]
# Creates a fresh disposable run directory (never reuses one, never a real world) with an accepted EULA
# and a flat-world server.properties on the fixed smoke ports (server 25575, RCON 25576).
smoke_prepare_run_dir() {
	local run=$1 extra=${2:-}
	if [ -e "$run" ]; then echo "Refusing to overwrite $run; remove or rename the previous disposable test directory."; exit 1; fi
	mkdir -p "$run/config/artificial-sovereignty"
	printf 'eula=true\n' > "$run/eula.txt"
	{
		printf 'online-mode=false\nserver-ip=127.0.0.1\nserver-port=25575\nenable-rcon=true\nrcon.port=25576\nrcon.password=sovereignty-local-smoke\n'
		printf '%b' "$extra"
		printf '%s\n' 'view-distance=3' 'simulation-distance=3' 'level-type=minecraft:flat' \
			'generator-settings={"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],"biome":"minecraft:plains","structure_overrides":[],"features":false,"lakes":false}'
	} > "$run/server.properties"
}
