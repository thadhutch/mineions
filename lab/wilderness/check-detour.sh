#!/bin/bash
# Exercise a saved insertion against a real, unavailable recipe on isolated Paper.
set -euo pipefail
cd "$(dirname "$0")/../.."
d=$(bash lab/homes/setup.sh | sed -n '1p')
echo "$d"
mkdir "$d/plugins/Mineions" "$d/src"
cp bridge/*.java bridge/plugin.yml "$d/src/"
cat > "$d/plugins/Mineions/config.yml" <<'YAML'
lab: true
quiet: true
planner:
  Alder: '{"goal":"Resume saved work","blocked":"","resumeCount":1,"steps":[{"action":"craft","recipe":"missing_detour"},{"action":"craft","recipe":"skip_me"},{"action":"craft","recipe":"original_task"}]}'
YAML
python3 lab/gather/plan.py > "$d/plugins/Mineions/plan.json"
docker run --rm --network none --tmpfs /tmp -v "$d:/lab:ro" -v "$d/plugins:/out" --entrypoint sh eclipse-temurin:25-jdk -ec '
mkdir /tmp/classes
javac -proc:none -cp "$(find /lab/libraries /lab/versions -name "*.jar" | paste -sd :)" -d /tmp/classes /lab/src/*.java
jar cf /out/Mineions.jar -C /tmp/classes . -C /lab/src plugin.yml'
trial(){ bash lab/homes/server.sh "${d##*/}" "$@"; }
trial start
trap 'trial stop' EXIT
trial cmd 'difficulty peaceful' 'time set day' 'forceload add -16 -16 16 16'
sleep 1
trial cmd 'fill -12 239 -12 12 239 12 stone' 'fp spawn Alder minecraft:overworld 0.5 240 0.5' 'tick rate 180'
log="$d/logs/latest.log"
for i in {1..50}; do
  if grep -q 'Alder crafting: No crafting recipe for original_task' "$log"; then
    [[ $(grep -c 'Alder crafting: No crafting recipe for missing_detour' "$log") == 3 ]]
    ! grep -q 'Alder crafting: No crafting recipe for skip_me' "$log" || exit 1
    echo 'PASS original task resumed after three rejected crafts without running the rest of the detour'
    exit 0
  fi
  sleep 1
done
tail -30 "$log"
exit 1
