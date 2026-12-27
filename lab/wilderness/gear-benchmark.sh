#!/bin/bash
# Each seed has its own network-isolated, unmodified terrain and empty packs.
set -euo pipefail
cd "$(dirname "$0")/../.."
if (($#==0)); then set -- 42 832541 12345; fi
for seed in "$@"; do
  [[ $seed =~ ^-?[0-9]+$ ]]
  log=$(mktemp "$PWD/runtime/gear-$seed-XXXXXX")
  echo "Seed $seed, log $log"
  TRIAL_RATE=${TRIAL_RATE:-2000} bash lab/wilderness/farms.sh "$seed" bare > "$log" 2>&1 || { tail -15 "$log"; exit 1; }
  folder=$(head -1 "$log")
  python3 lab/wilderness/gear-summary.py "$folder"
done
