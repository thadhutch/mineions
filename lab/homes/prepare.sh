#!/bin/bash
# Initialize only a newly created lab. Never overwrite an existing trial.
set -eu
cd "$(dirname "$0")/../.."
[[ "$1" =~ ^homes-[A-Za-z0-9]{6}$ ]]
d="$PWD/runtime/$1"
[[ -f "$d/workshop.lab" && ! -L "$d" && ! -e "$d/plugins/Workshop/Alder.ledger" ]]
mkdir "$d/trial-initialized"
bash lab/homes/server.sh "$1" cmd 'difficulty peaceful' 'time set day' 'weather clear' \
 'gamerule minecraft:advance_time false' 'gamerule minecraft:random_tick_speed 0' \
 'gamerule minecraft:mob_griefing false' 'forceload add -24 -24 72 24' \
 'fill -22 177 -22 70 177 22 stone' 'fill -22 178 -22 70 178 22 dirt' \
 'fill -22 179 -22 70 179 22 grass_block' 'fill -22 180 -22 70 180 -12 grass_block' \
 'fp spawn Alder minecraft:overworld -4.5 180 10.5' \
 'fp spawn Willow minecraft:overworld 4.5 180 10.5'

if [[ -s "$d/plugins/Workshop/biome.txt" ]]; then
  biome=$(cat "$d/plugins/Workshop/biome.txt")
  case "$biome" in
    desert) bash lab/homes/server.sh "$1" cmd 'fill -22 179 -22 22 179 22 sand' 'fill -22 180 -22 22 180 -12 sand' ;;
    taiga|cherry_grove) ;;
    *) exit 1 ;;
  esac
  for x in -20 0; do
    bash lab/homes/server.sh "$1" cmd "fillbiome $x 176 -20 $((x+19)) 199 19 minecraft:$biome"
  done
fi
