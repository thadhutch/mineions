#!/bin/bash
# Synthetic controller regression only. This is not a wilderness score.
set -euo pipefail
cd "$(dirname "$0")/../.."
d=$(bash lab/homes/setup.sh | sed -n '1p')
echo "$d"
mkdir "$d/plugins/Mineions" "$d/src"
cp bridge/*.java bridge/plugin.yml "$d/src/"
printf 'lab: true\nquiet: true\nholding: {Alder: true, Willow: true}\n' > "$d/plugins/Mineions/config.yml"
python3 lab/gather/plan.py > "$d/plugins/Mineions/plan.json"
docker run --rm --network none --tmpfs /tmp -v "$d:/lab:ro" -v "$d/plugins:/out" --entrypoint sh eclipse-temurin:25-jdk -ec '
mkdir /tmp/classes
javac -proc:none -cp "$(find /lab/libraries /lab/versions -name "*.jar" | paste -sd :)" -d /tmp/classes /lab/src/*.java
jar cf /out/Mineions.jar -C /tmp/classes . -C /lab/src plugin.yml'
trial(){ bash lab/homes/server.sh "${d##*/}" "$@"; }
trial start
trap 'trial stop' EXIT
trial cmd 'difficulty peaceful' 'time set day' 'forceload add -16 -16 64 16'
sleep 1
trial cmd 'fill -8 239 -10 60 239 10 stone' 'fill 3 240 -6 3 241 6 stone' \
  'fp spawn Alder minecraft:overworld 0.5 240 0.5'
sleep 2
trial cmd 'mineions stop' 'clear NPC_Alder' 'give NPC_Alder stone_pickaxe' \
  'give NPC_Alder stone_sword' 'give NPC_Alder oak_planks 20' 'give NPC_Alder crafting_table' \
  'mineions mine' 'tick rate 80'
# Check that the miner sets aside furnace material even before finding meat.
for i in {1..30}; do
  stock=$(trial cmd 'clear NPC_Alder cobblestone 0')
  if grep -Eq 'Found ([89]|[1-9][0-9]+) matching item' <<<"$stock"; then
    echo "$stock"
    trial cmd 'give NPC_Alder beef 2' 'give NPC_Alder oak_log'
    for j in {1..24}; do
      if trial cmd 'clear NPC_Alder cooked_beef 0' | grep -q 'Found'; then
        echo 'PASS reserved furnace stone and cooked supplied beef'
        log="$d/logs/latest.log"
        for k in {1..20}; do
          if trial cmd 'clear NPC_Alder torch 0' | grep -q 'Found'; then
            grep 'Alder charcoal: OK' "$log"
            [[ $(grep -c 'Alder crafted FURNACE' "$log") == 1 ]]
            echo 'PASS made torches at the same furnace'
            trial cmd 'tp NPC_Alder 54.5 240 0.5'
            for l in {1..20}; do
              if grep -q 'Alder walking back to the mining area' "$log" &&
                trial cmd 'execute if entity @a[name=NPC_Alder,x=0,y=240,z=0,distance=..40]' | grep -qi 'test passed'; then
                echo 'PASS returned inside work radius after a distant hunt'
                exit 0
              fi
              sleep 1
            done
            break
          fi
          sleep 1
        done
        break
      fi
      sleep 1
    done
    break
  fi
  sleep 1
done
tail -20 "$d/logs/latest.log"
exit 1
