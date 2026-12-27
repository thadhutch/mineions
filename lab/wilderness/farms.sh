#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/../.."
d=$(bash lab/homes/setup.sh | sed -n '1p')
echo "$d"
mkdir "$d/plugins/Mineions" "$d/src"
cp bridge/*.java bridge/plugin.yml "$d/src/"
echo 'lab: true' > "$d/plugins/Mineions/config.yml"
if [[ ${2:-} == auto ]]; then echo 'trial-auto: true' >> "$d/plugins/Mineions/config.yml"; fi
if [[ ${2:-} == bare ]]; then printf 'trial-auto: true\ntrial-bare: true\nprospectingRadius: 112\n' >> "$d/plugins/Mineions/config.yml"; fi
echo 'quiet: true' >> "$d/plugins/Mineions/config.yml"
echo 'holding: {Alder: true, Willow: true}' >> "$d/plugins/Mineions/config.yml"
python3 lab/gather/plan.py > "$d/plugins/Mineions/plan.json"
sed -i.bak -e 's/^level-type=.*/level-type=minecraft:normal/' -e "s/^level-seed=.*/level-seed=${1:-832541}/" -e 's/^generate-structures=.*/generate-structures=true/' "$d/server.properties"
cp lab/wilderness/FarmTrial.java "$d/src/"
# Paired experiment only in this disposable copy. Production stays at 320.
if [[ ${GEAR_EXTENDED:-0} == 1 && ${2:-} == bare ]]; then
  sed -i.bak 's/MAX_ROCK=320,/MAX_ROCK=1600,/' "$d/src/Work.java"
  grep -q 'MAX_ROCK=1600,' "$d/src/Work.java"
fi
sed -i.bak '/if (a.length==0) return false;/a\
        if(lab && !(s instanceof Player) && a[0].equals("trialfarm")){new FarmTrial(this).begin();return true;}
' "$d/src/Mineions.java"
docker run --rm --network none --tmpfs /tmp -v "$d:/lab:ro" -v "$d/plugins:/out" --entrypoint sh eclipse-temurin:25-jdk -ec '
mkdir /tmp/classes
javac -proc:none -cp "$(find /lab/libraries /lab/versions -name "*.jar" | paste -sd :)" -d /tmp/classes /lab/src/*.java
jar cf /out/Mineions.jar -C /tmp/classes . -C /lab/src plugin.yml'
trial(){ bash lab/homes/server.sh "${d##*/}" "$@"; }
trial start
trap 'trial stop' EXIT
trial cmd 'difficulty peaceful' 'mineions trialfarm' "tick rate ${TRIAL_RATE:-400}"
for i in {1..420}; do
  if grep -q 'IllegalStateException: No spawn site' "$d/logs/latest.log"; then
    echo "No qualifying land near origin on seed $1" >&2
    exit 2
  fi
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
