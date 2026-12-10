#!/usr/bin/env bash
# Optional: drives the real desktop client under Xvfb (software GL) and saves screenshots to build/shots.
# Costly in tokens when images are viewed: run only when the UI changed, view only the shots you need.
set -euo pipefail
cd "$(dirname "$0")/.."
./build.sh >/dev/null
HOMEDIR="$PWD/build/uihome"; DATA="$HOMEDIR/.local/share/Mindustry"
rm -rf "$HOMEDIR" build/shots build/uitest && mkdir -p "$DATA/mods" build/shots build/uitest/classes
javac --release 17 -nowarn -cp build/libs/Mindustry.jar:build/classes -d build/uitest/classes tests/uitest/miui/*.java
cp tests/uitest/mod.hjson build/uitest/classes/ && (cd build/uitest/classes && jar cf "$DATA/mods/mi-ui.jar" .)
cp build/mindustry-industrial.jar "$DATA/mods/"
Xvfb :99 -screen 0 1000x1000x24 >/dev/null 2>&1 & XPID=$!
sleep 2
DISPLAY=:99 timeout 230 java -Duser.home="$HOMEDIR" -jar build/libs/Mindustry.jar -testMobile > build/uitest/client.log 2>&1 & JPID=$!
for name in PLANET_INDUSTRIAL RESEARCH_INDUSTRIAL LANDING INGAME PAD_CONFIG ROUTES INGAME_RESEARCH PLANET_SERPULO RESEARCH_SERPULO COLONY_LANDED COLONY_CHECK ASSEMBLER ASSEMBLER_RESEARCH ASSEMBLER_INFO MAP_PLANET MAP MAP_SECTOR MAP_ITEM MAP_WIDE DONE; do
  for i in $(seq 1 60); do grep -q "UIMARK $name" build/uitest/client.log && break; sleep 1; done
  sleep 3; DISPLAY=:99 import -window root "build/shots/$name.png" 2>/dev/null || true
done
wait $JPID || true; kill $XPID 2>/dev/null || true
sed 's/\x1b\[[0-9;]*m//g' build/uitest/client.log | grep -E 'UIMARK|Exception' || true
ls build/shots
