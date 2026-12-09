#!/usr/bin/env bash
# Upstream Mindustry source, one file at a time, cached in build/upstream (cheap: no 2 GB clone).
#   tools/src.sh core/src/mindustry/type/Planet.java        -> prints the cached path
#   tools/src.sh -g 'allowLanding' core/src/mindustry/maps/generators/PlanetGenerator.java
set -euo pipefail
cd "$(dirname "$0")/.."
TAG="${GAME_VERSION:-v160.8}"
pattern=""
if [ "${1:-}" = "-g" ]; then pattern="$2"; shift 2; fi
path="$1"
out="build/upstream/$TAG/$path"
if [ ! -s "$out" ]; then
  mkdir -p "$(dirname "$out")"
  curl -fsSL -o "$out" "https://raw.githubusercontent.com/Anuken/Mindustry/$TAG/$path"
fi
if [ -n "$pattern" ]; then grep -n -- "$pattern" "$out"; else echo "$out"; fi
