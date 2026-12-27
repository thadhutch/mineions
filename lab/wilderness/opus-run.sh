#!/bin/bash
# One adaptive-speed survival trial with the subscription bridge and fresh memory.
set -euo pipefail
cd "$(dirname "$0")/../.."
seed=${1:-42}
rate=${TRIAL_RATE:-200}
ticks=${TRIAL_TICKS:-30000}
[[ $ticks =~ ^[1-9][0-9]{3,4}$ ]] && ((ticks<=60000 && ticks%20==0)) || { echo "TRIAL_TICKS must be 1000–60000 in multiples of 20" >&2; exit 2; }
[[ $rate =~ ^[1-9][0-9]{1,2}$ ]] && ((rate>=20 && rate<=500)) || { echo "TRIAL_RATE must be 20–500" >&2; exit 2; }
[[ $seed =~ ^-?[0-9]+$ ]]
d=$(bash lab/homes/setup.sh | sed -n '1p')
echo "$d"
mkdir -p "$d/src" "$d/plugins/Mineions/queue" "$d/mind/"{bridge,runtime,.claude/agents}
cp bridge/*.java bridge/plugin.yml lab/wilderness/{FarmTrial,TrialClock}.java "$d/src/"
cp bridge/{brain,experience,physical}.py "$d/mind/bridge/"
cp .claude/agents/{alder,willow}.md "$d/mind/.claude/agents/"
python3 lab/gather/plan.py > "$d/plugins/Mineions/plan.json"
cat > "$d/plugins/Mineions/config.yml" <<CFG
lab: true
trial-auto: true
trial-bare: true
trial-opus: true
trial-rate: $rate
trial-ticks: $ticks
quiet: false
holding: {Alder: true, Willow: true}
CFG
python3 - "$d" "$seed" <<'PY'
from pathlib import Path
import sys,re
d=Path(sys.argv[1])
assert (d/'workshop.lab').is_file()
p=d/'server.properties'
live=dict(line.split('=',1) for line in Path('data/server.properties').read_text().splitlines() if '=' in line)
s=p.read_text()
for k in ('difficulty','gamemode','hardcore','view-distance','simulation-distance','spawn-protection','level-type','generate-structures','level-seed'):
    v=sys.argv[2] if k=='level-seed' else live[k]
    s=re.sub('^'+k+'=.*$',lambda _:k+'='+v,s,flags=re.M)
p.write_text(s)
# Enable the usual journals inside the isolated mind directory only.
p=d/'mind/bridge/brain.py'
s=p.read_text().replace("ROOT/'data/plugins/Mineions/queue'", "ROOT.parent/'plugins/Mineions/queue'")
p.write_text(s)
p=d/'src/Mineions.java'
s=p.read_text().replace('if (a.length==0) return false;', '''if (a.length==0) return false;
        if(lab && !(s instanceof Player) && a[0].equals("trialfarm")){new FarmTrial(this).begin();return true;}''')
s=s.replace('working && !lab && allowance(revivals','working && allowance(revivals').replace('Bukkit.getPlayer(owner)!=null && Bukkit.getPlayerExact("NPC_"+name)==null','Bukkit.getPlayerExact("NPC_"+name)==null')
p.write_text(s)
PY
python3 lab/wilderness/clock-instrument.py "$d/src"
docker run --rm --network none --tmpfs /tmp -v "$d:/lab:ro" -v "$d/plugins:/out" --entrypoint sh eclipse-temurin:25-jdk -ec '
mkdir /tmp/classes
javac -proc:none -cp "$(find /lab/libraries /lab/versions -name "*.jar" | paste -sd :)" -d /tmp/classes /lab/src/*.java
jar cf /out/Mineions.jar -C /tmp/classes . -C /lab/src plugin.yml'
trial(){ bash lab/homes/server.sh "${d##*/}" "$@"; }
trial start
pid=
cleanup(){
  if [[ -n $pid ]]; then kill "$pid" 2>/dev/null || true; wait "$pid" || true; fi
  trial stop
}
trap cleanup EXIT
python3 "$d/mind/bridge/brain.py" "$d/plugins/Mineions/queue" >"$d/mind/brain.log" 2>&1 &
pid=$!
trial cmd 'mineions trialfarm'
for i in {1..3300}; do
  if [[ -s "$d/plugins/Mineions/result.json" ]]; then
    trial cmd 'save-all flush'
    cleanup
    trap - EXIT
    node lab/wilderness/verify.cjs "${d##*/}"
    python3 lab/wilderness/gear-summary.py "$d"
    exit 0
  fi
  kill -0 "$pid"
  if grep -q 'IllegalStateException: No spawn site' "$d/logs/latest.log"; then exit 2; fi
  sleep 1
done
exit 1
