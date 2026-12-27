"""Blind floor-by-floor critique using player height views of both submissions."""
from rooms import *
def judge(d,name):
    order=NAMES if name=='Alder' else NAMES[::-1]
    prompt="""Compare two anonymous interior redesigns of one house, from the same player cameras. First four images are the existing interior for context, then four for option A, then four for B. Within each set: two downstairs, two upstairs. For EACH floor independently score options A and B 0-10 for warmth, visual hierarchy, purposeful details, use of space and practical walkability combined. Look for blocked cameras and windows, crowded seating, floating decorations and bare areas. Give one specific actionable critique per floor. Return only JSON with ground and upper each containing scores (two integers in A,B order) and critique (string)."""
    result=turn(d,name,name+'-vote',prompt,[p for stage in ['base',*order] for p in photos(d,stage)])
    for floor in ('ground','upper'):
        scores=result[floor]['scores']
        assert len(scores)==2 and all(type(v)==int and 0<=v<=10 for v in scores)
        result[floor]['marks']=dict(zip(order,scores))
    return result
def cells(d,name):
    return {(b['x'],b['y'],b['z']):(b['id'],b['state']) for b in read(d,name+'.plot')['cells']}
def finish(d,i):
    with ThreadPoolExecutor(2) as pool:votes=list(pool.map(lambda name:judge(d,name),NAMES))
    base=cells(d,'base')
    source=(d/'base.txt').read_text()
    winners={}
    for floor,low,high in [('ground',1,4),('upper',6,8)]:
        totals={name:sum(v[floor]['marks'][name] for v in votes) for name in NAMES}
        winner=max(totals,key=totals.get)
        winners[floor]=dict(name=winner,totals=totals,notes=[v[floor]['critique'] for v in votes])
        model=cells(d,winner)
        edits=[]
        for pos in sorted(base.keys()|model.keys()):
            if not low<=pos[1]<=high or model.get(pos)==base.get(pos):continue
            block,state=model.get(pos,('air',{}))
            edits.append('put('+','.join(map(str,pos))+','+json.dumps(block)+','+json.dumps(state)+');')
        assert edits
        source=combine(source,dict(revision=floor+' interior by '+winner,append=''.join(edits)))
    (d/'winners.json').write_text(json.dumps(winners,indent=2))
    print(i,winners,flush=True)
    for n in range(4):
        stage='round-'+str(n)
        owner=NAMES[(n+(i==4))%2]
        source,r=render(d,stage,owner,source)
        view(d,stage,i)
        issues=r['issues']+r['windows']['views']
        model=cells(d,stage)
        for pos,item in base.items():
            if item[0].endswith(('_pane','_door','_bed')) and model.get(pos)!=item:issues.append([*pos,'restore '+str(item)])
        for pos,(block,state) in model.items():
            x,y,z=pos
            if block.endswith('_carpet') or block.startswith('potted_'):
                below=model.get((x,y-1,z))
                if not below or (below[0].endswith('_slab') and below[1].get('type')=='bottom'):issues.append([*pos,'unsupported '+block])
        print(i,stage,r['count'],issues[:5],flush=True)
        if not issues:
            result=read(d,stage+'.plot')
            fixtures=sum(b['id'] in ('crafting_table','furnace','anvil','chest','smoker') or b['state'].get('part')=='foot' for b in result['cells'])
            result['summary']=dict(agent=winners['ground']['name'],fixtures=fixtures,round=n)
            (d/'final.json').write_text(json.dumps(result))
            return
        if n==3:raise RuntimeError(issues)
        prompt="""Repair these specific technical problems of a furnished house. Preserve the winning room designs. Do not move any panes, stairs, doors, or beds. Preserve the shell and leave headroom. Return only JSON with revision and append, a short JS string of toolkit edits (put(x,y,z,id,state={}),clear(x,y,z),get(x,y,z)). No markdown.\n"""+json.dumps(issues)+'\n'+json.dumps(winners)+'\n'+source
        source=combine(source,turn(d,owner,'fix-'+str(n),prompt,photos(d,stage)))
if __name__=='__main__':
    out=Path(sys.argv[1])
    with ThreadPoolExecutor(2) as pool:
        list(pool.map(lambda i:finish(out/str(i),i),(2,4)))
