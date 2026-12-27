#!/bin/bash
# Disposable fixture, never use the normal server or its world.
set -euo pipefail
cd "$(dirname "$0")/.."
d=$(bash lab/homes/setup.sh | sed -n '1p')
echo "$d"
mkdir "$d/plugins/Mineions"
cat >"$d/plugins/Mineions/config.yml" <<'YAML'
lab: true
holding:
  Willow: true
home:
  ==: org.bukkit.Location
  world: world
  x: 0.5
  y: 180.0
  z: 0.5
  yaw: 0.0
  pitch: 0.0
YAML
if [[ ${1:-} == growth ]]; then
  echo 'homestead:' >> "$d/plugins/Mineions/config.yml"
  echo '  plots:' >> "$d/plugins/Mineions/config.yml"
  for z in -2 -1 0 1; do
    echo "  - {==: org.bukkit.Location, world: world, x: -2.0, y: 180.0, z: $z.0, yaw: 0.0, pitch: 0.0}" >> "$d/plugins/Mineions/config.yml"
  done
fi
mkdir "$d/src"
cp bridge/*.java bridge/plugin.yml "$d/src/"
if [[ ${1:-} == mixed ]]; then
  # Exercise the same chat listener in the disposable copy, using a fake player.
  python3 - "$d/src/Mineions.java" <<'PYTHON'
import sys
from pathlib import Path
p=Path(sys.argv[1])
assert (p.parents[1]/'workshop.lab').is_file()
marker='        if (a.length==0) return false;'
p.write_text(p.read_text().replace(marker,marker+"""
        if(lab && !(s instanceof Player) && a[0].equals("testchat")){
            Player fake=bot("Willow");
            chat(new AsyncPlayerChatEvent(false,fake,"Willow, remember forbidden",Set.of()));
            owner=fake.getUniqueId();
            chat(new AsyncPlayerChatEvent(false,fake,"Willow, remember the orchard is east",Set.of()));
            chat(new AsyncPlayerChatEvent(false,fake,"Hey Willow, please stand guard!",Set.of()));
            return true;
        }"""))
PYTHON
fi
docker run --rm --network none --tmpfs /tmp -v "$d:/lab:ro" -v "$d/src:/src:ro" -v "$d/plugins:/out" --entrypoint sh eclipse-temurin:25-jdk -ec '
mkdir /tmp/classes
javac -proc:none -cp "$(find /lab/libraries /lab/versions -name "*.jar" | paste -sd :)" -d /tmp/classes /src/*.java
jar cf /out/Mineions.jar -C /tmp/classes . -C /src plugin.yml'
trial(){ bash lab/homes/server.sh "${d##*/}" "$@"; }
trial start
trap 'trial stop' EXIT
trial cmd 'difficulty peaceful' 'time set noon' 'forceload add -16 -16 16 16'
sleep 2
trial cmd 'fill -16 179 -16 16 179 16 grass_block' 'fill 2 178 -3 2 178 3 dirt' 'fill 2 179 -3 2 179 3 water' 'setblock 1 180 0 sugar_cane' 'setblock 1 181 0 sugar_cane' 'fp spawn Willow minecraft:overworld 0.5 180 0.5'
sleep 2
if [[ ${1:-} == growth ]]; then
  trial cmd 'mineions stop' 'fill 2 178 -9 2 178 9 dirt' 'fill 2 179 -9 2 179 9 water' \
    'fill 3 179 -9 3 179 9 stone' 'fill 1 180 -6 1 180 5 sugar_cane' 'fill 1 181 -3 1 181 2 sugar_cane' \
    'fill -2 179 -2 -2 179 1 farmland[moisture=7]' 'fill -2 180 -2 -2 180 1 wheat[age=7]' \
    'give NPC_Willow wooden_hoe' 'give NPC_Willow wheat_seeds 28' 'give NPC_Willow sugar_cane 6' \
    'give NPC_Willow oak_planks 16' 'give NPC_Willow crafting_table 3'
else
  trial cmd 'mineions stop' 'setblock 0 180 2 crafting_table' 'give NPC_Willow wooden_hoe' 'give NPC_Willow wheat_seeds 12' 'give NPC_Willow wheat 5' 'give NPC_Willow sugar_cane 2' 'summon cow -1 180 0' 'summon cow -1 180 1'
fi
if [[ ${1:-} == mixed ]]; then
  trial cmd 'mineions quiet' 'mineions testchat'
  sleep 1
  trial cmd 'mineions status' | grep ' guard '
  grep -q 'the orchard is east' "$d/plugins/Mineions/config.yml"
  if grep -q forbidden "$d/plugins/Mineions/config.yml"; then exit 1; fi
  echo 'Verified owner chat, saved fact and guard order in quiet mode.'
  trial cmd 'mineions stop' 'give NPC_Willow carrot 4' 'give NPC_Willow potato 4' 'give NPC_Willow wheat 2' \
    'summon sheep 0 180 -1' 'summon sheep -1 180 -1' 'summon chicken 1 180 1' 'summon chicken 1 180 0'
fi
for pair in head:helmet chest:chestplate legs:leggings feet:boots; do
  trial cmd "item replace entity NPC_Willow armor.${pair%:*} with iron_${pair#*:}"
done
trial cmd 'mineions mine' 'mineions status'
for i in {1..60}; do
  sleep 2
  status=$(trial cmd 'mineions status')
  echo "$status"
  if [[ "$status" == *' farm '* ]]; then started=yes; elif [[ ${started:-} == yes ]]; then break; fi
done
[[ ${started:-} == yes && "$status" == *' mine '* ]]
trial cmd 'mineions stop'
if [[ ${1:-} == growth ]]; then
  result=$(trial cmd 'clone -15 180 -15 15 180 15 -15 200 -15 filtered wheat' \
    'clone -15 180 -15 15 180 15 -15 202 -15 filtered sugar_cane' 'clear NPC_Willow sugar_cane 0')
  echo "$result"
  grep -q 'cloned 16 block' <<<"$(head -1 <<<"$result")"
  roots=$(sed -n '2s/Successfully cloned \([0-9]*\) block.*/\1/p' <<<"$result")
  stock=$(sed -n 's/Found \([0-9]*\) matching.*/\1/p' <<<"$result")
  # Twelve originals, six tops and six carried items. Some drops may drift away.
  (( roots > 12 && stock >= 2 && roots + stock <= 24 ))
  grep -q 'wheatHarvests: 4' "$d/plugins/Mineions/config.yml"
  grep -q 'caneHarvests: 6' "$d/plugins/Mineions/config.yml"
  echo 'Verified expansion from four ripe wheat plots and twelve cane roots.'
  exit 0
fi
if [[ ${1:-} == mixed ]]; then
  for species in chicken sheep; do
    ages=$(trial cmd "execute positioned 0 180 0 as @e[type=$species,distance=..22] run data get entity @s Age")
    echo "$ages"
    grep -Eq 'data: -[0-9]+' <<<"$ages"
  done
  for crop in carrots potatoes; do
    blocks=$(trial cmd "clone -15 180 -15 15 180 15 -15 206 -15 filtered $crop")
    echo "$crop $blocks"
    grep -q 'cloned 2 block' <<<"$blocks"
  done
fi
result=$(trial cmd 'clear NPC_Willow wheat 0' 'clear NPC_Willow sugar_cane 0' 'clear NPC_Willow bread 0' \
  'execute positioned 0 180 0 if entity @e[type=cow,distance=..20]' \
  'execute positioned 0 180 0 as @e[type=cow,distance=..20] run data get entity @s Age' \
  'execute positioned 0 180 0 as @e[type=item,distance=..16] run data get entity @s Item' \
  'execute if block 1 181 0 air' \
  'clone -15 180 -15 15 180 15 -15 200 -15 filtered wheat' \
  'clone -15 180 -15 15 180 15 -15 202 -15 filtered sugar_cane' 'execute if block 1 180 0 sugar_cane')
echo "$result"
[[ $(grep -c 'No items were found' <<<"$result") == 2 ]]
grep -q 'Found 1 matching' <<<"$result"
grep -q 'Count: 3' <<<"$result"
grep -Eq 'data: -[0-9]+' <<<"$result"
grep -q 'cloned 8 block' <<<"$result"
if grep -q 'cloned 3 block' <<<"$result"; then
  grep -q 'minecraft:sugar_cane' <<<"$result"
else
  grep -q 'cloned 4 block' <<<"$result"
fi
[[ $(grep -c 'Test passed' <<<"$result") == 3 ]]
[[ $(tail -1 <<<"$result") == *'Test passed'* ]]
echo 'Verified farm shift, calf, bread, wheat, surviving cane base and return to gear.'
