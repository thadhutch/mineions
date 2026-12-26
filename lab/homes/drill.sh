#!/bin/bash
set -eu
cd "$(dirname "$0")/../.."
lab=$1
[[ "$lab" =~ ^homes-[A-Za-z0-9]{6}$ && -f "runtime/$lab/plugins/Workshop/drill.enabled" ]]
case "$2" in
 Alder) x=0;;
 Willow) x=48;;
 *) exit 2;;
esac
[[ "$3" =~ ^[a-zA-Z0-9]{1,12}$ && ! -e "runtime/$lab/plugins/Workshop/$2-$3.ledger" ]]
control(){ bash lab/homes/server.sh "$lab" cmd "$@"; }
state=$(control workshop)
[[ "$state" == *'No plan'* || "$state" == *'stage=DONE active=false'* ]]
control "tp NPC_Alder $((x-4)) 180 16" "tp NPC_Willow $((x+4)) 180 16" \
 "fill $((x-17)) 180 -17 $((x+17)) 199 17 air" "workshop roof $2 $3"
