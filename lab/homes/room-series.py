"""Run three alternating pairs using fresh isolated worlds and frozen inputs."""
import json, subprocess, tempfile, re
from pathlib import Path
from shutil import copyfile

root=Path(__file__).resolve().parents[2]
def run(*args,output=None):
    return subprocess.run(args,cwd=root,stdout=output or subprocess.PIPE,stderr=subprocess.STDOUT,text=True)

def series():
    out=Path(tempfile.mkdtemp(prefix='room-series-',dir=root/'runtime'))
    print(out,flush=True)
    files=[root/'lab/homes'/f for f in ('Workshop.java','RoofTrial.java','plugin.yml','run-hearthwick.sh','prepare.sh','run-studio.sh','server.sh','studio.py','setup.sh')]
    files.extend(root/'examples/room-sequence'/f'{id}.json' for id in ['croft','inn'])
    for f in files:copyfile(f,out/f.name)
    def check():
        for f in files:
            if f.read_bytes()!=(out/f.name).read_bytes():raise RuntimeError(f'Changed input {f}')
    for id in ('croft','inn'):
        with (out/f'{id}.html').open('w') as stream:
            run('node','lab/homes/window-plan.mjs',out/f'{id}.json',output=stream).check_returncode()
    results=[]
    for n,id in enumerate(['croft','inn']*3,1):
        check()
        log=out/f'{n}-{id}.log'
        with log.open('w') as stream:
            trial=run('bash','lab/homes/run-hearthwick.sh',out/f'{id}.html','taiga',output=stream)
        lab=log.read_text().splitlines()[0]
        if not re.fullmatch('homes-[a-zA-Z0-9]{6}',lab):raise RuntimeError(log)
        base=root/'runtime'/lab
        check()
        assert not any(row['lab']==lab for row in results)
        for file in ('Workshop.java','RoofTrial.java'):
            assert (base/file).read_bytes()==(out/file).read_bytes()
        if not (base/'inspection.json').exists():raise RuntimeError(f'Incomplete verification: {log}')
        inspection=json.loads((base/'inspection.json').read_text())
        workshop=base/'plugins/Workshop'
        assert (workshop/'studio.html').read_bytes()==(out/f'{id}.html').read_bytes()
        checks=[]
        for tool in [('verify-panes.mjs',lab),('room-diff.mjs',lab,id,'--sequence')]:
            result=run('node','lab/homes/'+tool[0],*tool[1:])
            with log.open('a') as stream:stream.write(result.stdout)
            checks.append(result.returncode==0)
        plan=json.loads((base/'target.json').read_text())['plan']
        assert plan==[dict(x=b['x'],y=b['y'],z=b['z'],id=b['id'],state=b['state']) for b in json.loads((out/f'{id}.json').read_text())['cells'] if not b.get('natural')]
        row=dict(attempt=n,house=id,lab=lab,passed=trial.returncode==0 and inspection['complete'] and all(checks),
                 terminal=inspection['terminal'],total=len(plan),matched=len(plan)-len(inspection['missing']),
                 missing=inspection['missing'],temporary=inspection['temporary'],extras=inspection['extras'],
                 inaccessible=[a for a in inspection['access'] if not a['reachable']],panesOK=checks[0],
                 actions=json.loads((workshop/'Alder.ledger').read_text())['placed'])
        results.append(row)
        (out/'results.json').write_text(json.dumps(results,indent=2))
        print(n,id,lab,row['passed'],row['matched'],len(row['temporary']),flush=True)
if __name__=='__main__':series()
