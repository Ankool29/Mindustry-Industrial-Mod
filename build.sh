#!/usr/bin/env bash
# Builds the mod without Gradle: javac against the official game jar, then (on CI) d8 for Android.
# Usage: ./build.sh            -> build/mindustry-industrial.jar (desktop; Android too if d8 is found)
#        ./build.sh test       -> also runs the headless server checks
set -euo pipefail
cd "$(dirname "$0")"

GAME_VERSION="${GAME_VERSION:-v160.8}"
LIBS=build/libs
mkdir -p "$LIBS"
for f in Mindustry.jar server-release.jar; do
  [ -s "$LIBS/$f" ] || curl -fsSL -o "$LIBS/$f" "https://github.com/Anuken/Mindustry/releases/download/$GAME_VERSION/$f"
done

rm -rf build/classes build/jar build/mindustry-industrial.jar
mkdir -p build/classes build/jar
javac --release 17 -nowarn -cp "$LIBS/Mindustry.jar" -d build/classes $(find src -name '*.java')
cp -r build/classes/. build/jar/
cp mod.hjson build/jar/
cp -r assets/. build/jar/

# Android: a Java mod needs classes.dex next to the classes
D8="${D8:-}"
if [ -z "$D8" ] && [ -n "${ANDROID_HOME:-}" ]; then
  D8=$(ls -d "$ANDROID_HOME"/build-tools/*/d8 2>/dev/null | sort -V | tail -1 || true)
  ANDROID_JAR=$(ls -d "$ANDROID_HOME"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -1 || true)
fi
if [ -n "$D8" ]; then
  (cd build/classes && jar cf ../classes-only.jar .)
  rm -rf build/dex && mkdir -p build/dex
  "$D8" --min-api 14 --lib "$ANDROID_JAR" --classpath "$LIBS/Mindustry.jar" --output build/dex build/classes-only.jar
  cp build/dex/classes.dex build/jar/
  echo "Android dex included."
else
  echo "d8 not found: desktop-only jar (fine for local tests)."
fi
(cd build/jar && jar cf ../mindustry-industrial.jar .)
echo "Built build/mindustry-industrial.jar"

if [ "${1:-}" = "test" ]; then
  rm -rf build/servertest && mkdir -p build/servertest/classes build/servertest/jar build/servertest/run/config/mods
  javac --release 17 -nowarn -cp "$LIBS/Mindustry.jar:build/classes" -d build/servertest/classes tests/servertest/mitest/*.java
  cp -r build/servertest/classes/. build/servertest/jar/
  cp tests/servertest/mod.hjson build/servertest/jar/
  (cd build/servertest/jar && jar cf ../run/config/mods/mi-test.jar .)
  cp build/mindustry-industrial.jar build/servertest/run/config/mods/
  (cd build/servertest/run && (sleep 25; echo mitest; sleep 20; echo exit) | timeout 180 java -jar "../../../$LIBS/server-release.jar" > ../server.log 2>&1 || true)
  sed 's/\x1b\[[0-9;]*m//g' build/servertest/server.log | grep -E '\[PASS\]|\[FAIL\]|MITEST RESULT|Exception' || true
  sed 's/\x1b\[[0-9;]*m//g' build/servertest/server.log | grep -q 'MITEST RESULT pass=[0-9]* fail=0' || { echo "Server checks failed"; exit 1; }
fi
