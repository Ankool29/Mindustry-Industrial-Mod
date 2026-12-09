#!/usr/bin/env bash
# Public/protected signatures of a game class, from the release jar (no source download).
#   tools/api.sh mindustry.type.Planet [grep-pattern]
set -euo pipefail
cd "$(dirname "$0")/.."
JAR=build/libs/Mindustry.jar
[ -s "$JAR" ] || ./build.sh >/dev/null
javap -protected -cp "$JAR" "$1" 2>&1 | grep -v "^Picked up" | grep -i -- "${2:-.}"
