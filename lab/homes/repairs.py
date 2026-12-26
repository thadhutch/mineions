"""Compare a repaired pair of houses against an earlier lab checkpoint."""
from collections import Counter,defaultdict
from pathlib import Path
import json,re,sys
from roofs import roof

root=Path(__file__).resolve().parents[2]
old,new,tag=sys.argv[1:]
def get(lab,path):
    return json.loads((root/'runtime'/lab/'plugins/Workshop'/path).read_text())

def model(name,lab,key,meta,plan):
    scan={(x,y,z):s for x,y,z,s in get(lab,key+'.scan')}
    groups=defaultdict(list)
    items=Counter()
    matched=0
    for xyz,block in scan.items():
        bid,_,raw=block.removeprefix('minecraft:').partition('[')
        props=dict(re.findall(r'(\w+)=([\w-]+)',raw))
        if xyz in plan:
            c=plan[xyz]
            if bid==c['id'] and all(props.get(k)==str(v).lower() for k,v in c['state'].items()):
                matched+=1
            items[bid]+=1
        groups[bid,raw,xyz[1]<0].extend(xyz)
    rows=[]
    for (bid,raw,terrain),coords in groups.items():
        state={k:{'true':True,'false':False}.get(v,v) for k,v in re.findall(r'(\w+)=([\w-]+)',raw)}
        rows.append([bid,state,terrain,coords])
    info=dict(meta,score=f'{matched} / {len(plan)} roof blocks',idea='Saved Survival world · Roof positions only')
    return dict(meta=info,items=items,rows=rows),scan,matched

source=(root/'examples/companion-homes.html').read_text()
artists=json.loads(re.search(r'const artists=(.*)\n',source)[1])
for a in artists:
    name=a['name']
    plan={(b['x'],b['y'],b['z']):b for b in get(old,name+'.json') if roof(name,b)}
    meta=a['review']['meta']
    a['draft'],before,start=model(name,old,name,meta,plan)
    a['review'],after,end=model(name,new,name+'-'+tag,meta,plan)
    assert end==len(plan)
    assert all(before.get(k)==after.get(k) for k in before.keys()|after.keys() if k not in plan)
    print(name,start,'to',end,'unchanged outside roof')
    a['review']['meta'].update(idea=f'The crew restored {end-start} roof positions. Every other scanned position outside the roof stayed unchanged.',
        revision='Two repair passes on a copy of the original world. Counts cover the roof, trim and tower cap. The view uses the saved block scans with simplified shapes and lighting.')
page=(root/'studio/atelier/gallery.html').read_text()
for old_text,new_text in [('Design lab','Roof repairs'),('First draft','Before'),('Revised','After'),
        ("'DRAFT':'REVISED'","'BEFORE':'AFTER'"),('Designer’s review and block counts','Repair details and roof materials'),
        ("el('count').textContent=m.cells","el('count').textContent=m.meta.score||m.cells"),
        ('/* RENDERER */',(root/'studio/render.js').read_text().replace('export function renderer','function renderer')),
        ('/* DATA */',json.dumps(artists,separators=(',',':')).replace('<',r'\u003c'))]:
    assert old_text in page
    page=page.replace(old_text,new_text)
(root/'examples/roof-repairs.html').write_text(page)
