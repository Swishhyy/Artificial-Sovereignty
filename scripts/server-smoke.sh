#!/usr/bin/env bash
set -euo pipefail
# This script owns an isolated development run directory, never a real world.
. "$(dirname "$0")/smoke-lib.sh"
smoke_prepare_run_dir smoke-run
"$PYTHON" - <<'PY'
import http.server, json, os, re, pathlib, queue, socket, struct, subprocess, threading, time
import sys
sys.path.insert(0, os.environ["SMOKE_LIB_DIR"])
from smoke_common import forceload_smoke_area, kill, launch as smoke_launch, rcon_command, wait_ready

run = pathlib.Path("smoke-run")
config = {
    "rules": {"recruitmentBread": 5, "dailyUpkeepBread": 1, "minimumBedLight": 5,
              "requireDedicatedBed": True, "requireSafeBed": True, "allowPlayerHostility": False,
              "allowKingWarfare": False, "allowPlayerJoining": False, "kingLabours": True},
    "limits": {"maxTotalVillagers": 8, "maxVillagersPerKing": 8, "maxRequestsPerMinute": 4,
               "reviewIntervalDays": 1, "maxBehaviorStepsPerTick": 2},
    "kings": [{"id": "smoke", "enabled": True, "provider": "ollama", "model": "test-model",
               "endpoint": "http://127.0.0.1:25577", "apiKeyEnvironmentVariable": "",
               "cliCommand": [], "startingVillagers": 2, "startingBread": 10, "deathPolicy": "succession", "startingItems":{"oak_log":1,"raw_iron":1,"coal":1,"oak_door":1,"carrot":1}, "starterBeds":1},
              {"id":"rival", "enabled":True, "provider":"ollama", "model":"test-rival",
               "endpoint":"http://127.0.0.1:25577", "apiKeyEnvironmentVariable":"", "cliCommand":[],
               "startingVillagers":1, "startingBread":10, "deathPolicy":"collapse"}]
}
(run / "config/artificial-sovereignty/config.json").write_text(json.dumps(config))
# The scenarios place Kings side by side and use their claims at once: no separation, no scouting.
# Written to the old flat folder on purpose: the server must move it into gameplay/ on start.
(run / "config/artificial-sovereignty/settlement.json").write_text(json.dumps({"minKingdomSeparation": 0, "scoutingDays": 0}))
calls = []
class MockModel(http.server.BaseHTTPRequestHandler):
    def do_POST(self):
        if self.path != "/api/chat": self.send_error(404); return
        request = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        calls.append(request)
        decision = {"objective":"smoke-test-passed","message":"Mock sovereign initialized",
                    "behavior":{"id":"smoke_craft","initialState":"craft","states":{
                        "craft":{"action":"craft","arguments":{"item":"oak_planks"},"onSuccess":"find","onFailure":"find"},
                        "find":{"action":"find_block","arguments":{"block":"wheat","mature":"true"},"onSuccess":"crop","onFailure":"pause"},
                        "pause":{"action":"wait","arguments":{"ticks":"40"},"onSuccess":"find"},
                        "crop":{"action":"harvest","onSuccess":"buy","onFailure":"pause"},
                        "buy":{"action":"trade","arguments":{"king":"rival","offer":"seed"},"onSuccess":"oven","onFailure":"buy"},
                        "oven":{"action":"find_block","arguments":{"block":"furnace"},"onSuccess":"load","onFailure":"oven"},
                        "load":{"action":"furnace","arguments":{"operation":"input","item":"raw_iron"},"onSuccess":"fuel"},
                        "fuel":{"action":"furnace","arguments":{"operation":"fuel","item":"coal"},"onSuccess":"collect"},
                        "collect":{"action":"furnace","arguments":{"operation":"collect","item":"iron_ingot"},"onSuccess":"plant"},
                        "plant":{"action":"interact","arguments":{"operation":"plant_carrot","dx":"-1","dy":"-1"},"onSuccess":"door"},
                        "door":{"action":"place_block","arguments":{"item":"oak_door","dx":"1"},"onSuccess":"open"},
                        "open":{"action":"interact","arguments":{"operation":"open","dx":"1"},"onSuccess":"verify"},
                        "verify":{"action":"check_condition","arguments":{"condition":"block","block":"carrots","dx":"-1"},"onSuccess":"STOP"}}},
                    "kingBehavior":"smoke_craft","diplomacy":{"rival":"Greetings from smoke."}}
        if request.get("model") == "test-rival":
            decision = {"objective":"rival-smoke-passed","message":"Independent rival initialized",
                        "offers":{"seed":{"give":"bread","quantity":1,"receive":"oak_planks","price":1}}}
        elif sum(c.get("model") == "test-model" for c in calls) > 1:
            # A review should not interrupt a pending furnace operation.
            decision.pop("behavior")
            decision.pop("kingBehavior")
            decision["knowledge"] = ["template:smoke_craft"]
        response = json.dumps({"message":{"content":json.dumps(decision)}}).encode()
        self.send_response(200); self.send_header("Content-Type","application/json")
        self.send_header("Content-Length",str(len(response))); self.end_headers(); self.wfile.write(response)
mock = http.server.ThreadingHTTPServer(("127.0.0.1",25577),MockModel)
threading.Thread(target=mock.serve_forever, daemon=True).start()

def command(cmd):
    return rcon_command(cmd)

def launch():
    return smoke_launch(run, "-PsovereigntySmoke")

def saved():
    data = json.loads((run/"world/data/artificial-sovereignty.json").read_text())
    assert data["formatVersion"] >= 2
    return data["kingdoms"]

def inventory(inspection):
    # Only the King's inventory line: work reports also list consumed and produced items.
    match = re.search(r"^King inventory: .*$", inspection, re.M)
    return match.group(0) if match else ""

def ready():
    wait_ready(q)

p,q=launch()
try:
    ready()
    settings = run / "config/artificial-sovereignty"
    assert (settings / "gameplay/settlement.json").is_file() and not (settings / "settlement.json").exists(), "old flat settings file was not moved"
    assert (settings / "server/performance.json").is_file() and not (settings / "performance.json").exists()
    # Generate a fresh region in a disposable flat world; no player/client or real API needed.
    forceload_smoke_area(command)
    deadline=time.monotonic()+90
    while time.monotonic()<deadline:
        status=command("sovereignty status")
        print(status)
        if calls and "smoke-test-passed" in status and "rival-smoke-passed" in status and "workers=1" in status:
            inspection=command("sovereignty inspect smoke")
            print(inspection)
            if sum(c.get("model") == "test-model" for c in calls) >= 2 and "oak_planks=4" in inspection and "bread=5" in inspection and any(call.get("model") == "test-rival" and "Greetings from smoke" in json.dumps(call) for call in calls): break
        command("sovereignty review")
        time.sleep(4)
    else: raise RuntimeError("King did not spawn and apply a mock strategic decision")
    if not re.search(r"[a-z_]+_banner=16", inspection): raise RuntimeError("King did not spawn with 16 kingdom banners: "+inspection)
    print("Kingdom banners passed")
    # Bring the parties together in the test fixture and provide one real mature crop.
    king="@e[tag=as_smoke,tag=artificial_sovereignty_king,limit=1]"
    rival="@e[tag=as_rival,tag=artificial_sovereignty_king,limit=1]"
    for action in ["tp "+rival+" ~2 ~ ~", "setblock ~ ~ ~-2 furnace", "setblock ~-1 ~-1 ~-2 farmland[moisture=7]", "setblock ~-1 ~-1 ~-3 water", "setblock ~1 ~ ~-2 air", "setblock ~1 ~1 ~-2 air", "setblock ~-1 ~-1 ~ farmland[moisture=7]", "setblock ~-1 ~ ~ wheat[age=7]"]:
        print(command("execute at "+king+" run "+action))
    for _ in range(45):
        time.sleep(1)
        buyer=command("sovereignty inspect smoke")
        seller=command("sovereignty inspect rival")
        if "King behavior: smoke_craft state=stopped" in buyer and "oak_door=" not in inventory(buyer) and "carrot=" not in inventory(buyer) and "iron_ingot=1" in buyer and "raw_iron=" not in inventory(buyer) and "coal=" not in inventory(buyer) and "oak_planks=3" in buyer and "bread=6" in buyer and "wheat=1" in buyer and "oak_planks=1" in seller and "bread=9" in seller:
            check=command("execute at "+king+" if block ~1 ~ ~-2 oak_door[open=true] if block ~-1 ~ ~-2 carrots run sovereignty status")
            if "king=spawned" not in check: continue
            print("Physical harvest, barter, smelting, planting and door operation passed",buyer,seller)
            break
    else:
        print(command("data get entity "+king+" Pos"))
        for probe in ["~1 ~ ~-2 oak_door[open=true]", "~1 ~ ~-2 oak_door", "~-1 ~ ~-2 carrots", "~-1 ~-1 ~-2 farmland"]:
            print(probe, command("execute at "+king+" if block "+probe+" run sovereignty status")[:20])
        raise RuntimeError("Harvest, barter or smelting failed: "+buyer+seller)
    # A kingdom villager from an older save becomes a citizen with the same UUID and inventory.
    command("execute at "+king+' run summon minecraft:villager ~3 ~ ~3 {Tags:["artificial_sovereignty_worker","as_legacy"],UUID:[I;1,2,3,4],Inventory:[{id:"minecraft:bread",count:3}]}')
    time.sleep(3)
    old=command("execute if entity @e[type=minecraft:villager,tag=as_legacy] run sovereignty status")
    new=command("data get entity @e[type=artificial-sovereignty:citizen,tag=as_legacy,limit=1] Inventory")
    uuid=command("data get entity @e[type=artificial-sovereignty:citizen,tag=as_legacy,limit=1] UUID")
    if "king=" in old or "bread" not in new or "1, 2, 3, 4" not in uuid:
        raise RuntimeError("Villager conversion failed: "+old+" | "+new+" | "+uuid)
    print("Villager conversion passed")
    debug=command("sovereignty debug")
    reports=list((run/"world/data/as-debug").glob("report-*.txt"))
    if "Debug report written" not in debug or not reports or "== Events for" not in reports[0].read_text(encoding="utf-8"):
        raise RuntimeError("Debug report missing: "+debug)
    print("Debug report passed", reports[0].name)
    command("stop")
    p.wait(timeout=60)
    assert p.returncode==0
    snapshot=saved()
    assert snapshot["smoke"]["kingUuid"] and snapshot["smoke"]["objective"]=="smoke-test-passed"
    assert "smoke_craft" in snapshot["smoke"]["templates"]
    assert snapshot["smoke"]["reports"]["smoke_craft"]["successes"] >= 8
    assert "iron_ingot" in snapshot["smoke"]["knowledgeNotes"]
    assert len(snapshot["smoke"]["workers"]) == 1
    assert snapshot["rival"]["kingUuid"] and snapshot["rival"]["objective"] == "rival-smoke-passed"
    assert snapshot["rival"]["kingUuid"] != snapshot["smoke"]["kingUuid"]
    assert any(call.get("model") == "test-rival" for call in calls)
    mock.shutdown()
    mock.server_close()
    p,q=launch()
    ready()
    for _ in range(30):
        time.sleep(1)
        buyer=command("sovereignty inspect smoke")
        seller=command("sovereignty inspect rival")
        if "King behavior: smoke_craft state=stopped" in buyer and "oak_door=" not in inventory(buyer) and "carrot=" not in inventory(buyer) and "iron_ingot=1" in buyer and "raw_iron=" not in inventory(buyer) and "coal=" not in inventory(buyer) and "oak_planks=3" in buyer and "wheat=1" in buyer and "bread=6" in buyer and "bread=9" in seller:
            break
    else: raise RuntimeError("Inventory lost on offline restart: "+buyer+seller)
    command("stop")
    p.wait(timeout=60)
    assert p.returncode == 0
    restored=saved()
    for name in ("smoke","rival"):
        assert restored[name]["kingUuid"] == snapshot[name]["kingUuid"]
        assert [w["uuid"] for w in restored[name]["workers"]] == [w["uuid"] for w in snapshot[name]["workers"]]
    assert restored["smoke"]["templates"] == snapshot["smoke"]["templates"]
    # The claim stays loaded after the restart (loading.json), so the default settle_in routine may keep working.
    kept = lambda reports: {job: report for job, report in reports.items() if job != "settle_in"}
    assert kept(restored["smoke"]["reports"]) == kept(snapshot["smoke"]["reports"])
    assert restored["smoke"]["chronicle"]["days"][0]["counts"]["recruitment"] == 1
    assert restored["rival"]["offers"] == snapshot["rival"]["offers"]
    print("Offline restart passed")
    # Both rulers die without an available provider. Only the succession kingdom may recover.
    p,q=launch()
    ready()
    for _ in range(30):
        time.sleep(1)
        if "iron_ingot=1" in command("sovereignty inspect smoke") and "bread=9" in command("sovereignty inspect rival"):
            break
    else: raise RuntimeError("Rulers unavailable for succession test")
    print(command("kill "+king))
    print(command("kill "+rival))
    for _ in range(15):
        time.sleep(1)
        status=command("sovereignty status")
        if "smoke [ollama] king=spawned" in status and "rival [ollama] king=collapsed" in status and "workers=1" not in status:
            break
    else: raise RuntimeError("Unexpected succession state: "+status)
    command("stop")
    p.wait(timeout=60)
    assert p.returncode == 0
    final=saved()
    heir=final["smoke"]
    assert heir["generation"] == 2 and heir["kingUuid"] == restored["smoke"]["workers"][0]["uuid"]
    assert not heir["workers"] and not heir["objective"] and not heir["memory"]
    assert heir["kingBehavior"]["bed"] == restored["smoke"]["workers"][0]["bed"]
    assert final["rival"]["collapsed"] and not final["rival"].get("kingUuid")
    print("Succession and collapse passed")
    print("Sovereignty dedicated-server smoke test passed")
finally:
    mock.shutdown()
    kill(p)
PY
