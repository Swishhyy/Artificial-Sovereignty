"""Helpers shared by the dedicated-server smoke scripts and live-model-session.py: RCON, server launch,
startup wait and shutdown. Each caller owns a disposable run directory; nothing here touches a real world."""
import os, pathlib, queue, socket, struct, subprocess, threading, time

SMOKE_RCON_PORT = 25576
SMOKE_RCON_PASSWORD = "sovereignty-local-smoke"


def rcon_packet(sock, ident, kind, body):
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


def rcon_command(text, port=SMOKE_RCON_PORT, password=SMOKE_RCON_PASSWORD, timeout=5, auth_id=11, command_id=12):
    with socket.create_connection(("127.0.0.1", port), timeout=timeout) as sock:
        if rcon_packet(sock, auth_id, 3, password)[0] != auth_id: raise RuntimeError("RCON auth failed")
        return rcon_packet(sock, command_id, 2, text)[1]


def launch(run, smoke_property, log_name="smoke.log", echo=True):
    """Starts `gradlew runServer` in its own process group; returns (process, queue of output lines, None at exit)."""
    gradle = str(pathlib.Path("gradlew.bat").resolve()) if os.name == "nt" else "./gradlew"
    process = subprocess.Popen([gradle, "runServer", smoke_property, "--console=plain"], stdout=subprocess.PIPE,
                               stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace", bufsize=1,
                               start_new_session=True)
    lines = queue.Queue()
    def read():
        with (pathlib.Path(run) / log_name).open("a", encoding="utf-8") as log:
            for line in process.stdout:
                if echo: print(line, end="", flush=True)
                log.write(line); log.flush(); lines.put(line)
        lines.put(None)
    threading.Thread(target=read, daemon=True).start()
    return process, lines


def wait_ready(lines, seconds=180):
    """Waits for the dedicated server's "Done (" line; RuntimeError on exit or timeout."""
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        try: line = lines.get(timeout=1)
        except queue.Empty: continue
        if line is None: raise RuntimeError("Dedicated server exited before startup")
        if "Done (" in line: return
    raise RuntimeError("Dedicated server startup timeout")


def forceload_smoke_area(command):
    """Keeps the two smoke kingdom sites loaded, retrying while RCON comes up."""
    for _ in range(15):
        try:
            print(command("forceload add 1024 1024"))
            print(command("forceload add 1280 1280"))
            return
        except (OSError, RuntimeError): time.sleep(1)
    raise RuntimeError("Could not connect RCON")


def kill(process):
    """Stops the launched process tree if it is still running."""
    if process.poll() is not None: return
    if os.name == "nt":
        subprocess.run(["taskkill", "/F", "/T", "/PID", str(process.pid)])
    else:
        import signal
        os.killpg(process.pid, signal.SIGTERM)
