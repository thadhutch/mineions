"""Room studies on copies of the repaired woodland plots."""
from pathlib import Path
import base64,json,subprocess,shutil,sys
from concurrent.futures import ThreadPoolExecutor
from team import HERE,render,ask,combine
from agents import invoke,NAMES
def read(d,name):return json.loads((d/(name+'.json')).read_text())
def view(d,stage,i):
    subprocess.run(['node',HERE/'room-views.mjs',d,stage,str(i)],check=True)
def turn(d,name,key,prompt,images):
    if not (d/(key+'.txt')).exists():
        parts=[dict(type='text',text=prompt)]
        for img in images:
            parts.append(dict(type='image',source=dict(type='base64',media_type='image/png',data=base64.b64encode(img.read_bytes()).decode())))
        invoke(name,d,key,prompt,parts)
    return json.loads(ask(d,name,key,''))
def photos(d,stage):return [d/f'{stage}-eye{k}.png' for k in range(4)]
def setup(root,out,i):
    old=root/str(i)
    stage='round-'+str(read(old,'passed')['round'])
    d=out/str(i)
    d.mkdir(exist_ok=True,parents=True)
    shutil.copy(old/'biome.txt',d/'biome.txt')
    shutil.copy(old/(stage+'.txt'),d/'base.txt')
    shutil.copy(old/(stage+'.plot.json'),d/'base.plot.json')
    view(d,'base',i)
    for shot in ('floor','upper'):shutil.copy(old/f'final-{shot}.png',d/f'base-{shot}.png')
def propose(d,i,name):
    if (d/(name+'.plot.json')).exists() and (d/(name+'.report.json')).exists():
        view(d,name,i)
        return
    cameras='(0,1,2),(-2,1,-1),(2,6,-1),(-5,6,1)' if i==2 else '(-4,1,2),(1,1,4),(2,6,0),(-1,6,2)'
    prompt="""Compete to improve the rooms of this existing survival home for two. First 2 images ground, next 2 upstairs, then floor plans. Judge from player eye level. Create an inviting, striking, specific home interior, including tactile detail, focal point, layers of light, a coherent accent palette, practical furnishings, attractive wall or ceiling treatments. Use the shared reference library imaginatively. Improve both floors visibly without crowding. Try a distinctive identity. Maintain two-block headroom, existing walk routes and fixtures. Only edit INSIDE rooms. No exterior, floor structure, window, door, stairway, roof or garden edits. Preserve views on BOTH sides of all windows. No blocks directly against glass. Leave camera feet and heads clear at """+cameras+""". Keep each floor independent. Ground edits only y=1..4, upper only y=6..8. No entities, wiring or unsupported blocks. Favor reliable simple blocks like colored carpet, planks, wool, bookshelves, barrels, upside-down slabs, supported lanterns, potted_poppy and stair seats. No floating carpet or pot. Avoid trapdoors. Use at most 45 changed positions per floor. Provide two independent JS strings each executed after the existing generator in its own scope. Return ONLY JSON with keys ground,upper each an object containing revision (short description) and append (nonempty JS string). Under 1600 tokens.
"""+(HERE/'brief.txt').read_text().split('A grassy woodland')[1].split('Renderer understands')[0]+'\n'+(d/'base.txt').read_text()
    patch=turn(d,name,name+'-proposal',prompt,photos(d,'base')+[d/'base-floor.png',d/'base-upper.png'])
    source=(d/'base.txt').read_text()
    for floor in ['ground','upper']:source=combine(source,patch[floor])
    _,r=render(d,name,name,source)
    view(d,name,i)
    print(i,name,r['count'],r['issues'][:3],r['windows']['views'][:2],flush=True)
if __name__=='__main__':
    root,out=map(Path,sys.argv[1:])
    for i in (2,4):setup(root,out,i)
    with ThreadPoolExecutor(4) as pool:
        jobs=[pool.submit(propose,out/str(i),i,name) for i in (2,4) for name in NAMES]
        for job in jobs:job.result()
