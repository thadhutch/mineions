"""Rank anonymous models by rendered form, then give the top two to the other designer."""
import base64,json,sys
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
from team import ask, combine, render, HERE
from agents import invoke,NAMES
from salon import directions,commission

def read(d,name):
    return json.loads((d/(name+'.json')).read_text())

def judge(root,name):
    label=name.lower()+'-ballot'
    prompt="""Review these six anonymous exterior studies in the same woodland setting. First image is the owner's reference. Following pairs are the six proposals in order, front and street elevation. Interiors will come next. Which would make beautiful, inhabited and distinct Minecraft homes? Judge visible windows and upstairs life, depth and human proportions, skyline and roof restraint, landscape and path, potential for great rooms. Penalize blank gables and inaccessible rooms. Ignore the designer's identity. Return ONLY a JSON array of six objects in proposal order, each with scores (five integers 0-10 in criterion order) and change (one specific short instruction to the interior designer)."""
    if not (root/(label+'.txt')).exists():
        parts=[dict(type='text',text=prompt)]
        def attach(p):
            parts.append(dict(type='image',source=dict(type='base64',media_type='image/png',data=base64.b64encode(p.read_bytes()).decode())))
        attach(root/'reference.png')
        for i in range(6):
            parts.append(dict(type='text',text='Proposal '+str(i+1)))
            for shot in ('front','street'):
                attach(root/str(i)/('view-'+shot+'.png'))
        invoke(name,root,label,prompt,parts)
    # Read the cached response without exposing the names of the designers.
    return json.loads(ask(root,name,label,''))

def rank(ballots):
    assert len(ballots)==2
    totals=[0]*6
    for ballot in ballots:
        assert len(ballot)==6
        for i,b in enumerate(ballot):
            assert len(b['scores'])==5 and all(type(v)==int and 0<=v<=10 for v in b['scores'])
            totals[i]+=sum(b['scores'])
    return sorted(range(6),key=lambda i:-totals[i]),totals

def furnish(root,i,changes):
    d=root/str(i)
    partner=next(n for n in NAMES if n!=directions[i][0])
    draft=(d/'draft.txt').read_text()
    context=commission+'\n'+(HERE/'brief.txt').read_text().split('\n\n',1)[1]
    prompt=context+"""
You are the interior architect of this shortlisted design. Keep your partner's original strengths. Critiques: """+json.dumps(changes)+"""
Finish the interior and landscape as real block geometry. Include two reachable beds, chest, crafting_table, furnace, dining nook, workshop and lighting. Choose at least THREE relevant details from the interior design ideas in your agent profile. Name each and its coordinates in the revision. Prioritize purposeful rooms over extra decoration. No entities or mechanisms needing wiring on this pass. Check sightlines and fix blank upper walls and missing stairs. Clear two head blocks on each step. Make it lovely at street height. Keep (0,0,14) clear and every station accessible from it. For both beds set facing and part with head one block in facing direction from foot. No inventory arithmetic. Front, back, floor, street and any upper views attached.
Override output format: reply ONLY JSON fields revision (short actual detail list and changes), append (JavaScript string for the toolkit, run in separate function scope after the draft). No markdown. Use under 2600 tokens.
"""+draft+'\n'+json.dumps(read(d,'draft.report'))
    fix=json.loads(ask(d,partner,'furnish',prompt,'view'))
    source=combine(draft,fix)
    for n in range(4):
        source,r=render(d,'round-'+str(n),partner,source)
        print('Finalist',i,n,r['count'],r['issues'][:6],flush=True)
        problems=r['issues']+r['windows']['views']
        if not problems:
            (d/'finished.json').write_text(json.dumps(dict(round=n,designer=partner,details=fix['revision'])))
            return
        if n==3: raise RuntimeError(problems)
        patch=json.loads(ask(d,partner,'adjust-'+str(n),context+"""
Your finished design needs a small technical repair. Resolve these issues without changing the overall design. The walk model starts at (0,0,14) and needs air or carpet/doors with two clear spaces and solid floor steps, or a supported ladder. Repair unsealed openings and obstructed views while preserving overall glazing. No large roof or landscape revisions. Return ONLY JSON with string fields revision and append (JavaScript to run after previous code in separate scope). No markdown. Under 1000 tokens.
"""+json.dumps(problems)+'\n'+source,'final'))
        source=combine(source,patch)

if __name__=='__main__':
    root=Path(sys.argv[1])
    with ThreadPoolExecutor(2) as pool:
        ballots=list(pool.map(lambda name:judge(root,name),NAMES))
        order,scores=rank(ballots)
        (root/'results.json').write_text(json.dumps(dict(order=order,scores=scores,ballots=ballots,authors=[n for n,_ in directions]),indent=2))
        print(order,scores,flush=True)
        list(pool.map(lambda i:furnish(root,i,[b[i]['change'] for b in ballots]),order[:2]))
