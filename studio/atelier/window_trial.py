"""Independent window repairs on copies of both furnished salon finalists."""
import json,sys,shutil
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
from team import ask,combine,render,HERE

def repair(root,out,i,name):
    old=root/str(i)
    d=out/str(i)
    d.mkdir(exist_ok=True,parents=True)
    shutil.copy(old/'biome.txt',d/'biome.txt')
    stage=json.loads((old/'finished.json').read_text())['round']
    source=(old/f'round-{stage}.txt').read_text()
    for n in range(4):
        source,r=render(d,f'round-{n}',name,source)
        print(name,n,r['count'],len(r['issues']),len(r['windows']['views']),flush=True)
        if not r['issues'] and not r['windows']['views']:
            (d/'passed.json').write_text(json.dumps(dict(agent=name,round=n)))
            return
        if n==3:break
        prompt="""You are repairing the glazing of a finished home. Keep the architecture, stair, accessible furniture, chimney, facade character, generous window area and working routes. Examine the actual generator and attached views. Correct displaced panes and seal any holes in the original openings. Check ALL windows in a group even when only one cell is flagged. Fix the obstructed views, including furniture against glass, using small thoughtful changes. Don't delete whole windows to pass. Where an obstruction cannot move, relocate glazing or provide a nearby replacement. Avoid panes directly against doors or thin trim without a solid jamb. No glass blocks or bypasses. Keep two reachable beds, chest, crafting table and furnace. Window warnings are local estimates. Look for the physical cause. Return ONLY JSON with revision (brief summary) and append (nonempty JS toolkit code executed after existing code, separate function scope). Under 1500 output tokens.
"""+(HERE/'brief.txt').read_text().split('A grassy woodland')[1].split('Renderer understands')[0]+'\n'+source+'\n'+json.dumps(dict(issues=r['issues'],sightlines=r['windows']['views']))
        patch=json.loads(ask(d,name,f'glaze-{n}',prompt,'final'))
        source=combine(source,patch)
    raise RuntimeError(name+' has outstanding diagnostics')

if __name__=='__main__':
    root,out=map(Path,sys.argv[1:])
    with ThreadPoolExecutor(2) as pool:
        jobs=[pool.submit(repair,root,out,i,name) for i,name in [(2,'Alder'),(4,'Willow')]]
        for job in jobs:job.result()
