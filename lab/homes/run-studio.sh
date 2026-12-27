#!/bin/bash
# Start a fresh shared studio trial after importing and building the plugin.
set -eu
cd "$(dirname "$0")/../.."
lab=$1
[[ "$lab" =~ ^homes-[A-Za-z0-9]{6}$ ]]
d="runtime/$lab"
[[ -f "$d/plugins/Workshop/studio.html" && ! -e "$d/world" && ! -e "$d/trial-initialized" ]]
home_trial(){ bash lab/homes/server.sh "$lab" "$@"; }
home_trial start
bash lab/homes/prepare.sh "$lab"
for i in {1..15}; do
    who=$(home_trial cmd list)
    if [[ "$who" == *NPC_Alder* && "$who" == *NPC_Willow* ]]; then break; fi
    sleep 1
done
echo "$who"
[[ "$who" == *NPC_Alder* && "$who" == *NPC_Willow* ]]
home_trial cmd 'setworldspawn 0 180 15 180 0' 'gamerule minecraft:respawn_radius 0' 'gamerule minecraft:advance_weather false' 'tick rate 500' 'workshop trial roofs'
# Only the Rootlight plan specifies moisture. The lodge specifies planted wheat.
if ! grep -q '"moisture"' "$d/plugins/Workshop/Alder.json"; then exit 0; fi
# Keep natural hydration separate from the later sapling and leaf placements.
for i in {1..60}; do
    if grep -q ' GARDEN jobs=' "$d/plugins/Workshop/trial.log"; then break; fi
    result=$(home_trial cmd 'execute if block 7 180 8 minecraft:water run gamerule minecraft:random_tick_speed 3')
    if [[ "$result" == *"now set to 3"* ]]; then
        echo "$result"
        for j in {1..17}; do
            if grep -q ' REGROUP jobs=' "$d/plugins/Workshop/trial.log"; then break; fi
            sleep 1
        done
        home_trial cmd 'gamerule minecraft:random_tick_speed 0' 'workshop'
        exit 0
    fi
    sleep 1
done
echo 'No irrigation detected before planting. Check the trial log.' >&2
exit 1
