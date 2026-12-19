#!/usr/bin/env bash
set -euo pipefail
# Wave-1 mechanics against real blocks and entities. Owns an isolated disposable run directory,
# never a real world. Uses the same ports as server-smoke.sh, so never run both at once.
RUN=smoke-run-wave1
if [ -e "$RUN" ]; then echo "Refusing to overwrite $RUN; remove or rename the previous disposable test directory."; exit 1; fi
mkdir -p "$RUN/config/artificial-sovereignty"
printf 'eula=true\n' > "$RUN/eula.txt"
printf 'online-mode=false\nserver-ip=127.0.0.1\nserver-port=25575\nenable-rcon=true\nrcon.port=25576\nrcon.password=sovereignty-local-smoke\ndifficulty=peaceful\nview-distance=3\nsimulation-distance=3\nlevel-type=minecraft:flat\ngenerator-settings={"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],"biome":"minecraft:plains","structure_overrides":[],"features":false,"lakes":false}\n' > "$RUN/server.properties"
PYTHON=python3
if ! python3 -c 1 >/dev/null 2>&1; then PYTHON=python; fi
RUN="$RUN" "$PYTHON" - <<'PY'
import http.server, json, os, pathlib, queue, re, socket, struct, subprocess, threading, time

run = pathlib.Path(os.environ["RUN"])
config = {
    "rules": {"recruitmentBread": 5, "dailyUpkeepBread": 1, "minimumBedLight": 5,
              "requireDedicatedBed": True, "requireSafeBed": True, "allowPlayerHostility": False,
              "allowKingWarfare": False, "allowPlayerJoining": False},
    "limits": {"maxTotalVillagers": 8, "maxVillagersPerKing": 8, "maxRequestsPerMinute": 60,
               "reviewIntervalDays": 1, "maxBehaviorStepsPerTick": 2},
    "kings": [{"id": "smoke", "enabled": True, "provider": "ollama", "model": "test-model",
               "endpoint": "http://127.0.0.1:25577", "apiKeyEnvironmentVariable": "",
               "cliCommand": [], "startingVillagers": 2, "startingBread": 10, "deathPolicy": "succession",
               "startingItems": {"iron_axe": 1, "stone": 2, "shears": 1, "wheat": 2}, "starterBeds": 1},
              {"id": "rival", "enabled": True, "provider": "ollama", "model": "test-rival",
               "endpoint": "http://127.0.0.1:25577", "apiKeyEnvironmentVariable": "", "cliCommand": [],
               "startingVillagers": 1, "startingBread": 10, "deathPolicy": "collapse"}]
}
(run / "config/artificial-sovereignty/config.json").write_text(json.dumps(config))
# The scenarios place Kings side by side and use their claims at once: no separation, no scouting.
(run / "config/artificial-sovereignty/settlement.json").write_text(json.dumps({"minKingdomSeparation": 0, "scoutingDays": 0}))

def state(action, args, nxt, retries=None):
    s = {"action": action, "arguments": args, "onSuccess": nxt, "onFailure": nxt}
    if retries: s["maxRetries"] = retries
    return s

GATHER = {"id": "gather", "initialState": "breed", "states": {
    "breed": state("breed", {"species": "cow", "radius": "16"}, "axe", 5),
    "axe": state("select_tool", {"block": "oak_log"}, "fell"),
    "fell": state("fell_tree", {"radius": "12"}, "cutter", 3),
    "cutter": state("find_block", {"block": "stonecutter", "radius": "12"}, "walk"),
    "walk": state("move_to", {"target": "block"}, "cut", 3),
    "cut": state("stonecut", {"item": "stone", "output": "stone_bricks"}, "shears", 5),
    "shears": state("select_tool", {"block": "white_wool"}, "shear"),
    "shear": state("shear", {"radius": "16"}, "wool", 5),
    "wool": state("collect_items", {"item": "white_wool"}, "STOP", 5)}}
CHORES_V1 = {"id": "chores", "initialState": "claim", "parameters": {"note": "none"}, "states": {
    "claim": {"action": "claim_task", "arguments": {}, "onSuccess": "done", "onFailure": "STOP", "maxRetries": 5},
    "done": {"action": "finish_task", "arguments": {"outcome": "done", "note": "${note}"}, "onSuccess": "STOP", "onFailure": "STOP"}}}
CHORES_V2 = {"id": "chores", "initialState": "rest", "parameters": {"note": "none"}, "states": {
    "rest": {"action": "wait", "arguments": {"ticks": "20"}, "onSuccess": "STOP", "onFailure": "STOP"}}}

phase = {"name": "idle", "decision": None}
served = []
calls = []
class MockModel(http.server.BaseHTTPRequestHandler):
    def log_message(self, *args): pass
    def do_POST(self):
        if self.path != "/api/chat": self.send_error(404); return
        request = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        calls.append(request)
        if request.get("model") == "test-rival":
            decision = {"objective": "rival-wave1"}
        elif phase["decision"] is not None and phase["name"] not in served:
            # Each phase decision is served once, so scheduled reviews never reassign a running King.
            decision = phase["decision"]
            served.append(phase["name"])
        else:
            decision = {} if served else {"objective": "wave1-idle"}
        response = json.dumps({"message": {"content": json.dumps(decision)}}).encode()
        self.send_response(200); self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(response))); self.end_headers(); self.wfile.write(response)
mock = http.server.ThreadingHTTPServer(("127.0.0.1", 25577), MockModel)
threading.Thread(target=mock.serve_forever, daemon=True).start()

def packet(s, ident, typ, body):
    payload = struct.pack("<ii", ident, typ) + body.encode() + b"\x00\x00"
    s.sendall(struct.pack("<i", len(payload)) + payload)
    def recv(n):
        result = b""
        while len(result) < n:
            part = s.recv(n - len(result))
            if not part: raise RuntimeError("RCON disconnected")
            result += part
        return result
    length = struct.unpack("<i", recv(4))[0]
    raw = recv(length)
    return struct.unpack("<ii", raw[:8])[0], raw[8:-2].decode(errors="replace")
def command(cmd):
    with socket.create_connection(("127.0.0.1", 25576), timeout=5) as s:
        ident, _ = packet(s, 11, 3, "sovereignty-local-smoke")
        if ident != 11: raise RuntimeError("RCON auth failed")
        return packet(s, 12, 2, cmd)[1]

def launch():
    gradle = str(pathlib.Path("gradlew.bat").resolve()) if os.name == "nt" else "./gradlew"
    p = subprocess.Popen([gradle, "runServer", "-PsovereigntySmoke=" + run.name, "--console=plain"], stdout=subprocess.PIPE,
                         stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace", bufsize=1,
                         start_new_session=True)
    q = queue.Queue()
    def read():
        with (run / "smoke.log").open("a", encoding="utf-8") as f:
            for line in p.stdout:
                print(line, end="", flush=True); f.write(line); f.flush(); q.put(line)
        q.put(None)
    threading.Thread(target=read, daemon=True).start()
    return p, q

def saved():
    data = json.loads((run / "world/data/artificial-sovereignty.json").read_text())
    assert data["formatVersion"] >= 2
    return data["kingdoms"]

def wait_for(label, seconds, check, interval=1):
    """Polls check() until it returns a truthy value; bounded so a broken mechanic fails fast."""
    deadline = time.monotonic() + seconds
    last = None
    while time.monotonic() < deadline:
        last = check()
        if last: return last
        time.sleep(interval)
    raise RuntimeError(label + " timed out")

def serve(name, decision, objective):
    phase.update(name=name, decision=decision)
    def applied():
        if name not in served: command("sovereignty review")
        return objective in command("sovereignty status")
    wait_for("decision " + name, 60, applied, 2)

def failures():
    return int(re.search(r"Requests: \d+ failures: (\d+)", command("sovereignty inspect smoke")).group(1))

KING = "@e[tag=as_smoke,tag=artificial_sovereignty_king,limit=1]"
def king_pos():
    found = re.findall(r"(-?\d+(?:\.\d+)?)d", command("data get entity " + KING + " Pos"))
    x, y, z = (float(v) for v in found[:3])
    return int(x // 1), int(y // 1), int(z // 1)
def count(selector):
    reply = command("execute if entity " + selector)
    match = re.search(r"count: (\d+)", reply, re.I)
    return int(match.group(1)) if match else 0

p, q = launch()
try:
    deadline = time.monotonic() + 180
    while time.monotonic() < deadline:
        try: line = q.get(timeout=1)
        except queue.Empty: continue
        if line is None: raise RuntimeError("Dedicated server exited before startup")
        if "Done (" in line: break
    else: raise RuntimeError("Dedicated server startup timeout")
    for _ in range(15):
        try:
            print(command("forceload add 1024 1024"))
            print(command("forceload add 1280 1280"))
            break
        except (OSError, RuntimeError): time.sleep(1)
    else: raise RuntimeError("Could not connect RCON")
    def spawned():
        command("sovereignty review")
        status = command("sovereignty status")
        return "wave1-idle" in status and "rival-wave1" in status and "workers=1" in status
    wait_for("Kings spawning", 90, spawned, 4)
    print(command("time set day"))
    kx, ky, kz = king_pos()
    print("King at", kx, ky, kz)

    # 1-3. Gathering, workstation and livestock fixtures around the King, inside its claim.
    tree = [(kx - 4, ky + dy, kz - 4) for dy in range(4)]
    for action in ["kill @e[type=minecraft:cow]", "kill @e[type=minecraft:sheep]", "kill @e[type=minecraft:item]",
                   f"fill {kx-6} {ky+2} {kz-6} {kx-2} {ky+4} {kz-2} minecraft:oak_leaves[distance=1,persistent=false]",
                   f"fill {kx-4} {ky} {kz-4} {kx-4} {ky+3} {kz-4} minecraft:oak_log",
                   f"setblock {kx+2} {ky} {kz-3} minecraft:stonecutter",
                   # A small pen keeps the pair together, as on a real farm, while earlier steps run.
                   f"fill {kx-4} {ky} {kz+1} {kx+1} {ky} {kz+4} minecraft:oak_fence outline",
                   f"summon minecraft:cow {kx-2} {ky} {kz+2}", f"summon minecraft:cow {kx-1} {ky} {kz+3}",
                   f"summon minecraft:sheep {kx+3} {ky} {kz} {{NoAI:1b}}"]:
        print(command(action))
    assert count("@e[type=minecraft:cow]") == 2 and count("@e[type=minecraft:sheep]") == 1
    serve("gather", {"objective": "wave1-gather", "behavior": GATHER, "kingBehavior": "gather"}, "wave1-gather")
    def gathered():
        inspection = command("sovereignty inspect smoke")
        return inspection if "King behavior: gather state=stopped" in inspection else None
    inspection = wait_for("gather behavior", 180, gathered)
    print(inspection)
    inventory = inspection.split("King inventory: ")[1].split("\n")[0]
    king_nbt = command("data get entity " + KING)
    print(king_nbt)
    problems = []
    if "minecraft:oak_log=4" not in inventory: problems.append("fell_tree did not yield 4 oak_log")
    for x, y, z in tree:
        if "Test passed" not in command(f"execute if block {x} {y} {z} minecraft:air"): problems.append(f"log left at {x},{y},{z}")
    stacks = re.findall(r'\{(?:[^{}]|\{[^{}]*\})*\}', king_nbt.split("Inventory:", 1)[-1])
    if not any('"minecraft:iron_axe"' in s and re.search(r'"minecraft:damage": ?[1-9]', s) for s in stacks):
        problems.append("felling did not wear the selected iron_axe")
    if "minecraft:stone=1" not in inventory or "minecraft:stone_bricks=1" not in inventory:
        problems.append("stonecut did not turn one stone into stone_bricks")
    if "minecraft:white_wool=" not in inventory: problems.append("shear + collect gave no white_wool")
    if "minecraft:wheat=" in inventory: problems.append("breed did not consume both wheat")
    if problems: raise RuntimeError("; ".join(problems) + " :: " + inventory)
    wait_for("baby cow", 60, lambda: count("@e[type=minecraft:cow]") == 3)
    print("Felling, tool selection, stonecutting, shearing and breeding passed")

    # 4. Travel ~100 blocks east through force-loaded chunks, then explore past a planted landmark.
    dest_x, dest_z = kx + 100, kz
    print(command(f"forceload add {kx-16} {kz-16} {dest_x+48} {kz+16}"))
    for action in [f"setblock {dest_x+6} {ky} {dest_z+3} minecraft:oak_log",
                   f"setblock {dest_x+8} {ky-1} {dest_z-3} minecraft:water"]:
        print(command(action))
    journey = {"id": "journey", "initialState": "go", "states": {
        "go": state("travel", {"x": str(dest_x), "z": str(dest_z)}, "look", 2),
        "look": state("explore", {"direction": "east", "distance": "16"}, "STOP")}}
    serve("journey", {"objective": "wave1-journey", "behavior": journey, "kingBehavior": "journey"}, "wave1-journey")
    wait_for("journey behavior", 300, lambda: "King behavior: journey state=stopped" in command("sovereignty inspect smoke"), 2)
    x, _, z = king_pos()
    if not (dest_x - 12 <= x <= dest_x + 40 and abs(z - dest_z) <= 16):
        raise RuntimeError(f"King ended at {x},{z}, not near travel destination {dest_x},{dest_z}")
    print("Travel and exploration passed")

    # 5. One decision touching every new management and diplomacy field.
    serve("chores1", {"objective": "wave1-chores1", "behavior": CHORES_V1}, "wave1-chores1")
    serve("chores2", {"objective": "wave1-chores2", "behavior": CHORES_V2}, "wave1-chores2")
    worker = re.search(r"^([0-9a-f-]{36}) ", command("sovereignty inspect smoke"), re.M).group(1)
    before = failures()
    composite = {"objective": "wave1-composite",
                 "templates": {"rollback": {"chores": 1}, "retire": ["gather"]},
                 "assign": {worker: {"template": "chores", "args": {"note": "wave1"}}},
                 "departments": {"builders": {"members": [worker], "officers": [worker], "permissions": ["report"],
                                              "workerQuota": 1, "defaultTemplate": "chores"}},
                 "tasks": [{"id": "t1", "description": "cut stone", "department": "builders", "priority": 7},
                           {"id": "t2", "description": "after t1", "dependsOn": ["t1"]}],
                 "places": {"granary": {"x": kx, "y": ky, "z": kz, "note": "wave1"}},
                 "treaties": {"propose": [{"id": "pact_1", "with": "rival", "terms": "Peace on the plains.", "expiresDay": 40}]}}
    serve("composite", composite, "wave1-composite")
    if failures() != before: raise RuntimeError("Composite decision was rejected")
    wait_for("worker task", 60, lambda: re.search(worker + r" \S+ template=chores .*state=stopped", command("sovereignty inspect smoke")))
    print("Composite decision passed")

    # 6. A malformed decision is rejected whole: no objective, place or assignment change.
    phase.update(name="malformed", decision={"objective": "should-not-apply",
        "places": {"bad_place": {"x": kx, "y": ky, "z": kz}},
        "assign": {worker: {"template": "missing_template"}}})
    def rejected():
        if "malformed" not in served: command("sovereignty review")
        return failures() == before + 1
    wait_for("malformed decision", 60, rejected, 2)
    status = command("sovereignty status")
    if "should-not-apply" in status or "wave1-composite" not in status: raise RuntimeError("Rejected decision mutated objective: " + status)
    print("Malformed decision rejection passed")

    command("stop")
    p.wait(timeout=60)
    assert p.returncode == 0
    smoke = saved()["smoke"]
    rival = saved()["rival"]
    assert smoke["objective"] == "wave1-composite"
    assert smoke["history"].count("decision_rejected") == 1, smoke["history"]
    assert "gather" not in smoke["templates"] and "journey" in smoke["templates"]
    assert smoke["templates"]["chores"]["initialState"] == "claim"
    assert smoke["reports"]["journey"]["successes"] >= 2 and smoke["reports"]["journey"]["failures"] == 0, smoke["reports"]["journey"]
    places = smoke["geography"]["places"]
    assert "granary" in places and "bad_place" not in places, places
    features = smoke["geography"]["features"]
    assert any(abs(f["x"] - dest_x) <= 40 and abs(f["z"] - dest_z) <= 16 for f in features), features
    citizen = next(w for w in smoke["workers"] if w["uuid"] == worker)
    assert citizen["template"] == "chores" and citizen["arguments"] == {"note": "wave1"}, citizen
    board = smoke["management"]
    assert board["tasks"]["t1"]["status"].lower() == "done", board["tasks"]
    assert board["tasks"]["t2"]["status"].lower() == "open", board["tasks"]
    assert worker in board["departments"]["builders"]["members"], board["departments"]
    assert "pact_1" in json.dumps(smoke["civic"]["treaties"]) and "pact_1" in json.dumps(rival["civic"]["treaties"])
    print("Persisted geography, templates, tasks, departments and treaties passed")
    print("Sovereignty wave-1 dedicated-server smoke test passed")
finally:
    mock.shutdown()
    if p.poll() is None:
        if os.name == "nt":
            subprocess.run(["taskkill", "/F", "/T", "/PID", str(p.pid)])
        else:
            import signal
            os.killpg(p.pid, signal.SIGTERM)
PY
