#!/bin/bash
set -eu
cd "$(dirname "$0")/../.."
lab=$1
shift
for entry in "$@"; do
  bash lab/homes/drill.sh "$lab" "${entry%-*}" "${entry##*-}"
  log="runtime/$lab/plugins/Workshop/trial.log"
  for ((i=0;i<240;i++)); do
    if grep -Fq " $entry DONE jobs=0" "$log"; then break; fi
    sleep 1
  done
  grep -F " $entry CLEAN result " "$log"
done
