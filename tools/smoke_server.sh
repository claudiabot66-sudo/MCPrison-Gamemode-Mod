#!/usr/bin/env bash
# Starts a real server on a new Prison Escape world, plays with the commands, then restarts it from the save.
set -euo pipefail
cd "$(dirname "$0")/.."
rm -rf run/world
mkdir -p run
echo "eula=true" > run/eula.txt
printf 'level-type=mcprison\\:prison_escape\nonline-mode=false\nlevel-seed=12345\n' > run/server.properties

launch() {
	local log=$1
	shift
	{
		for _ in $(seq 1 180); do
			grep -q 'Done (' "$log" 2>/dev/null && break
			sleep 1
		done
		sleep 5
		for command in "$@"; do
			echo "$command"
			sleep 5
		done
		echo stop
	} | timeout 400 ./gradlew runServer --console=plain 2>&1 | tee "$log"
	if grep -E 'Encountered an unexpected exception|Preparing crash report|Exception in server tick loop' "$log"; then
		exit 1
	fi
}

launch /tmp/first.log "prison status" "prison lockdown" "prison period lights_out" "prison status" "prison new" "prison status"
[ "$(grep -c 'Built a prison at' /tmp/first.log)" = 2 ] || { echo "expected two prisons"; exit 1; }
launch /tmp/second.log "prison status"
grep -q 'Built a prison at' /tmp/second.log && { echo "the saved prison was not reused"; exit 1; }
grep -q 'lockdown: false' /tmp/second.log || { echo "the prison did not load"; exit 1; }
echo "Server smoke test passed"
