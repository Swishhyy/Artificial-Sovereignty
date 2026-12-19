#!/usr/bin/env bash
set -euo pipefail
# This script owns an isolated development run directory, never a real world.
if [ -e smoke-run ]; then echo "Refusing to overwrite smoke-run; remove or rename the previous disposable test directory."; exit 1; fi
mkdir -p smoke-run/config/artificial-sovereignty
printf 'eula=true\n' > smoke-run/eula.txt
printf 'online-mode=false\nserver-ip=127.0.0.1\nserver-port=25575\nenable-rcon=true\nrcon.port=25576\nrcon.password=sovereignty-local-smoke\nview-distance=3\nsimulation-distance=3\nlevel-type=minecraft:flat\ngenerator-settings={"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],"biome":"minecraft:plains","structure_overrides":[],"features":false,"lakes":false}\n' > smoke-run/server.properties
PYTHON=python3
if ! python3 -c 1 >/dev/null 2>&1; then PYTHON=python; fi
"$PYTHON" - <<'PY'
import http.server, json, os, pathlib, queue, socket, struct, subprocess, threading, time

run = pathlib.Path("smoke-run")
config = {
    "rules": {"recruitmentBread": 5, "dailyUpkeepBread": 1, "minimumBedLight": 5,
              "requireDedicatedBed": True, "requireSafeBed": True, "allowPlayerHostility": False,
              "allowKingWarfare": False, "allowPlayerJoining": False},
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

def packet(s, ident, typ, body):
    payload=struct.pack("<ii",ident,typ)+body.encode()+b"\x00\x00"
    s.sendall(struct.pack("<i",len(payload))+payload)
    def recv(n):
        result=b""
        while len(result)<n:
            part=s.recv(n-len(result))
            if not part: raise RuntimeError("RCON disconnected")
            result+=part
        return result
    length=struct.unpack("<i",recv(4))[0]
    raw=recv(length)
    return struct.unpack("<ii",raw[:8])[0], raw[8:-2].decode(errors="replace")
def command(cmd):
    with socket.create_connection(("127.0.0.1",25576), timeout=5) as s:
        ident,_=packet(s,11,3,"sovereignty-local-smoke")
        if ident != 11: raise RuntimeError("RCON auth failed")
        return packet(s,12,2,cmd)[1]

def launch():
    gradle = str(pathlib.Path("gradlew.bat").resolve()) if os.name == "nt" else "./gradlew"
    p = subprocess.Popen([gradle,"runServer","-PsovereigntySmoke","--console=plain"], stdout=subprocess.PIPE,
                         stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace", bufsize=1,
                         start_new_session=True)
    q=queue.Queue()
    def read():
        with (run/"smoke.log").open("a", encoding="utf-8") as f:
            for line in p.stdout:
                print(line,end="",flush=True); f.write(line); f.flush(); q.put(line)
        q.put(None)
    threading.Thread(target=read,daemon=True).start()
    return p,q

def saved():
    data = json.loads((run/"world/data/artificial-sovereignty.json").read_text())
    assert data["formatVersion"] >= 2
    return data["kingdoms"]

def ready():
    deadline=time.monotonic()+180
    while time.monotonic()<deadline:
        try: line=q.get(timeout=1)
        except queue.Empty: continue
        if line is None: raise RuntimeError("Dedicated server exited before startup")
        if "Done (" in line: break
    else: raise RuntimeError("Dedicated server startup timeout")

p,q=launch()
try:
    ready()
    # Generate a fresh region in a disposable flat world; no player/client or real API needed.
    for _ in range(15):
        try:
            print(command("forceload add 1024 1024"))
            print(command("forceload add 1280 1280"))
            break
        except (OSError, RuntimeError): time.sleep(1)
    else: raise RuntimeError("Could not connect RCON")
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
    # Bring the parties together in the test fixture and provide one real mature crop.
    king="@e[tag=as_smoke,tag=artificial_sovereignty_king,limit=1]"
    rival="@e[tag=as_rival,tag=artificial_sovereignty_king,limit=1]"
    for action in ["tp "+rival+" ~2 ~ ~", "setblock ~ ~ ~-2 furnace", "setblock ~-1 ~-1 ~-2 farmland[moisture=7]", "setblock ~-1 ~-1 ~-3 water", "setblock ~1 ~ ~-2 air", "setblock ~1 ~1 ~-2 air", "setblock ~-1 ~-1 ~ farmland[moisture=7]", "setblock ~-1 ~ ~ wheat[age=7]"]:
        print(command("execute at "+king+" run "+action))
    for _ in range(45):
        time.sleep(1)
        buyer=command("sovereignty inspect smoke")
        seller=command("sovereignty inspect rival")
        if "King behavior: smoke_craft state=stopped" in buyer and "oak_door=" not in buyer and "carrot=" not in buyer and "iron_ingot=1" in buyer and "raw_iron=" not in buyer and "coal=" not in buyer and "oak_planks=3" in buyer and "bread=6" in buyer and "wheat=1" in buyer and "oak_planks=1" in seller and "bread=9" in seller:
            check=command("execute at "+king+" if block ~1 ~ ~-2 oak_door[open=true] if block ~-1 ~ ~-2 carrots run sovereignty status")
            if "king=spawned" not in check: continue
            print("Physical harvest, barter, smelting, planting and door operation passed",buyer,seller)
            break
    else: raise RuntimeError("Harvest, barter or smelting failed: "+buyer+seller)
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
        if "King behavior: smoke_craft state=stopped" in buyer and "oak_door=" not in buyer and "carrot=" not in buyer and "iron_ingot=1" in buyer and "raw_iron=" not in buyer and "coal=" not in buyer and "oak_planks=3" in buyer and "wheat=1" in buyer and "bread=6" in buyer and "bread=9" in seller:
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
    assert restored["smoke"]["reports"] == snapshot["smoke"]["reports"]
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
    if p.poll() is None:
        if os.name == "nt":
            subprocess.run(["taskkill","/F","/T","/PID",str(p.pid)])
        else:
            import signal
            os.killpg(p.pid,signal.SIGTERM)
PY
