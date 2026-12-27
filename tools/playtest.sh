#!/usr/bin/env bash
# Plays the mod in a real client on a virtual display. Pass prodClient to play the released jar instead of the sources. Screenshots and results.txt end up in build/playtest/shots.
set -euo pipefail
cd "$(dirname "$0")/.."
rm -rf build/playtest
mkdir -p build/playtest/shots
cat > build/playtest/options.txt <<'O'
version:3955
onboardAccessibility:false
tutorialStep:none
pauseOnLostFocus:false
joinedFirstServer:true
showSubtitles:true
renderDistance:10
simulationDistance:8
maxFps:60
enableVsync:false
guiScale:2
soundCategory_music:0.0
O
# OpenAL writes what the player would hear to a file.
printf '[general]\ndrivers = wave\nchannels = stereo\n[wave]\nfile = %s\n' "$PWD/build/playtest/sound.wav" > build/playtest/alsoft.conf
export ALSOFT_CONF="$PWD/build/playtest/alsoft.conf" LIBGL_ALWAYS_SOFTWARE=1
xvfb-run -a -s "-screen 0 1280x720x24" timeout "${PLAYTEST_TIMEOUT:-1500}" ./gradlew "${1:-runPlaytest}" --console=plain 2>&1 | tee build/playtest/shots/log.txt || true
cat build/playtest/shots/results.txt
grep -q '^DONE' build/playtest/shots/results.txt
! grep -q '^FAIL' build/playtest/shots/results.txt
