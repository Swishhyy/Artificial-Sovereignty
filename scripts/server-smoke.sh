#!/usr/bin/env bash
set -euo pipefail
mkdir -p run
printf 'eula=true\n' > run/eula.txt
printf 'online-mode=false\nserver-port=25575\nview-distance=3\nsimulation-distance=3\nlevel-type=minecraft:flat\n' > run/server.properties
# Stop cleanly once startup completed; preserve logs on failure.
python3 - <<'PY'
import subprocess, time, threading, queue, sys
p = subprocess.Popen(["./gradlew", "runServer", "--console=plain"], stdin=subprocess.PIPE,
                     stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, bufsize=1)
q = queue.Queue()
def read():
    for line in p.stdout: q.put(line)
    q.put(None)
threading.Thread(target=read, daemon=True).start()
deadline = time.monotonic() + 180
started = False
try:
    while time.monotonic() < deadline:
        try: line = q.get(timeout=1)
        except queue.Empty: continue
        if line is None: break
        print(line, end="", flush=True)
        if "Done (" in line and not started:
            started = True
            p.stdin.write("stop\n"); p.stdin.flush()
    if p.poll() is None: p.wait(timeout=20)
    if not started or p.returncode != 0: sys.exit(1)
finally:
    if p.poll() is None: p.kill()
PY
