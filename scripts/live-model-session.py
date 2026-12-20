#!/usr/bin/env python3
"""Headless experiment: independent Kings on a real model provider in a disposable dedicated server.

Creates a fresh run directory (default live-run/) with its own normal-terrain world, never a real save.
Example (Windows Git Bash or Linux, JAVA_HOME = a Java 25 JDK):
    python scripts/live-model-session.py --minutes 30 --model qwen3:8b --kings 2
Records status snapshots every minute to <run>/session.log and copies the King event journals at the end.
Inference goes only to the configured endpoint (default local Ollama); no paid API is called unless you
point --endpoint/--provider at one yourself.
"""
import argparse, json, pathlib, shutil, sys, time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from smoke_common import kill, launch, rcon_command, wait_ready

parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
parser.add_argument("--minutes", type=float, default=20)
parser.add_argument("--model", default="qwen3:8b")
parser.add_argument("--provider", default="ollama")
parser.add_argument("--endpoint", default="http://127.0.0.1:11434")
parser.add_argument("--cli-command", default="",
                    help='with --provider cli: the argument vector as a JSON list, e.g. \'["node", "codex.js", "exec", "-"]\'')
parser.add_argument("--kings", type=int, default=2)
parser.add_argument("--villagers", type=int, default=2, help="starting villagers and starter beds per King")
parser.add_argument("--bread", type=int, default=20, help="starting bread per King")
parser.add_argument("--run-dir", default="live-run")
parser.add_argument("--port", type=int, default=25585)
parser.add_argument("--separation", type=int, default=320, help="blocks between kingdom sites")
parser.add_argument("--snapshot-seconds", type=int, default=60)
parser.add_argument("--kingdom-separation", type=int, default=64,
                    help="settlement.json minKingdomSeparation; the server default (256) needs more explored land than this test generates")
options = parser.parse_args()

run = pathlib.Path(options.run_dir)
if run.exists():
    sys.exit(f"Refusing to reuse {run}; delete or rename the previous disposable experiment directory.")
(run / "config/artificial-sovereignty").mkdir(parents=True)
(run / "eula.txt").write_text("eula=true\n")
rcon_port, password = options.port + 1, "sovereignty-local-experiment"
(run / "server.properties").write_text(
    f"online-mode=false\npause-when-empty-seconds=0\nserver-ip=127.0.0.1\nserver-port={options.port}\nenable-rcon=true\n"
    f"rcon.port={rcon_port}\nrcon.password={password}\nview-distance=4\nsimulation-distance=4\n")
kings = [{"id": f"king_{i + 1}", "enabled": True, "provider": options.provider, "model": options.model,
          "endpoint": options.endpoint, "apiKeyEnvironmentVariable": "", "cliCommand": json.loads(options.cli_command) if options.cli_command else [],
          "startingVillagers": options.villagers, "startingBread": options.bread, "deathPolicy": "succession",
          "startingItems": {"wooden_axe": 1, "wooden_pickaxe": 1, "wheat_seeds": 8}, "starterBeds": options.villagers}
         for i in range(options.kings)]
config = {"rules": {"recruitmentBread": 5, "dailyUpkeepBread": 1, "minimumBedLight": 5, "requireDedicatedBed": True,
                    "requireSafeBed": True, "allowPlayerHostility": False, "allowKingWarfare": True,
                    "allowPlayerJoining": True},
          "limits": {"maxTotalVillagers": 64, "maxVillagersPerKing": 32, "maxRequestsPerMinute": 4,
                     "reviewIntervalDays": 1, "maxBehaviorStepsPerTick": 4},
          "kings": kings}
(run / "config/artificial-sovereignty/config.json").write_text(json.dumps(config, indent=2))
(run / "config/artificial-sovereignty/gameplay").mkdir(parents=True, exist_ok=True)
(run / "config/artificial-sovereignty/gameplay/settlement.json").write_text(
    json.dumps({"minKingdomSeparation": options.kingdom_separation}, indent=2))

def command(text):
    return rcon_command(text, port=rcon_port, password=password, timeout=10)

process, lines = launch(run, f"-PsovereigntySmoke={run}", log_name="server.log", echo=False)

def stop_server():
    if process.poll() is not None: return
    try:
        command("stop"); process.wait(timeout=90)
    except Exception:
        kill(process)

session = (run / "session.log").open("a", encoding="utf-8")
def note(text):
    stamp = time.strftime("%H:%M:%S")
    print(f"[{stamp}] {text}", flush=True)
    session.write(f"[{stamp}] {text}\n"); session.flush()

try:
    wait_ready(lines, seconds=300)
    # Freshly generated, kept-loaded chunk areas give each King its own site without a player online.
    for index in range(options.kings):
        x = 512 + index * options.separation
        command(f"forceload add {x - 32} {x - 32} {x + 32} {x + 32}")
    note(f"Started {options.kings} Kings on {options.provider}/{options.model} for {options.minutes} minutes")
    end = time.monotonic() + options.minutes * 60
    extra_areas = 0
    released = False
    while time.monotonic() < end:
        status = command("sovereignty status")
        note(status)
        # Once every King stands, drop the harness's areas: the mod's own loading.json must keep kingdoms alive.
        if not released and "not spawned" not in status:
            released = True
            note(command("forceload remove all"))
        # Like a player exploring: if a King has found no land yet (e.g. the areas are ocean), load somewhere new.
        if "not spawned" in status and extra_areas < 12:
            extra_areas += 1
            x, z = 512 + extra_areas * 384, 512 - extra_areas * 384
            command(f"forceload add {x - 32} {z - 32} {x + 32} {z + 32}")
        note(command("sovereignty perf")[:600])
        for king in kings:
            note(command(f"sovereignty inspect {king['id']}")[:3000])
        time.sleep(options.snapshot_seconds)
finally:
    stop_server()
    memory = run / "world/data/artificial-sovereignty/memory"
    if memory.exists(): shutil.copytree(memory, run / "memory", dirs_exist_ok=True)
    note("Session ended; memory copied to " + str(run / "memory"))
