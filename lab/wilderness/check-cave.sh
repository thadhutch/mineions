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
if [[ ${1:-} == --replay ]]; then
  # Restore the actual coal step, bypassing the new default startup sequence.
  python3 - "$d/src/Mineions.java" <<'PYTHON'
from pathlib import Path
import sys
p=Path(sys.argv[1])
anchor='if (a.length==0) return false;'
assert p.read_text().count(anchor)==1
p.write_text(p.read_text().replace(anchor,anchor+'''
        if(lab && !(s instanceof Player) && a[0].equals("replaycoal")){
            var q=JsonParser.parseString("""
                {"goal":"Resume coal","mode":"replace","steps":[{"action":"coal","count":8},{"action":"stone","count":16},{"action":"mine"}]}
                """).getAsJsonObject();
            return planners.get("Willow").accept(q,false);
        }'''))
PYTHON
fi
docker run --rm --network none --tmpfs /tmp -v "$d:/lab:ro" -v "$d/plugins:/out" --entrypoint sh eclipse-temurin:25-jdk -ec '
mkdir /tmp/classes
javac -proc:none -cp "$(find /lab/libraries /lab/versions -name "*.jar" | paste -sd :)" -d /tmp/classes /lab/src/*.java
jar cf /out/Mineions.jar -C /tmp/classes . -C /lab/src plugin.yml'
trial(){ bash lab/homes/server.sh "${d##*/}" "$@"; }
if [[ ${1:-} == --replay ]]; then
  saved="$PWD/runtime/homes-D9Y3n9"
  [[ -f "$saved/workshop.lab" && ! -L "$saved" ]]
  cp -R "$saved/world" "$d/"
fi
trial start
trap 'trial stop' EXIT
if [[ ${1:-} == --replay ]]; then
  # Recreate Willow's dusk position and supplies in a copy of the stopped world.
  # Remove only the remaining planks of her old seal, leaving the stone intact.
  trial cmd 'difficulty peaceful' 'time set midnight' 'gamerule minecraft:advance_time false' \
    'forceload add -64 -48 -32 -16'
  sleep 1
  trial cmd 'fill -48 61 -25 -46 63 -23 air replace dark_oak_planks' \
    'fp spawn Willow minecraft:overworld -46.5 61 -23.5'
  sleep 2
  trial cmd 'mineions stop' 'tp NPC_Willow -46.5 61 -23.5' 'clear NPC_Willow' \
    'give NPC_Willow stone_pickaxe 2' 'give NPC_Willow stone_sword' 'give NPC_Willow stone_axe' \
    'give NPC_Willow stone_shovel' 'give NPC_Willow cooked_mutton 2' 'give NPC_Willow torch 17' \
    'give NPC_Willow dark_oak_planks 8' 'give NPC_Willow oak_planks 4' 'give NPC_Willow oak_log 5' \
    'give NPC_Willow stick 4' 'give NPC_Willow crafting_table' 'give NPC_Willow wooden_pickaxe' \
    'give NPC_Willow white_wool' 'mineions replaycoal' 'tick rate 100'
  log="$d/logs/latest.log"
  for i in {1..25}; do
    if grep -q 'Willow reached cave candidate' "$log"; then
      grep -E 'Willow (moving under cave cover|reached cave candidate|placed torch)' "$log"
      echo 'PASS explored from the former night shelter at midnight'
      exit 0
    fi
    sleep 1
  done
  tail -20 "$log"
  exit 1
fi
trial cmd 'difficulty peaceful' 'time set day' 'forceload add -16 -48 48 48'
sleep 1
# Use --dry to verify a return to the open porch without a supplied ore.
wall=iron_ore
lights=2
spawn=0.5
if [[ ${1:-} == --night ]]; then
  lights=16
  spawn=6.5
  setup=$(trial cmd 'time set midnight' 'gamerule minecraft:advance_time false')
  grep 'minecraft:midnight' <<<"$setup"
  grep 'advance_time is now set to false' <<<"$setup"
fi
if [[ ${1:-} == --dry ]]; then wall=andesite; lights=32; fi
trial cmd 'fill -5 239 -36 38 239 36 stone' 'fill 5 240 -36 38 244 36 stone' \
 'fill 5 240 -35 37 243 35 air' "setblock 38 241 0 $wall" \
 "fp spawn Alder minecraft:overworld $spawn 240 0.5"
sleep 2
trial cmd 'mineions stop' 'give NPC_Alder stone_pickaxe 2' 'give NPC_Alder stone_axe' \
 'give NPC_Alder stone_sword' 'give NPC_Alder stone_shovel' 'give NPC_Alder bread 2' "give NPC_Alder torch $lights" \
 'give NPC_Alder oak_planks 20' 'give NPC_Alder oak_log 2' 'give NPC_Alder stick 6' \
 'give NPC_Alder cobblestone 20' 'give NPC_Alder furnace' 'give NPC_Alder crafting_table' \
 'mineions mine' 'tick rate 160'
log="$d/logs/latest.log"
for i in {1..45}; do
  if [[ $wall == andesite ]] && grep -q 'Alder exited dry cave at' "$log"; then
    grep -E 'Alder (reached cave candidate|leaving dry cave|exited dry cave)' "$log"
    [[ $(grep -c 'Alder reached cave candidate' "$log") -ge 3 ]]
    if grep -q 'Alder harvested STONE' "$log"; then exit 1; fi
    echo 'PASS unproductive cave abandoned and daylight reached without digging'
    exit 0
  fi
  if grep -q 'Alder harvested IRON_ORE' "$log"; then
    if [[ ${1:-} == --night ]]; then
      grep 'Alder moving under cave cover' "$log"
      grep 'Alder placed torch' "$log"
      grep 'Alder harvested IRON_ORE' "$log"
      echo 'PASS entered cover and mined exposed iron at night'
      exit 0
    fi
    grep 'Alder charcoal: OK' "$log"
    grep 'Alder reached cave candidate' "$log"
    grep 'Alder placed torch' "$log"
    if grep -q 'Alder harvested STONE' "$log"; then echo 'Unexpected blind stone cutting' >&2; exit 1; fi
    echo 'PASS charcoal, lit walk and exposed iron without stone excavation'
    # Return to the original smith furnace with no second furnace or cobble.
    trial cmd 'mineions stop' 'tp NPC_Alder 0.5 240 0.5' 'clear NPC_Alder' \
      'give NPC_Alder porkchop' 'give NPC_Alder oak_planks 2' 'mineions mine'
    for j in {1..15}; do
      if trial cmd 'data get entity NPC_Alder Inventory' | grep -qi cooked_porkchop; then
        echo 'PASS cooked pork at the existing smith furnace'
        exit 0
      fi
      sleep 1
    done
    break
  fi
  sleep 1
done
tail -30 "$log"
exit 1
