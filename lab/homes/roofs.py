"""Partition the archived homes into fixed test shells and roof work."""
from pathlib import Path
import json,sys,re
def roof(name,c):
    x,y,z,k = (c[key] for key in ('x','y','z','id'))
    if y<4: return False
    if k.endswith(('_stairs','_slab')): return True
    if name=='Alder':
        return (k=='dark_oak_planks' and (y>=11 or x==-1 and y==9)) or k=='deepslate_tiles' or (k=='dark_oak_log' and y==14) or k=='lightning_rod'
    return y>=10 and (k in ('spruce_planks','deepslate_tiles','lightning_rod','lantern'))
if __name__=='__main__':
    assert re.fullmatch('homes-[a-zA-Z0-9]{6}',sys.argv[1])
    base=Path(__file__).resolve().parents[2]/'runtime'/sys.argv[1]
    assert (base/'workshop.lab').exists()
    d=base/'plugins/Workshop'
    if '--fixtures' in sys.argv:
        if (base/'world').exists() or list(d.glob('*.ledger')):
            raise SystemExit('Enable plot resets only on an unstarted disposable lab')
        (d/'drill.enabled').touch()
    for name in ['Alder','Willow']:
        cells=json.loads((d/(name+'.json')).read_text())
        targets=[c for c in cells if roof(name,c)]
        shell=[c for c in cells if not roof(name,c) and c['y']>=0 and c['id'] not in {'spruce_door','ladder','water','wheat','farmland','short_grass','potted_poppy','oxeye_daisy','allium','poppy'} and not c['id'].endswith('_leaves')]
        for suffix,rows in [('roof',targets),('shell',shell)]:
            (d/(name+'.'+suffix)).write_text(json.dumps(rows))
        print(name,len(targets),len(shell))
