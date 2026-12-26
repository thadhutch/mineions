"""Check each trial against the original design and raw world scan."""
from pathlib import Path
from roofs import roof
import json,re,sys

repo=Path(__file__).resolve().parents[2]
source=(repo/'examples/companion-homes.html').read_text()
artists=json.loads(re.search(r'const artists=(.*)\n',source)[1])
d=repo/'runtime'/sys.argv[1]/'plugins/Workshop'
log=(d/'trial.log').read_text().splitlines()

def check(tag):
    name=tag.split('-')[0]
    def read(key):
        return json.loads((d/key).read_text())
    original=next(a['review'] for a in artists if a['name']==name)
    targets={}
    for bid,state,natural,coords in original['rows']:
        if natural: continue
        for i in range(0,len(coords),3):
            x,y,z=coords[i:i+3]
            if roof(name,dict(x=x,y=y,z=z,id=bid)):
                targets[x,y,z]=(bid,state)
    assert len(targets)=={'Alder':279,'Willow':302}[name]
    assert targets=={(b['x'],b['y'],b['z']):(b['id'],b['state']) for b in read(name+'.roof')}
    shell={(b['x'],b['y'],b['z']):b['id'] for b in read(name+'.shell')}
    assert shell.keys().isdisjoint(targets)
    scan={(x,y,z):s.removeprefix('minecraft:') for x,y,z,s in read(tag+'.scan')}
    gaps=[]
    for at,(bid,state) in targets.items():
        block=scan.get(at,'air')
        props=dict(re.findall(r'(\w+)=([\w-]+)',block))
        if bid!=block.partition('[')[0] or any(props.get(k)!=str(v).lower() for k,v in state.items()):
            gaps.append([*at,bid,'minecraft:'+block])
    assert sorted(gaps)==sorted(read(tag+'.missing'))
    changes=sum(scan.get(at,'air').partition('[')[0]!=bid for at,bid in shell.items())
    extras=sum(at[1]>=0 and at not in shell and at not in targets for at in scan)
    actions=read(tag+'.ledger')['placed']
    history=[line for line in log if line.split()[1]==tag]
    assert history[-1].endswith(' DONE jobs=0') and 'matched=0/' in history[1]
    assert f'result gaps={len(gaps)} extras={extras} changed={changes}' in history[-2]
    passed=not gaps and not changes and not extras and all(actions.get(n) for n in ['Alder','Willow'])
    print(tag, len(targets)-len(gaps), '/', len(targets), 'extras',extras,'changed',changes,actions,'PASS' if passed else 'FAIL')
    return bool(passed)

if __name__=='__main__':
    if len(sys.argv)<3: raise SystemExit('Provide a lab name and trial IDs')
    results=[check(tag) for tag in sys.argv[2:]]
    print(sum(results),'clean passes of',len(results))
    sys.exit(0 if all(results) else 1)
