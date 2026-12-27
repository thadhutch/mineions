#!/bin/bash
# One attempt per new world. A stalled attempt still gets an inspection report.
set -euo pipefail
cd "$(dirname "$0")/../.."
d=$(bash lab/homes/setup.sh | sed -n '1p')
lab=${d##*/}
echo "$lab"
home_trial(){ bash lab/homes/server.sh "$lab" "$@"; }
if [[ $# == 0 ]]; then
  node lab/homes/preflight.mjs "$lab"
  python3 lab/homes/studio.py "$lab" "$d/target.html"
elif [[ $# == 2 ]]; then
  python3 lab/homes/studio.py "$lab" "$1" "$2"
else
  exit 2
fi
cp lab/homes/{Workshop,RoofTrial}.java "$d/"
home_trial build
stop_trial(){
  home_trial cmd 'tick rate 20' 'save-all flush' || true
  home_trial stop
}
trap stop_trial EXIT
bash lab/homes/run-studio.sh "$lab" > "$d/start.log"
home_trial cmd 'tick rate 2000'
log="$d/plugins/Workshop/trial.log"
for ((i=0;i<600;i++)); do
  if grep -Eq ' Alder (DONE|STALLED) jobs=0$' "$log"; then break; fi
  sleep 2
done
trap - EXIT
stop_trial
grep -E ' Alder (DONE|STALLED) jobs=0$' "$log"
python3 lab/homes/verify.py "$lab"
node lab/homes/check-save.cjs "$lab"
python3 lab/homes/archive.py "$lab"
node lab/homes/lodge.mjs "$lab" --require-complete
