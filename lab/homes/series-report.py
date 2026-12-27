"""Validate and bundle six saved runs, including failures, in attempt order."""
import json,sys,re,zipfile
from pathlib import Path
root=Path(__file__).resolve().parents[2]
d=Path(sys.argv[1]).resolve()
rows=json.loads((d/'results.json').read_text())
assert [r['house'] for r in rows]==['croft','inn']*3
assert len(set(r['lab'] for r in rows))==6
out=Path(sys.argv[2]).resolve() if len(sys.argv)>2 else root/'examples'/'room-consistency'
out.mkdir(exist_ok=True,parents=True)
with zipfile.ZipFile(out/'evidence.zip','w',zipfile.ZIP_DEFLATED) as z:
    for file in d.iterdir():
        if file.is_file() and file.suffix!='.html':z.write(file,'inputs-and-logs/'+file.name)
    for k,r in enumerate(rows,1):
        assert re.fullmatch('homes-[a-zA-Z0-9]{6}',r['lab']) and r['attempt']==k
        base=root/'runtime'/r['lab']
        w=base/'plugins/Workshop'
        log=(d/f"{k}-{r['house']}.log").read_text()
        assert '28175 positions agree with the saved world' in log
        assert 'live comparisons, single run from prepared terrain' in log
        assert not list(w.glob('*.orders'))
        assert (base/'Workshop.java').read_bytes()==(d/'Workshop.java').read_bytes()
        assert (base/'RoofTrial.java').read_bytes()==(d/'RoofTrial.java').read_bytes()
        assert json.loads((base/'target.json').read_text())['biome']=='taiga'
        history=list(map(json.loads,(w/'progress.jsonl').read_text().splitlines()))
        r['ticks']=history[-1]['tick']
        timing=w/'80000-ms.txt'
        if timing.exists():
            r['seconds80k']=int(timing.read_text())/1000
            z.write(timing,f"{k}-{r['house']}/"+timing.name)
        lamps=[b for b in json.loads((base/'target.json').read_text())['plan']
               if b['id']=='lantern' and b['y']<=4 and not b['state'].get('hanging')]
        missing={tuple(b[:3]) for b in r['missing']}
        r['lamps']=len(lamps)
        r['lampGaps']=sum((b['x'],b['y'],b['z']) in missing for b in lamps)
        r['history']=[[a['tick'],a['matched'],len(a['supports']),a['stage']] for a in history]
        r['roof']=len(json.loads((w/'Alder.roof').read_text()))
        r['roofMissing']=sum(y>=4 and id.endswith(('_stairs','_slab')) for x,y,z,id,*_ in r['missing'])
        r['roomChanges'],r['roomMatches']=map(int,re.search(r'changes: (\d+), matched: (\d+)',log).groups())
        r['roomGaps']=r['roomChanges']-r['roomMatches']
        assert not r['passed'] or not r['roomGaps']
        r['fixtures']=len(json.loads((base/'inspection.json').read_text())['access'])
        assert min(r['actions'][name] for name in ('Alder','Willow'))>0
        for path in [base/'inspection.json',base/'target.json',base/'trial.html',w/'trial.log',w/'progress.jsonl',w/'Alder.scan',w/'Alder.ledger',w/'diff.json',w/'Alder.missing']:
            z.write(path,f"{k}-{r['house']}/"+path.name)
        z.write(base/'Alder-and-Willow.zip',f"{k}-{r['house']}/world.zip")
with zipfile.ZipFile(out/'evidence.zip') as z:assert z.testzip() is None
html=(Path(__file__).with_name('series-report.html')).read_text()
(out/'index.html').write_text(html.replace('/*data*/',json.dumps(rows).replace('<',r'\u003c')))
for r in rows:print(r['attempt'],r['house'],r['passed'],r['matched'],len(r['temporary']),r['roofMissing'],r['roomGaps'])
