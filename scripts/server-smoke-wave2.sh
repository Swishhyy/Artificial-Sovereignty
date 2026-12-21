#!/usr/bin/env bash
set -euo pipefail
# Wave-2 mechanics (identity, portals, combat, war, storage and hauling, contracts, recall, housing, succession)
# against real blocks, entities and inventories. Owns an isolated disposable run directory, never a real world.
# Uses the same ports as server-smoke.sh and server-smoke-wave1.sh, so never run them at the same time.
RUN=smoke-run-wave2
. "$(dirname "$0")/smoke-lib.sh"
# No player ever joins, so the vanilla empty-server pause is off. Easy, not peaceful: peaceful removes the hostile husk the combat check fights. Mob spawning is switched off over RCON.
smoke_prepare_run_dir "$RUN" 'pause-when-empty-seconds=0\ndifficulty=easy\n'
RUN="$RUN" "$PYTHON" - <<'PY'
import http.server, json, os, pathlib, queue, re, socket, struct, subprocess, threading, time
import sys
sys.path.insert(0, os.environ["SMOKE_LIB_DIR"])
from smoke_common import forceload_smoke_area, kill, launch as smoke_launch, rcon_command, wait_ready

run = pathlib.Path(os.environ["RUN"])
config = {
    "rules": {"recruitmentBread": 5, "dailyUpkeepBread": 1, "minimumBedLight": 5,
              "requireDedicatedBed": True, "requireSafeBed": True, "allowPlayerHostility": False,
              "allowKingWarfare": True, "allowPlayerJoining": False, "kingLabours": True},
    "limits": {"maxTotalVillagers": 8, "maxVillagersPerKing": 8, "maxRequestsPerMinute": 60,
               "reviewIntervalDays": 1, "maxBehaviorStepsPerTick": 2},
    "kings": [{"id": "smoke", "enabled": True, "provider": "ollama", "model": "test-model",
               "endpoint": "http://127.0.0.1:25577", "apiKeyEnvironmentVariable": "",
               "cliCommand": [], "startingVillagers": 2, "startingBread": 10, "deathPolicy": "succession",
               "startingItems": {"iron_sword": 1, "flint_and_steel": 1}, "starterBeds": 1},
              {"id": "rival", "enabled": True, "provider": "ollama", "model": "test-rival",
               "endpoint": "http://127.0.0.1:25577", "apiKeyEnvironmentVariable": "", "cliCommand": [],
               "startingVillagers": 1, "startingBread": 10, "deathPolicy": "collapse"}]
}
(run / "config/artificial-sovereignty/config.json").write_text(json.dumps(config))
# The scenarios place Kings side by side and use their claims at once: no separation, no scouting.
(run / "config/artificial-sovereignty/gameplay").mkdir(parents=True, exist_ok=True)
(run / "config/artificial-sovereignty/gameplay/settlement.json").write_text(json.dumps({"minKingdomSeparation": 0, "scoutingDays": 0}))
# A fast bed recheck so the housing loss shows within seconds instead of the default 600 ticks.
(run / "config/artificial-sovereignty/gameplay/housing.json").write_text(json.dumps({"checkIntervalTicks": 100}))

def state(action, args, nxt, retries=None):
    s = {"action": action, "arguments": args, "onSuccess": nxt, "onFailure": nxt}
    if retries: s["maxRetries"] = retries
    return s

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
            decision = {"objective": "rival-wave2"}
        elif phase["decision"] is not None and phase["name"] not in served:
            # Each phase decision is served once, so scheduled reviews never reassign a running King.
            decision = phase["decision"]
            served.append(phase["name"])
        else:
            decision = {} if served else {"objective": "wave2-idle"}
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

def saved_live():
    """saved() while the server runs; the periodic writer may be mid-write, so retry briefly."""
    for _ in range(10):
        try: return saved()
        except (OSError, ValueError): time.sleep(0.5)
    return saved()

def wait_for(label, seconds, check, interval=1):
    """Polls check() until it returns a truthy value; bounded so a broken mechanic fails fast."""
    deadline = time.monotonic() + seconds
    last = None
    while time.monotonic() < deadline:
        last = check()
        if last: return last
        time.sleep(interval)
    raise RuntimeError(label + " timed out")

def settle(seconds, check, interval=1):
    """wait_for that gives up quietly; the following check() records the outcome."""
    try: return wait_for("settle", seconds, check, interval)
    except RuntimeError: return None

def serve(name, decision, objective):
    phase.update(name=name, decision=decision)
    def applied():
        if name not in served: command("sovereignty review")
        return objective in command("sovereignty status")
    wait_for("decision " + name, 60, applied, 2)

def failures():
    return int(re.search(r"Requests: \d+ failures: (\d+)", command("sovereignty inspect smoke")).group(1))

def prompt_since(mark, model, text):
    """True once a provider request for model, made after calls[mark], contains text."""
    return any(c.get("model") == model and text in json.dumps(c) for c in calls[mark:])

KING = "@e[tag=as_smoke,tag=artificial_sovereignty_king,limit=1]"
def king_pos():
    found = re.findall(r"(-?\d+(?:\.\d+)?)d", command("data get entity " + KING + " Pos"))
    x, y, z = (float(v) for v in found[:3])
    return int(x // 1), int(y // 1), int(z // 1)
def count(selector):
    reply = command("execute if entity " + selector)
    match = re.search(r"count: (\d+)", reply, re.I)
    return int(match.group(1)) if match else 0
def stacks(nbt):
    return re.findall(r'\{(?:[^{}]|\{[^{}]*\})*\}', nbt)
def damaged(nbt, item):
    return any('"minecraft:' + item + '"' in s and re.search(r'"minecraft:damage": ?[1-9]', s) for s in stacks(nbt))
def chest_count(x, y, z, item):
    total = 0
    for s in stacks(command(f"data get block {x} {y} {z} Items")):
        if '"minecraft:' + item + '"' in s: total += int(re.search(r"count: ?(\d+)", s).group(1))
    return total
def passed(cmd):
    return "Test passed" in command(cmd)

# Checks record and continue, so one broken mechanic does not hide the others; the run fails at the end.
# known_bug marks an assertion that currently fails because of a reported mod bug: it is still evaluated and
# printed as KNOWN MOD BUG, but does not fail the run. Remove the marker once the mod is fixed.
results = {}
known_bugs = []
def check(name, ok, detail="", known_bug=None):
    if not ok and known_bug:
        known_bugs.append(name)
        print("KNOWN MOD BUG " + name + " (" + known_bug + ") :: " + str(detail)[:1500], flush=True)
        return
    results[name] = bool(ok)
    print(("PASS " if ok else "FAIL ") + name + ("" if ok else " :: " + str(detail)[:1500]), flush=True)

p, q = launch()
try:
    wait_ready(q)
    forceload_smoke_area(command)
    # Keep the world still: no natural hostiles, no night. Both rule spellings are tried; the unknown one just errors.
    for rule in ["doMobSpawning false", "spawn_mobs false", "doDaylightCycle false", "advance_time false"]:
        print(command("gamerule " + rule))
    print(command("time set day"))
    def spawned():
        command("sovereignty review")
        status = command("sovereignty status")
        return "wave2-idle" in status and "rival-wave2" in status and "smoke [ollama] king=spawned" in status and re.search(r"smoke \[.*workers=1", status)
    wait_for("Kings spawning", 120, spawned, 4)
    inspection = command("sovereignty inspect smoke")
    worker = re.search(r"^([0-9a-f-]{36}) ", inspection, re.M).group(1)
    kx, ky, kz = king_pos()
    print("King at", kx, ky, kz, "worker", worker)
    print(command(f"forceload add {kx-24} {kz-24} {kx+24} {kz+24}"))
    WORKER = "@e[tag=as_smoke,tag=artificial_sovereignty_worker,limit=1]"

    # 1. Identity: a valid identity renames the King and its citizens on their real name tags.
    serve("identity", {"objective": "wave2-identity", "identity": {"name": "Ashen Vale",
          "colors": {"primary": "#aa3311", "secondary": "#ffd700"}, "emblem": "oak",
          "settlementNames": {"home": "Old Hearth"}}}, "wave2-identity")
    def renamed():
        return ("of Ashen Vale" in command("data get entity " + KING + " CustomName")
                and "of Ashen Vale" in command("data get entity " + WORKER + " CustomName"))
    settle(20, renamed)
    check("identity: King and citizen name tags carry the adopted name", renamed(),
          command("data get entity " + KING + " CustomName") + command("data get entity " + WORKER + " CustomName"))

    # 2. Dimensions: light a real obsidian frame with the King's real flint and steel.
    px, pz = kx - 6, kz - 8
    # An idle King runs settle_in, which explores; bring it back beside the frame it must light.
    print(command(f"tp {KING} {kx} {ky} {kz}"))
    for action in [f"fill {px} {ky} {pz} {px+3} {ky+4} {pz} minecraft:obsidian",
                   f"fill {px+1} {ky+1} {pz} {px+2} {ky+3} {pz} minecraft:air"]:
        print(command(action))
    portal = {"id": "portal", "initialState": "light", "states": {
        "light": state("light_portal", {"x": str(px+1), "y": str(ky+1), "z": str(pz)}, "STOP", 3)}}
    serve("portal", {"objective": "wave2-portal", "behavior": portal, "kingBehavior": "portal"}, "wave2-portal")
    settle(90, lambda: "King behavior: portal state=stopped" in command("sovereignty inspect smoke"), 2)
    portal_blocks = sum(passed(f"execute if block {px+dx} {ky+dy} {pz} minecraft:nether_portal") for dx in (1, 2) for dy in (1, 2, 3))
    king_nbt = command("data get entity " + KING)
    check("dimensions: light_portal fills the 2x3 frame with nether_portal blocks", portal_blocks == 6, f"{portal_blocks}/6 portal blocks")
    check("dimensions: lighting wore the carried flint_and_steel", damaged(king_nbt, "flint_and_steel"), king_nbt)
    # Close the portal again so later walking cannot carry the King into the nether.
    print(command(f"fill {px+1} {ky+1} {pz} {px+2} {ky+3} {pz} minecraft:air"))
    in_overworld = passed("execute in minecraft:overworld if entity @e[tag=as_smoke,tag=artificial_sovereignty_king,distance=0..]")
    check("dimensions: light_portal leaves the lighter in its own dimension (only use_portal travels)", in_overworld,
          command("data get entity " + KING + " Pos") + " PortalCooldown " + command("data get entity " + KING + " PortalCooldown"))
    if not in_overworld:
        # Bring the King home so the overworld checks below still run.
        print(command(f"execute in minecraft:overworld run tp {KING} {kx} {ky} {kz}"))
        settle(10, lambda: passed("execute in minecraft:overworld if entity @e[tag=as_smoke,tag=artificial_sovereignty_king,distance=0..]"))

    # 3. Military: equip the real iron sword and kill a hostile husk with real blows.
    cx, cy, cz = king_pos()
    hx, hz = cx + 4, cz
    print("King at", cx, cy, cz, "husk at", hx, cy, hz)
    print(command(f"summon minecraft:husk {hx} {cy} {hz} {{NoAI:1b,PersistenceRequired:1b}}"))
    check("military fixture: one husk present", count("@e[type=minecraft:husk]") == 1)
    fight = {"id": "fight", "initialState": "arm", "states": {
        "arm": state("equip", {"item": "iron_sword"}, "hit1")}}
    for i in range(1, 7):
        fight["states"][f"hit{i}"] = {"action": "attack", "arguments": {}, "onSuccess": f"hit{i+1}" if i < 6 else "STOP", "onFailure": "STOP"}
    serve("fight", {"objective": "wave2-fight", "behavior": fight, "kingBehavior": "fight"}, "wave2-fight")
    settle(120, lambda: "King behavior: fight state=stopped" in command("sovereignty inspect smoke"), 2)
    king_nbt = command("data get entity " + KING)
    check("military: the husk was killed", count("@e[type=minecraft:husk]") == 0,
          f"King {king_pos()} husk {command('data get entity @e[type=minecraft:husk,limit=1] Pos')} :: " + command("sovereignty inspect smoke"))
    check("military: blows wore the held iron_sword", damaged(king_nbt, "iron_sword"), king_nbt)

    # 4. Logistics: register two real chests, then haul 8 cobblestone between them on foot.
    sx, sy, sz = kx - 6, ky, kz + 6
    dx_, dz_ = kx - 6, kz + 9
    for action in [f"setblock {sx} {sy} {sz} minecraft:chest{{Items:[{{Slot:0b,id:\"minecraft:cobblestone\",count:20}}]}}",
                   f"setblock {dx_} {sy} {dz_} minecraft:chest"]:
        print(command(action))
    check("logistics fixture: source chest holds 20 cobblestone", chest_count(sx, sy, sz, "cobblestone") == 20)
    before = failures()
    serve("storage", {"objective": "wave2-storage", "storage": {"src": {"x": sx, "y": sy, "z": sz, "category": "stone"},
          "dst": {"x": dx_, "y": sy, "z": dz_}}}, "wave2-storage")
    check("logistics: storage registration accepted", failures() == before)
    haul = {"id": "haul", "initialState": "count", "states": {
        "count": {"action": "inventory_storage", "arguments": {"name": "src"}, "onSuccess": "carry", "onFailure": "STOP", "maxRetries": 3},
        "carry": {"action": "haul", "arguments": {"from": "src", "to": "dst", "item": "cobblestone", "count": "8"},
                  "onSuccess": "STOP", "onFailure": "STOP", "maxRetries": 3}}}
    serve("haul", {"objective": "wave2-haul", "behavior": haul, "kingBehavior": "haul"}, "wave2-haul")
    settle(120, lambda: "King behavior: haul state=stopped" in command("sovereignty inspect smoke"), 2)
    src, dst = chest_count(sx, sy, sz, "cobblestone"), chest_count(dx_, sy, dz_, "cobblestone")
    carried = "minecraft:cobblestone=" in command("sovereignty inspect smoke").split("King inventory: ")[1].split("\n")[0]
    check("logistics: haul moved exactly 8 cobblestone between the real chests", src == 12 and dst == 8 and not carried,
          f"src={src} dst={dst} hauler still carries={carried}")
    # store: take 4 back out of dst by hand, then put them into src with the store primitive.
    stash = {"id": "stash", "initialState": "take", "states": {
        "take": {"action": "transfer_items", "arguments": {"item": "cobblestone", "count": "4", "target": "chest", "direction": "take",
                 "x": str(dx_), "y": str(sy), "z": str(dz_)}, "onSuccess": "put", "onFailure": "STOP", "maxRetries": 3},
        "put": {"action": "store", "arguments": {"storage": "src", "item": "cobblestone"}, "onSuccess": "STOP", "onFailure": "STOP", "maxRetries": 3}}}
    serve("stash", {"objective": "wave2-stash", "behavior": stash, "kingBehavior": "stash"}, "wave2-stash")
    settle(120, lambda: "King behavior: stash state=stopped" in command("sovereignty inspect smoke"), 2)
    src, dst = chest_count(sx, sy, sz, "cobblestone"), chest_count(dx_, sy, dz_, "cobblestone")
    check("logistics: store put the carried cobblestone into the named storage", src == 16 and dst == 4, f"src={src} dst={dst}")
    # craft storage=: from 80 blocks away the King walks home, takes birch logs, makes planks, sticks and a table, and crafts.
    print(command(f"forceload add {kx-16} {kz-16} {kx+96} {kz+16}"))
    print(command(f"item replace block {sx} {sy} {sz} container.20 with minecraft:birch_log 3"))
    print(command(f"tp {KING} {kx+80} {ky} {kz}"))
    tool = {"id": "tool", "initialState": "make", "states": {
        "make": {"action": "craft", "arguments": {"item": "wooden_pickaxe", "storage": "src"}, "onSuccess": "put", "onFailure": "STOP", "maxRetries": 3},
        "put": {"action": "store", "arguments": {"storage": "src", "item": "wooden_pickaxe"}, "onSuccess": "STOP", "onFailure": "STOP", "maxRetries": 3}}}
    serve("tool", {"objective": "wave2-tool", "behavior": tool, "kingBehavior": "tool"}, "wave2-tool")
    settle(240, lambda: "King behavior: tool state=stopped" in command("sovereignty inspect smoke"), 2)
    check("crafting: a far King fetches birch logs from storage and crafts a pickaxe at its own table",
          chest_count(sx, sy, sz, "wooden_pickaxe") == 1, command("sovereignty inspect smoke")[-1500:])
    # A starter library job is adopted by name with the King's values and becomes its own template.
    before = failures()
    serve("adopt", {"objective": "wave2-adopt", "adopt": {"hauler": {"as": "smoke_hauler", "from": "src", "to": "dst"}}}, "wave2-adopt")
    check("library: adopting a starter job is accepted", failures() == before)
    command("save-all flush")
    settle(20, lambda: "smoke_hauler" in saved_live().get("smoke", {}).get("templates", {}), 1)
    check("library: the adopted job is the kingdom's own template", "smoke_hauler" in saved_live().get("smoke", {}).get("templates", {}))

    # 5. Players: a contract is posted and visible through the player-facing /kingdom command.
    serve("contract", {"objective": "wave2-contract", "contracts": {"post": [{"id": "smoke_c", "description": "smoke",
          "deliver": {"wheat": 3}, "reward": {"bread": 1}, "expiresDay": 100000, "maxCompletions": 2}]}}, "wave2-contract")
    listing, info = command("kingdom list"), command("kingdom info smoke")
    check("players: contract accepted and listed", "1 open contracts" in listing and "smoke_c" in info, listing + info)

    # 6. Memory: a recall decision answers in the next review prompt.
    mark = len(calls)
    serve("recall", {"objective": "wave2-recall", "recall": {"query": "", "limit": 5}}, "wave2-recall")
    def recalled():
        if not prompt_since(mark, "test-model", "recalled events: recall"): command("sovereignty review")
        return prompt_since(mark, "test-model", "recalled events: recall")
    settle(40, recalled, 3)
    check("memory: recall answer reaches the next review", prompt_since(mark, "test-model", "recalled events: recall"))

    # 7. Military: a squad and a formal war declaration on the rival.
    mark = len(calls)
    serve("war", {"objective": "wave2-war", "military": {
        "squads": {"north": {"members": [worker], "leader": worker, "rally": {"x": kx + 5, "y": ky, "z": kz}}},
        "war": {"declare": ["rival"]}}}, "wave2-war")
    inspection = command("sovereignty inspect smoke")
    check("military: war declaration set the hostile stance", "king:rival=hostile" in inspection, inspection)
    def rival_told():
        if not prompt_since(mark, "test-rival", "war declared on us by"): command("sovereignty review")
        return prompt_since(mark, "test-rival", "war declared on us by")
    settle(40, rival_told, 3)
    check("military: the rival King is told of the declaration", prompt_since(mark, "test-rival", "war declared on us by"))

    # 8. A malformed wave-2 decision (a kingdom name with formatting codes) is rejected whole: no contract, peace or objective applied.
    before = failures()
    phase.update(name="malformed", decision={"objective": "should-not-apply",
        "contracts": {"post": [{"id": "bad_c", "description": "partial", "deliver": {"wheat": 1}, "reward": {"bread": 1}, "expiresDay": 100000, "maxCompletions": 1}]},
        "military": {"war": {"peace": ["rival"]}},
        "identity": {"name": "\u00a7cX"}})
    def rejected():
        if "malformed" not in served: command("sovereignty review")
        return failures() >= before + 1
    settle(60, rejected, 2)
    status, info, inspection = command("sovereignty status"), command("kingdom info smoke"), command("sovereignty inspect smoke")
    king_name = command("data get entity " + KING + " CustomName")
    check("malformed: rejected without partial changes",
          failures() == before + 1 and "should-not-apply" not in status and "wave2-war" in status and "bad_c" not in info
          and "king:rival=hostile" in inspection and "Ashen Vale" in king_name,
          f"failures {before}->{failures()} :: {status} :: {info} :: {king_name}")

    # 9. Housing: destroy the citizen's real bed; the next check makes it homeless.
    bed = next(w for w in saved_live()["smoke"]["workers"] if w["uuid"] == worker)["bed"]
    v = int(bed)
    def signed(n, bits): return n - (1 << bits) if n >= 1 << (bits - 1) else n
    bx, by, bz = signed((v >> 38) & ((1 << 26) - 1), 26), signed(v & 0xFFF, 12), signed((v >> 12) & ((1 << 26) - 1), 26)
    check("housing fixture: the saved bed is a real bed", passed(f"execute if block {bx} {by} {bz} #minecraft:beds"), (bx, by, bz))
    mark = len(calls)
    print(command(f"setblock {bx} {by} {bz} minecraft:air"))
    def homeless():
        if not prompt_since(mark, "test-model", "citizens housed, 1 homeless"): command("sovereignty review")
        return prompt_since(mark, "test-model", "citizens housed, 1 homeless")
    settle(40, homeless, 3)
    check("housing: the King's next review reports the citizen homeless", prompt_since(mark, "test-model", "citizens housed, 1 homeless"))
    # The state file is written about once a minute; wait for one that includes the loss.
    def persisted():
        smoke = saved_live()["smoke"]
        citizen = next((w for w in smoke["workers"] if w["uuid"] == worker), {})
        return smoke if citizen.get("bed") is None and (smoke.get("housing") or {}).get("problems") else None
    mid = settle(90, persisted, 5) or saved_live()["smoke"]
    citizen = next((w for w in mid["workers"] if w["uuid"] == worker), {})
    check("housing: saved state releases the bed and records the problem",
          citizen.get("bed") is None and any("bed" in p for p in (mid.get("housing") or {}).get("problems", [])), mid.get("housing"))

    # Saved wave-2 records, from the same periodic save, before succession resets the reign's promises.
    identity = mid.get("identity") or {}
    check("identity: saved", identity.get("name") == "Ashen Vale" and identity.get("primary") == "#aa3311"
          and identity.get("settlementNames", {}).get("home") == "Old Hearth", identity)
    military = mid.get("military") or {}
    check("military: saved combat record names the sword", any("with iron_sword" in c for c in military.get("combat", [])), military)
    check("military: saved war and squad", "rival" in military.get("wars", {})
          and military.get("squads", {}).get("north", {}).get("members") == [worker]
          and mid["government"]["relationships"].get("king:rival") == "hostile", military)
    sites = ((mid.get("construction") or {}).get("storage") or {}).get("sites", {})
    check("logistics: saved storage counts match the real chests", set(sites) - {"stores"} == {"src", "dst"}
          and 16 in sites["src"].get("counts", {}).values() and 4 in sites["dst"].get("counts", {}).values(), sites)
    board = ((mid.get("contracts") or {}).get("contracts") or {})
    check("players: saved contract", "smoke_c" in board and "bad_c" not in board and board["smoke_c"].get("completions") == 0, board)
    memory = mid.get("eventMemory") or {}
    check("memory: saved recall note", str(memory.get("recallNote", "")).startswith('recall ""'), memory.get("recallNote"))
    portals = (mid.get("portals") or {}).get("portals", [])
    check("dimensions: saved portal sighting", any(abs(pt.get("x", 1e9) - (px + 1)) <= 8 and abs(pt.get("z", 1e9) - pz) <= 8 for pt in portals), portals)
    rival = saved_live()["rival"]
    check("military: rival records the declaration", "declares war on rival" in json.dumps(rival), json.dumps(rival)[:1500])

    # 10. Succession: kill the King; the citizen is crowned and exactly one King of this kingdom exists.
    print(command("kill " + KING))
    def crowned():
        status = command("sovereignty status")
        return re.search(r"smoke \[ollama\] king=spawned.* workers=0", status)
    settle(30, crowned)
    check("succession: the citizen is crowned", crowned(), command("sovereignty status"))
    check("succession: exactly one King of the kingdom", count("@e[tag=as_smoke,tag=artificial_sovereignty_king]") == 1)
    check("succession: the new King is the former citizen", passed(f"execute as {worker} if entity @s[tag=artificial_sovereignty_king]"))

    command("stop")
    p.wait(timeout=60)
    assert p.returncode == 0
    final = saved()["smoke"]
    check("succession: saved generation 2 with the citizen as King", final["generation"] == 2 and final["kingUuid"] == worker
          and not final["workers"], {k: final.get(k) for k in ("generation", "kingUuid", "workers")})
    if known_bugs: print("Known mod bugs still present:", known_bugs)
    failed = [name for name, ok in results.items() if not ok]
    if failed: raise RuntimeError("Failed checks: " + "; ".join(failed))
    print("Sovereignty wave-2 dedicated-server smoke test passed")
finally:
    if results: print("Results:", json.dumps(results, indent=1))
    mock.shutdown()
    kill(p)
PY
