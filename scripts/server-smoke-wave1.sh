#!/usr/bin/env bash
set -euo pipefail
# Wave-1 mechanics against real blocks and entities. Owns an isolated disposable run directory,
# never a real world. Uses the same ports as server-smoke.sh, so never run both at once.
RUN=smoke-run-wave1
. "$(dirname "$0")/smoke-lib.sh"
smoke_prepare_run_dir "$RUN" 'pause-when-empty-seconds=0\ndifficulty=peaceful\n'
RUN="$RUN" "$PYTHON" - <<'PY'
import http.server, json, os, pathlib, queue, re, socket, struct, subprocess, threading, time
import sys
sys.path.insert(0, os.environ["SMOKE_LIB_DIR"])
from smoke_common import forceload_smoke_area, kill, launch as smoke_launch, rcon_command, wait_ready

run = pathlib.Path(os.environ["RUN"])
config = {
    "rules": {"recruitmentBread": 5, "dailyUpkeepBread": 1, "minimumBedLight": 5,
              "requireDedicatedBed": True, "requireSafeBed": True, "allowPlayerHostility": False,
              "allowKingWarfare": False, "allowPlayerJoining": False, "kingLabours": True},
    "limits": {"maxTotalVillagers": 8, "maxVillagersPerKing": 8, "maxRequestsPerMinute": 60,
               "reviewIntervalDays": 1, "maxBehaviorStepsPerTick": 2},
    "kings": [{"id": "smoke", "enabled": True, "provider": "ollama", "model": "test-model",
               "endpoint": "http://127.0.0.1:25577", "apiKeyEnvironmentVariable": "",
               "cliCommand": [], "startingVillagers": 2, "startingBread": 10, "deathPolicy": "succession",
               "startingItems": {"iron_axe": 1, "stone": 2, "shears": 1, "wheat": 2, "cobblestone": 16, "iron_pickaxe": 1}, "starterBeds": 1},
              {"id": "rival", "enabled": True, "provider": "ollama", "model": "test-rival",
               "endpoint": "http://127.0.0.1:25577", "apiKeyEnvironmentVariable": "", "cliCommand": [],
               "startingVillagers": 1, "startingBread": 10, "deathPolicy": "collapse"}]
}
(run / "config/artificial-sovereignty/config.json").write_text(json.dumps(config))
# The scenarios place Kings side by side and use their claims at once: no separation, no scouting.
(run / "config/artificial-sovereignty/gameplay").mkdir(parents=True, exist_ok=True)
(run / "config/artificial-sovereignty/gameplay/settlement.json").write_text(json.dumps({"minKingdomSeparation": 0, "scoutingDays": 0}))

def state(action, args, nxt, retries=None):
    s = {"action": action, "arguments": args, "onSuccess": nxt, "onFailure": nxt}
    if retries: s["maxRetries"] = retries
    return s

HOLD = {"id": "hold", "initialState": "rest", "states": {
    "rest": {"action": "wait", "arguments": {"ticks": "2400"}, "onSuccess": "rest", "onFailure": "rest"}}}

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

def command(cmd):
    return rcon_command(cmd)

def launch():
    return smoke_launch(run, "-PsovereigntySmoke=" + run.name)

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
    wait_ready(q)
    forceload_smoke_area(command)
    def spawned():
        command("sovereignty review")
        status = command("sovereignty status")
        return "wave1-idle" in status and "rival-wave1" in status and "workers=1" in status
    wait_for("Kings spawning", 90, spawned, 4)
    print(command("time set day"))
    kx, ky, kz = king_pos()
    print("King at", kx, ky, kz)

    # The idle citizen would run settle_in and chop the test tree too; give it a job that only waits.
    hold_worker = re.search(r"^([0-9a-f-]{36}) ", command("sovereignty inspect smoke"), re.M).group(1)
    # The King holds still too, so the fixtures built around it stay within its reach.
    serve("hold", {"objective": "wave1-hold", "behavior": HOLD, "assignments": {hold_worker: "hold"}, "kingBehavior": "hold"}, "wave1-hold")
    wait_for("citizen holding", 30, lambda: re.search(hold_worker + r" \S+ template=hold ", command("sovereignty inspect smoke")))
    # A path the old routine started can still be walked out after the switch; wait until the King stands still.
    settled = []
    def standing():
        settled.append(king_pos())
        return len(settled) > 2 and settled[-1] == settled[-2] == settled[-3]
    wait_for("King standing still", 60, standing, 1)
    kx, ky, kz = settled[-1]
    print("King holding at", kx, ky, kz)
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
    # The idle citizen runs the default settle_in routine and may chop a log off this tree first; count both.
    worker_nbt = command("data get entity @e[tag=as_smoke,tag=artificial_sovereignty_worker,limit=1] Inventory")
    worker_logs = sum(int(c.group(1)) for stack in re.findall(r'\{[^{}]*\}', worker_nbt)
                      if '"minecraft:oak_log"' in stack and (c := re.search(r'count: (\d+)', stack)))
    king_logs = int(m.group(1)) if (m := re.search(r"minecraft:oak_log=(\d+)", inventory)) else 0
    if king_logs + worker_logs != 4: problems.append(f"fell_tree did not yield 4 oak_log (King {king_logs}, citizen {worker_logs})")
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

    # 3b. Stranded on a forest canopy (every way off is a long drop), the King breaks the leaves under it and walks home.
    print(command(f"fill {kx+5} {ky+5} {kz-2} {kx+9} {ky+5} {kz+2} minecraft:oak_leaves[distance=1,persistent=false]"))
    print(command(f"tp {KING} {kx+7} {ky+6} {kz}"))
    down = {"id": "down", "initialState": "go", "states": {"go": state("travel", {"x": str(kx), "z": str(kz)}, "STOP", 2)}}
    serve("canopy", {"objective": "wave1-canopy", "behavior": down, "kingBehavior": "down"}, "wave1-canopy")
    wait_for("canopy behavior", 120, lambda: "King behavior: down state=stopped" in command("sovereignty inspect smoke"), 2)
    x, y, z = king_pos()
    if y > ky + 1 or abs(x - kx) > 3 or abs(z - kz) > 3:
        raise RuntimeError(f"King stayed stranded at {x},{y},{z} instead of coming down to {kx},{ky},{kz}")
    print("Canopy rescue passed at", x, y, z)

    # 3c. No path: the King digs into a sealed stone room, then pillars up onto a 6-block column.
    print(command(f"fill {kx+4} {ky} {kz-2} {kx+14} {ky+3} {kz+2} minecraft:stone hollow"))
    into = {"id": "into", "initialState": "go", "states": {"go": state("move_to", {"x": str(kx+12), "y": str(ky+1), "z": str(kz)}, "STOP", 3)}}
    serve("dig", {"objective": "wave1-dig", "behavior": into, "kingBehavior": "into"}, "wave1-dig")
    try:
        wait_for("dig behavior", 180, lambda: "King behavior: into state=stopped" in command("sovereignty inspect smoke"), 2)
    except RuntimeError:
        print("King at", king_pos(), command("sovereignty inspect smoke"))
        raise
    x, y, z = king_pos()
    if not (kx+8 < x < kx+14 and abs(z - kz) < 2):
        raise RuntimeError(f"King did not dig into the stone room: at {x},{y},{z}")
    print("Dig-through passed at", x, y, z)
    print(command(f"tp {KING} {kx} {ky} {kz}"))
    print(command(f"fill {kx-6} {ky} {kz} {kx-6} {ky+5} {kz} minecraft:stone"))
    up = {"id": "up", "initialState": "go", "states": {"go": state("move_to", {"x": str(kx-6), "y": str(ky+6), "z": str(kz)}, "STOP", 3)}}
    serve("pillar", {"objective": "wave1-pillar", "behavior": up, "kingBehavior": "up"}, "wave1-pillar")
    try:
        wait_for("pillar behavior", 180, lambda: "King behavior: up state=stopped" in command("sovereignty inspect smoke"), 2)
    except RuntimeError:
        print("King at", king_pos(), command("sovereignty inspect smoke"))
        raise
    x, y, z = king_pos()
    if y < ky + 5:
        raise RuntimeError(f"King did not climb to the column top: at {x},{y},{z}")
    print("Pillar climb passed at", x, y, z)
    print(command(f"tp {KING} {kx} {ky} {kz}"))
    # Clear both test structures so later walks are not blocked by them.
    print(command(f"fill {kx+4} {ky} {kz-2} {kx+14} {ky+3} {kz+2} minecraft:air"))
    print(command(f"fill {kx-6} {ky} {kz} {kx-6} {ky+6} {kz} minecraft:air"))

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

    # 6. A decision with two bad fields is rejected whole: no objective, place or assignment change.
    phase.update(name="malformed", decision={"objective": "should-not-apply",
        "places": {"bad_place": {"x": kx, "y": ky, "z": kz}},
        "assign": {worker: {"template": "missing_template"}},
        "plan": {"steps": ["no goal given"]}})
    def rejected():
        if "malformed" not in served: command("sovereignty review")
        return failures() >= before + 1
    wait_for("malformed decision", 60, rejected, 2)
    status = command("sovereignty status")
    if "should-not-apply" in status or "wave1-composite" not in status: raise RuntimeError("Rejected decision mutated objective: " + status)
    print("Malformed decision rejection passed")

    # 7. One bad field is dropped and the rest of the decision still applies.
    phase.update(name="salvage", decision={"objective": "wave1-salvaged",
        "places": {"kept_place": {"x": kx, "y": ky, "z": kz}},
        "assign": {worker: {"template": "missing_template"}}})
    def salvaged():
        if "salvage" not in served: command("sovereignty review")
        return "wave1-salvaged" in command("sovereignty status")
    wait_for("salvaged decision", 60, salvaged, 2)
    print("Partial decision salvage passed")

    command("stop")
    p.wait(timeout=60)
    assert p.returncode == 0
    smoke = saved()["smoke"]
    rival = saved()["rival"]
    assert smoke["objective"] == "wave1-salvaged"
    # Memory is Markdown day files: "- <time> day <n> [<category>] <summary>".
    journal = [{"category": match.group(1)} for day in sorted((run / "world/data/artificial-sovereignty/memory/smoke/short-term").glob("day-*.md"))
               for match in [re.match(r"- \S+ day -?\d+ \[([a-z0-9_]+)] ", line) for line in day.read_text().splitlines()] if match]
    rejections = [event for event in journal if event["category"] == "decision_rejected"]
    assert len(rejections) >= 2, rejections
    assert "gather" not in smoke["templates"] and "journey" in smoke["templates"]
    assert smoke["templates"]["chores"]["initialState"] == "claim"
    assert smoke["reports"]["journey"]["successes"] >= 2 and smoke["reports"]["journey"]["failures"] == 0, smoke["reports"]["journey"]
    places = smoke["geography"]["places"]
    assert "granary" in places and "kept_place" in places and "bad_place" not in places, places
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
    kill(p)
PY
