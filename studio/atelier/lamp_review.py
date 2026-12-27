"""Ask the architect for a support correction before freezing a new trial."""
from pathlib import Path
import sys,json,shutil
from team import ask,combine,render
root,d=map(Path,sys.argv[1:])
d.mkdir(parents=True,exist_ok=True)
shutil.copy(root/'biome.txt',d/'biome.txt')
n=json.loads((root/'final.json').read_text())['summary']['round']
source=(root/f'round-{n}.txt').read_text()
prompt="""Alder, resolve one Survival support defect in the Croft. Lantern at (2,7,-4) has a chest below and a top-half dark oak slab at (2,8,-4) above. Neither supports a lantern. Preserve the chest, lantern, slab, their coordinates, other blocks and all other states. Change only the two necessary placement states to let this lantern hang securely under its slab. Reply ONLY JSON with revision (brief description) and append (toolkit JS string, put(x,y,z,id,state={}) calls only)."""+source
patch=json.loads(ask(d,'Alder','lamp',prompt))
src,r=render(d,'round-0','Alder',combine(source,patch))
assert not r['issues'] and not r['windows']['views']
old=json.loads((root/'final.json').read_text())
new=json.loads((d/'round-0.plot.json').read_text())
def index(m):return {(b['x'],b['y'],b['z']):b for b in m['cells']}
a,b=index(old),index(new)
assert a.keys()==b.keys() and all(a[k]['id']==b[k]['id'] for k in a)
assert {k for k in a if a[k]!=b[k]}=={(2,7,-4),(2,8,-4)}
assert b[2,7,-4]['state']=={'hanging':True} and b[2,8,-4]['state']=={'type':'bottom'}
new['summary']=old['summary']
(d/'final.json').write_text(json.dumps(new))
