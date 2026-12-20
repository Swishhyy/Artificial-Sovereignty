#!/usr/bin/env python3
"""Measured performance run: N Kings with M working villagers in a disposable dedicated server.

A local mock provider (no real model, nothing leaves the machine) assigns every citizen a looping
gather job, so the numbers measure the simulation, not inference. The world is superflat with oak-log
pillars around each site, so every run gets the same buildable ground and work. Example:
    python scripts/benchmark.py --kings 2 --villagers 25
Appends one row of the server's own measurements to docs/development/BENCHMARKS.md.
The villager count recorded is the population actually reached, not the target.
"""
import argparse, http.server, json, pathlib, re, statistics, sys, threading, time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from smoke_common import kill, launch, rcon_command, wait_ready

parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
parser.add_argument("--kings", type=int, required=True)
parser.add_argument("--villagers", type=int, required=True, help="total target population across all Kings")
parser.add_argument("--warmup-seconds", type=int, default=None, help="default: 60 s plus 16 s per villager per King")
parser.add_argument("--measure-seconds", type=int, default=120)
parser.add_argument("--run-dir", default=None)
parser.add_argument("--port", type=int, default=25595)
options = parser.parse_args()

run = pathlib.Path(options.run_dir or f"bench-run-{options.kings}k-{options.villagers}v")
if run.exists():
    sys.exit(f"Refusing to reuse {run}; delete or rename the previous disposable benchmark directory.")
(run / "config/artificial-sovereignty").mkdir(parents=True)
(run / "eula.txt").write_text("eula=true\n")
rcon_port, password, mock_port = options.port + 1, "sovereignty-benchmark", options.port + 2
(run / "server.properties").write_text(
    f"online-mode=false\npause-when-empty-seconds=0\nserver-ip=127.0.0.1\nserver-port={options.port}\nenable-rcon=true\n"
    f"rcon.port={rcon_port}\nrcon.password={password}\nview-distance=4\nsimulation-distance=4\n"
    "level-type=minecraft\\:flat\ngenerate-structures=false\nspawn-monsters=false\n")

per_king = -(-options.villagers // options.kings)
kings = [{"id": f"bench_{i + 1}", "enabled": True, "provider": "ollama", "model": "bench-mock",
          "endpoint": f"http://127.0.0.1:{mock_port}", "apiKeyEnvironmentVariable": "", "cliCommand": [],
          "startingVillagers": 1, "startingBread": min(512, 10 * per_king + 20), "deathPolicy": "succession",
          "startingItems": {"wooden_axe": 1}, "starterBeds": 0}
         for i in range(options.kings)]
config = {"rules": {"recruitmentBread": 5, "dailyUpkeepBread": 1, "minimumBedLight": 0, "requireDedicatedBed": True,
                    "requireSafeBed": False, "allowPlayerHostility": False, "allowKingWarfare": False,
                    "allowPlayerJoining": False},
          "limits": {"maxTotalVillagers": options.villagers + options.kings + 8, "maxVillagersPerKing": per_king + 2,
                     "maxRequestsPerMinute": 4, "reviewIntervalDays": 1, "maxBehaviorStepsPerTick": 4},
          "kings": kings}
(run / "config/artificial-sovereignty/config.json").write_text(json.dumps(config, indent=2))
(run / "config/artificial-sovereignty/gameplay").mkdir(parents=True, exist_ok=True)
(run / "config/artificial-sovereignty/gameplay/settlement.json").write_text(json.dumps({"minKingdomSeparation": 0, "scoutingDays": 0}))

def state(action, args, nxt):
    return {"action": action, "arguments": args, "onSuccess": nxt, "onFailure": nxt, "maxRetries": 3}
WORK = {"id": "work", "initialState": "find", "states": {
    "find": state("find_block", {"block": "oak_log", "radius": "16"}, "walk"),
    "walk": state("move_to", {"target": "block"}, "rest"),
    "rest": state("wait", {"ticks": "40"}, "find")}}
# Every review publishes the job, puts everyone on it and recruits one villager (the decision limit) onto it.
DECISION = json.dumps({"objective": "benchmark", "behavior": WORK, "assignAll": True, "recruit": 1, "recruitTemplate": "work"})

class MockModel(http.server.BaseHTTPRequestHandler):
    def log_message(self, *args): pass
    def do_POST(self):
        self.rfile.read(int(self.headers["Content-Length"]))
        body = json.dumps({"message": {"content": DECISION}}).encode()
        self.send_response(200); self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body))); self.end_headers(); self.wfile.write(body)
mock = http.server.ThreadingHTTPServer(("127.0.0.1", mock_port), MockModel)
threading.Thread(target=mock.serve_forever, daemon=True).start()

def command(text):
    return rcon_command(text, port=rcon_port, password=password, timeout=15)

NUMBER = r"([0-9.]+)"
def perf():
    text = command("sovereignty perf")
    server = re.search(rf"Server MSPT avg {NUMBER} / p95 {NUMBER} / peak {NUMBER}.*TPS ~{NUMBER}", text)
    mod = re.search(rf"Mod tick time avg {NUMBER}", text)
    citizens = re.search(r"(\d+) kingdoms, (\d+) citizens", text)
    heap = re.search(rf"heap {NUMBER} / {NUMBER}", text)
    paths = re.search(rf"avg: {NUMBER} path searches", text)
    if not (server and mod and citizens): return None
    return {"avg": float(server[1]), "p95": float(server[2]), "peak": float(server[3]), "tps": float(server[4]),
            "mod": float(mod[1]), "citizens": int(citizens[2]), "heap": float(heap[1]) if heap else None,
            "paths": float(paths[1]) if paths else 0.0}

process, lines = launch(run, f"-PsovereigntySmoke={run}", log_name="server.log", echo=False)
try:
    wait_ready(lines, seconds=300)
    for index in range(options.kings):
        x = 512 + index * 96
        command(f"forceload add {x - 32} 480 {x + 32} 544")
    kings_at = {}
    for _ in range(40):
        # Status gives the claim center (the King's spawn point); superflat feet level is y=-60.
        for match in re.finditer(r"(bench_\d+) \[ollama\] king=spawned at (-?\d+),(-?\d+) ", command("sovereignty status")):
            kings_at[match[1]] = (int(match[2]), -60, int(match[3]))
        if len(kings_at) == options.kings: break
        time.sleep(3)
    if len(kings_at) < options.kings: sys.exit(f"Only {len(kings_at)} of {options.kings} Kings spawned; see {run / 'server.log'}")
    # Beds within the 12-block bed search of each King, and oak-log pillars for the job to find.
    for kx, ky, kz in kings_at.values():
        for dx in range(-10, 11, 2):
            for dz in range(-10, 7, 4):
                if (dx, dz) == (0, -2) or (dx, dz) == (0, 2): continue
                command(f"setblock {kx + dx} {ky} {kz + dz} minecraft:red_bed[part=foot,facing=south]")
                command(f"setblock {kx + dx} {ky} {kz + dz + 1} minecraft:red_bed[part=head,facing=south]")
        for dx, dz in ((-14, -14), (14, -14), (-14, 14), (14, 14), (0, -15), (0, 15), (-15, 0), (15, 0)):
            command(f"fill {kx + dx} {ky} {kz + dz} {kx + dx} {ky + 3} {kz + dz} minecraft:oak_log")
    command("time set day")
    command("gamerule advance_time false")
    deadline = time.monotonic() + (options.warmup_seconds or 60 + 16 * per_king)
    while time.monotonic() < deadline:
        time.sleep(15)
        command("sovereignty review")
    samples = []
    deadline = time.monotonic() + options.measure_seconds
    while time.monotonic() < deadline:
        time.sleep(5)
        sample = perf()
        if sample: samples.append(sample)
    started = time.monotonic(); command("save-all flush"); save_seconds = time.monotonic() - started
finally:
    if process.poll() is None:
        try:
            command("stop"); process.wait(timeout=120)
        except Exception:
            kill(process)
    mock.shutdown()

if not samples: sys.exit("No perf samples were collected; see " + str(run / "server.log"))
row = (f"| {time.strftime('%Y-%m-%d')} | {options.kings} | {options.villagers} | {samples[-1]['citizens']} "
       f"| {statistics.mean(s['avg'] for s in samples):.2f} | {statistics.mean(s['p95'] for s in samples):.2f} "
       f"| {max(s['peak'] for s in samples):.2f} | {min(s['tps'] for s in samples):.1f} "
       f"| {statistics.mean(s['mod'] for s in samples):.3f} | {statistics.mean(s['paths'] for s in samples):.2f} "
       f"| {max(s['heap'] or 0 for s in samples):.2f} | {save_seconds:.1f} |")
results = pathlib.Path(__file__).resolve().parent.parent / "docs/development/BENCHMARKS.md"
if not results.exists():
    results.write_text("# Benchmarks\n\nProduced by `scripts/benchmark.py`: a disposable dedicated server, a local mock provider "
                       "(no inference cost), every citizen on a looping find/walk/wait job, daylight frozen. Numbers are the "
                       "server's own `/sovereignty perf` samples every 5 s over the measuring window. MSPT columns are "
                       "milliseconds per tick; heap is GiB used; save is one `save-all flush` in seconds.\n\n"
                       "| Date | Kings | Target villagers | Reached | Avg MSPT | p95 MSPT | Peak MSPT | Min TPS "
                       "| Mod ms/tick | Path searches/tick | Heap GiB | Save s |\n|---|---|---|---|---|---|---|---|---|---|---|---|\n",
                       encoding="utf-8")
with results.open("a", encoding="utf-8") as out: out.write(row + "\n")
print(row)
