#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/../.."
d=$(bash lab/homes/setup.sh | sed -n '1p')
echo "$d"
data="$d/plugins/Gather"
mkdir "$data"
python3 lab/gather/plan.py > "$data/plan.json"
echo taiga > "$d/plugins/Workshop/biome.txt"
docker run --rm --network none --tmpfs /tmp -v "$d:/lab:ro" -v "$PWD/lab/gather:/src:ro" -v "$d/plugins:/out" --entrypoint sh eclipse-temurin:25-jdk -ec '
mkdir /tmp/classes
javac -proc:none -cp "$(find /lab/libraries /lab/versions -name "*.jar" | paste -sd :)" -d /tmp/classes /src/Gather.java
jar cf /out/Gather.jar -C /tmp/classes . -C /src plugin.yml'
trial(){ bash lab/homes/server.sh "${d##*/}" "$@"; }
trial start
trap 'trial stop' EXIT
trial cmd 'difficulty peaceful' 'time set day' 'weather clear' 'gamerule minecraft:advance_time false' \
 'gamerule minecraft:random_tick_speed 0' 'forceload add -128 -16 127 63' 'gather prepare' \
 'fp spawn Alder minecraft:overworld -4.5 180 0.5' 'fp spawn Willow minecraft:overworld 5.5 180 0.5'
sleep 1
trial cmd 'gather start' 'tick rate 2000'
for ((i=0;i<360;i++)); do
  if [[ -f "$data/result.json" ]]; then
    trial cmd 'tick rate 20' 'save-all flush'
    trial stop
    trap - EXIT
    node lab/gather/verify.cjs "${d##*/}" > "$data/verified.json"
    cat "$data/verified.json"
    exit 0
  fi
  [[ ! -f "$data/error" ]] || { cat "$data/error"; exit 1; }
  sleep 1
done
exit 1
