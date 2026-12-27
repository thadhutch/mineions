#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/../.."
case "${1:-iron}" in
  iron|unarmored|baseline|mission|mission-bare|resume) ;;
  *) echo 'Usage: bash lab/wilderness/run.sh [iron|unarmored|baseline|mission|mission-bare|resume]' >&2; exit 2 ;;
esac
if [[ ${1:-} == resume ]]; then
  [[ "$2" =~ ^homes-[A-Za-z0-9]{6}$ ]]
  src="$PWD/runtime/$2"
  [[ -f "$src/workshop.lab" && ! -L "$src" && -s "$src/plugins/Mineions/settlement.json" ]]
  if docker inspect "mineions-$2" >/dev/null 2>&1; then exit 1; fi
  node lab/wilderness/verify.cjs "$2" >&2
  d=$(mktemp -d "$PWD/runtime/homes-XXXXXX")
  cp -R "$src/." "$d/"
  mv "$d/plugins/Mineions/result.json" "$d/plugins/Mineions/resume.json"
  rm -f "$d/plugins/Mineions/spawned"
else
  d=$(bash lab/homes/setup.sh | sed -n '1p')
  mkdir "$d/plugins/Mineions" "$d/src"
fi
echo "$d"
cp bridge/*.java bridge/plugin.yml "$d/src/"
if [[ ${1:-} != resume ]]; then
echo 'lab: true' > "$d/plugins/Mineions/config.yml"
if [[ ${1:-} == mission* ]]; then
  printf 'lab-mission: true\nquiet: true\nstarterFarm: false\n' >> "$d/plugins/Mineions/config.yml"
fi
if [[ ${1:-iron} == iron || ${1:-} == mission ]]; then
  echo 'lab-iron: true' >> "$d/plugins/Mineions/config.yml"
fi
python3 lab/gather/plan.py > "$d/plugins/Mineions/plan.json"
sed -i.bak -e 's/^level-type=.*/level-type=minecraft:normal/' -e 's/^level-seed=.*/level-seed=832541/' -e 's/^generate-structures=.*/generate-structures=true/' "$d/server.properties"
fi
if [[ ${1:-} != baseline ]]; then
if [[ ${1:-} != resume ]]; then cp examples/room-sequence/{croft,inn}.json "$d/plugins/Mineions/"; fi
cp lab/wilderness/{Expedition,Project,Scout,MissionRun}.java "$d/src/"
python3 lab/wilderness/instrument.py "$d/src/Mineions.java"
fi
docker run --rm --network none --tmpfs /tmp -v "$d:/lab:ro" -v "$d/plugins:/out" --entrypoint sh eclipse-temurin:25-jdk -ec '
mkdir /tmp/classes
javac -proc:none -cp "$(find /lab/libraries /lab/versions -name "*.jar" | paste -sd :)" -d /tmp/classes /lab/src/*.java
jar cf /out/Mineions.jar -C /tmp/classes . -C /lab/src plugin.yml'
trial(){ bash lab/homes/server.sh "${d##*/}" "$@"; }
trial start
trap 'trial stop' EXIT
if [[ ${1:-} == baseline ]]; then
  trial cmd 'difficulty peaceful' 'fp spawn Alder' 'fp spawn Willow'
  sleep 2
  trial cmd 'mineions status' 'mineions mine' 'tick rate 400'
  sleep 30
  trial cmd 'tick rate 20' 'mineions status' 'data get entity NPC_Alder Inventory' 'data get entity NPC_Willow Inventory' 'save-all flush'
  exit 0
fi
trial cmd 'difficulty peaceful' 'mineions expedition'
for i in {1..180}; do
  if [[ -s "$d/plugins/Mineions/error" ]]; then cat "$d/plugins/Mineions/error"; exit 1; fi
  if [[ -s "$d/plugins/Mineions/spawned" ]]; then break; fi
  sleep 1
done
test -s "$d/plugins/Mineions/spawned"
sleep 2
trial cmd 'mineions status' 'mineions trek' 'tick rate 2000'
for i in {1..300}; do
  if [[ -s "$d/plugins/Mineions/error" ]]; then cat "$d/plugins/Mineions/error"; exit 1; fi
  if [[ -s "$d/plugins/Mineions/result.json" ]]; then
    trial cmd 'tick rate 20' 'save-all flush'
    cat "$d/plugins/Mineions/result.json"
    trial stop
    trap - EXIT
    node lab/wilderness/verify.cjs "${d##*/}"
    exit 0
  fi
  sleep 1
done
exit 1
