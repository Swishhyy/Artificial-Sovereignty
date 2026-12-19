#!/usr/bin/env python3
"""Headless experiment: independent Kings on a real model provider in a disposable dedicated server.

Creates a fresh run directory (default live-run/) with its own normal-terrain world, never a real save.
Example (Windows Git Bash or Linux, JAVA_HOME = a Java 25 JDK):
    python scripts/live-model-session.py --minutes 30 --model qwen3:8b --kings 2
Records status snapshots every minute to <run>/session.log and copies the King event journals at the end.
Inference goes only to the configured endpoint (default local Ollama); no paid API is called unless you
point --endpoint/--provider at one yourself.
"""
import argparse, json, os, pathlib, queue, shutil, socket, struct, subprocess, sys, threading, time

parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
parser.add_argument("--minutes", type=float, default=20)
parser.add_argument("--model", default="qwen3:8b")
parser.add_argument("--provider", default="ollama")
parser.add_argument("--endpoint", default="http://127.0.0.1:11434")
parser.add_argument("--kings", type=int, default=2)
parser.add_argument("--run-dir", default="live-run")
parser.add_argument("--port", type=int, default=25585)
parser.add_argument("--separation", type=int, default=320, help="blocks between kingdom sites")
parser.add_argument("--snapshot-seconds", type=int, default=60)
options = parser.parse_args()

run = pathlib.Path(options.run_dir)
if run.exists():
    sys.exit(f"Refusing to reuse {run}; delete or rename the previous disposable experiment directory.")
(run / "config/artificial-sovereignty").mkdir(parents=True)
(run / "eula.txt").write_text("eula=true\n")
rcon_port, password = options.port + 1, "sovereignty-local-experiment"
(run / "server.properties").write_text(
    f"online-mode=false\nserver-ip=127.0.0.1\nserver-port={options.port}\nenable-rcon=true\n"
    f"rcon.port={rcon_port}\nrcon.password={password}\nview-distance=4\nsimulation-distance=4\n")
kings = [{"id": f"king_{i + 1}", "enabled": True, "provider": options.provider, "model": options.model,
          "endpoint": options.endpoint, "apiKeyEnvironmentVariable": "", "cliCommand": [],
          "startingVillagers": 2, "startingBread": 20, "deathPolicy": "succession",
          "startingItems": {"wooden_axe": 1, "wooden_pickaxe": 1, "wheat_seeds": 8}, "starterBeds": 2}
         for i in range(options.kings)]
config = {"rules": {"recruitmentBread": 5, "dailyUpkeepBread": 1, "minimumBedLight": 5, "requireDedicatedBed": True,
                    "requireSafeBed": True, "allowPlayerHostility": False, "allowKingWarfare": True,
                    "allowPlayerJoining": True},
          "limits": {"maxTotalVillagers": 64, "maxVillagersPerKing": 32, "maxRequestsPerMinute": 4,
                     "reviewIntervalDays": 1, "maxBehaviorStepsPerTick": 4},
          "kings": kings}
(run / "config/artificial-sovereignty/config.json").write_text(json.dumps(config, indent=2))

def packet(sock, ident, kind, body):
    payload = struct.pack("<ii", ident, kind) + body.encode() + b"\x00\x00"
    sock.sendall(struct.pack("<i", len(payload)) + payload)
    def receive(count):
        data = b""
        while len(data) < count:
            part = sock.recv(count - len(data))
            if not part: raise RuntimeError("RCON disconnected")
            data += part
        return data
    length = struct.unpack("<i", receive(4))[0]
    raw = receive(length)
    return struct.unpack("<ii", raw[:8])[0], raw[8:-2].decode(errors="replace")

def command(text):
    with socket.create_connection(("127.0.0.1", rcon_port), timeout=10) as sock:
        if packet(sock, 1, 3, password)[0] != 1: raise RuntimeError("RCON authentication failed")
        return packet(sock, 2, 2, text)[1]

gradle = str(pathlib.Path("gradlew.bat").resolve()) if os.name == "nt" else "./gradlew"
process = subprocess.Popen([gradle, "runServer", f"-PsovereigntySmoke={run}", "--console=plain"],
                           stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, encoding="utf-8",
                           errors="replace", bufsize=1, start_new_session=True)
lines = queue.Queue()
def pump():
    with (run / "server.log").open("a", encoding="utf-8") as log:
        for line in process.stdout:
            log.write(line); log.flush(); lines.put(line)
    lines.put(None)
threading.Thread(target=pump, daemon=True).start()

def stop_server():
    if process.poll() is not None: return
    try:
        command("stop"); process.wait(timeout=90)
    except Exception:
        if os.name == "nt": subprocess.run(["taskkill", "/F", "/T", "/PID", str(process.pid)])
        else:
            import signal; os.killpg(process.pid, signal.SIGTERM)

session = (run / "session.log").open("a", encoding="utf-8")
def note(text):
    stamp = time.strftime("%H:%M:%S")
    print(f"[{stamp}] {text}", flush=True)
    session.write(f"[{stamp}] {text}\n"); session.flush()

try:
    deadline = time.monotonic() + 300
    while time.monotonic() < deadline:
        line = lines.get(timeout=300)
        if line is None: raise RuntimeError("Server exited during startup; see server.log")
        if "Done (" in line: break
    else:
        raise RuntimeError("Server startup timed out")
    # Freshly generated, kept-loaded chunk areas give each King its own site without a player online.
    for index in range(options.kings):
        x = 512 + index * options.separation
        command(f"forceload add {x - 32} {x - 32} {x + 32} {x + 32}")
    note(f"Started {options.kings} Kings on {options.provider}/{options.model} for {options.minutes} minutes")
    end = time.monotonic() + options.minutes * 60
    while time.monotonic() < end:
        note(command("sovereignty status"))
        for king in kings:
            note(command(f"sovereignty inspect {king['id']}")[:3000])
        time.sleep(options.snapshot_seconds)
finally:
    stop_server()
    events = run / "world/data/as-events"
    if events.exists(): shutil.copytree(events, run / "journals", dirs_exist_ok=True)
    note("Session ended; journals copied to " + str(run / "journals"))
