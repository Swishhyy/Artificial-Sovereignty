#!/usr/bin/env bash
# Client startup smoke test: launches the development client in a disposable run directory and
# passes once the mod's client initializer has run and the title screen is shown (which happens
# only after the initial resource reload). Linux CI only: it needs /proc, setsid and, without a
# display, xvfb-run with a software OpenGL driver. On Windows, rely on CI or start the client by hand.
set -euo pipefail

RUN_DIR=client-smoke-run
LOG="$RUN_DIR/client-smoke.log"
TIMEOUT_SECONDS=${CLIENT_SMOKE_TIMEOUT_SECONDS:-480}
# Keep the client alive briefly after the ready line so a crash right after the title screen is caught.
SETTLE_SECONDS=15
# Must match ArtificialSovereigntyClient.READY_LOG_LINE (ClientSmokeContractTest checks this).
READY_LINE='Artificial Sovereignty client ready (title screen shown)'
FAILURE_PATTERN='Exception in thread|IllegalClassLoadError|MixinApplyError|Mixin apply failed|Mixin apply for mod .* failed|Minecraft Crash Report|BUILD FAILED'

if [ "$(uname -s)" != Linux ]; then echo "client-smoke.sh runs on Linux CI only (needs /proc, setsid and Xvfb)."; exit 2; fi
if [ -e "$RUN_DIR" ]; then echo "Refusing to overwrite $RUN_DIR; remove the previous disposable test directory."; exit 1; fi
mkdir -p "$RUN_DIR"
RUN_PATH=$(cd "$RUN_DIR" && pwd -P)
# Skip the first-launch onboarding/accessibility screen so the title screen opens directly.
printf 'onboardAccessibility:false\n' > "$RUN_DIR/options.txt"

launcher=()
if [ -z "${DISPLAY:-}" ]; then
	command -v xvfb-run >/dev/null || { echo "No DISPLAY and no xvfb-run; install xvfb."; exit 1; }
	launcher=(xvfb-run -a -s "-screen 0 1280x720x24")
fi
export LIBGL_ALWAYS_SOFTWARE=1

# setsid gives the client its own process group so it can be stopped without touching anything else.
setsid "${launcher[@]}" ./gradlew runClient -PsovereigntyClientSmoke --no-daemon --console=plain >"$LOG" 2>&1 &
LAUNCH_PID=$!

stop_client() {
	kill -TERM -- "-$LAUNCH_PID" 2>/dev/null || true
	# The game JVM is a Gradle child whose working directory is the fresh run directory; stop any that escaped the group.
	for cwd in /proc/[0-9]*/cwd; do
		pid=${cwd#/proc/}; pid=${pid%/cwd}
		if [ "$(readlink "$cwd" 2>/dev/null)" = "$RUN_PATH" ]; then kill -TERM "$pid" 2>/dev/null || true; fi
	done
	sleep 5
	kill -KILL -- "-$LAUNCH_PID" 2>/dev/null || true
	wait "$LAUNCH_PID" 2>/dev/null || true
}
trap stop_client EXIT

fail() { echo "Client smoke test failed: $1"; tail -n 80 "$LOG"; exit 1; }
check_failures() {
	if grep -E -m 5 "$FAILURE_PATTERN" "$LOG"; then fail "failure marker in the client log"; fi
	if [ -n "$(ls -A "$RUN_DIR/crash-reports" 2>/dev/null)" ]; then fail "crash report written to $RUN_DIR/crash-reports"; fi
}

deadline=$((SECONDS + TIMEOUT_SECONDS))
until grep -qF "$READY_LINE" "$LOG"; do
	check_failures
	kill -0 "$LAUNCH_PID" 2>/dev/null || fail "client exited before the ready line"
	[ "$SECONDS" -lt "$deadline" ] || fail "no ready line within ${TIMEOUT_SECONDS}s"
	sleep 2
done
sleep "$SETTLE_SECONDS"
check_failures
kill -0 "$LAUNCH_PID" 2>/dev/null || fail "client exited right after the title screen"
echo "Artificial Sovereignty client smoke test passed"
