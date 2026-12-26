"""Stage only the tested plugins and config, with Paper stopped."""
from pathlib import Path
import json
import shutil
import subprocess
import sys
import zipfile

root = Path(__file__).resolve().parents[1]
data = root/'data'
plugins = data/'plugins'
source = Path(sys.argv[1])
if subprocess.check_output(['docker','compose','ps','--status','running','-q','server'],
                          cwd=root).strip():
    sys.exit('Stop Paper and back up data before installing.')
players = json.loads((data/'whitelist.json').read_text())
owner, = (p['uuid'] for p in players if p['name']==sys.argv[2])
jar = source/'fakeplayer-0.4.4.jar'
with zipfile.ZipFile(jar) as z:
    config = z.read('config.yml').decode()
    codec = next(n for n in z.namelist() if n.endswith('FoliaPlayerData$Codec.class'))
    if b'net.minecraft.core.HolderGetter$Provider' not in z.read(codec):
        sys.exit('Expected the test lab compatibility patch')
config = (config.replace("server-limit: 1000","server-limit: 2")
          .replace("player-limit: 1","player-limit: 2").replace("skin: true","skin: false")
          .replace("locale: zh","locale: en").replace("name-prefix: ''","name-prefix: 'NPC_'")
          .replace('follow-quiting: true','follow-quiting: false')
          .replace('check-for-updates: true','check-for-updates: false'))
for name, text in [('fakeplayer',config),('Mineions',f'owner: {owner}\nfirstJoin: true\n')]:
    folder = plugins/name
    folder.mkdir(exist_ok=True)
    if not (folder/'config.yml').exists():
        (folder/'config.yml').write_text(text)
for f in (jar,source/'CommandAPI-12.1.0-Paper.jar',root/'runtime/build/Mineions.jar'):
    shutil.copy2(f,root/'runtime/plugins'/f.name)
