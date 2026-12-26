#!/bin/bash
set -eu
cd "$(dirname "$0")/../.."
d=$(mktemp -d "$PWD/runtime/homes-XXXXXX")
echo "$d"
mkdir -p "$d/plugins/"{Workshop,fakeplayer}
cp -R runtime/hill/{cache,libraries,versions,paper.jar,eula.txt,server.properties} "$d/"
cp runtime/hill/plugins/{fakeplayer-*.jar,CommandAPI-*.jar} "$d/plugins/"
cp runtime/hill/plugins/fakeplayer/config.yml "$d/plugins/fakeplayer/"
printf 'isolated survival lab\n' > "$d/workshop.lab"
python3 - "$d" <<'PY'
import json,sys,re
from pathlib import Path
data=json.loads(re.search('const artists=(.*)\n',Path('examples/companion-homes.html').read_text())[1])
for a in data:
    blocks=[]
    for name,state,natural,coords in a['review']['rows']:
        if natural: continue
        for i in range(0,len(coords),3):
            x,y,z=coords[i:i+3]
            blocks.append(dict(x=x,y=y,z=z,id=name,state=state))
    (Path(sys.argv[1])/'plugins/Workshop'/(a['name']+'.json')).write_text(json.dumps(blocks))
    print(a['name'],len(blocks))
PY
