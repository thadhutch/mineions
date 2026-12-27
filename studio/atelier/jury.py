"""Blind critique, weighted selection and two successive edits of the shared model."""
import base64
from concurrent.futures import ThreadPoolExecutor
import json
from pathlib import Path
import sys
import subprocess

from agents import invoke, NAMES
from competition import AUTHORS, CRITERIA
from team import ask, combine, render, HERE


def score(ballot):
    values = ballot['scores']
    if len(values)!=len(CRITERIA) or any(type(v) not in (int,float) or not 0<=v<=10 for v in values):
        raise ValueError('Expected seven scores out of ten')
    return round(sum(w*v for w,v in zip(CRITERIA.values(), values))/10, 2)


def critique(folder, name):
    tag = name.lower()+'-jury'
    if not (folder/(tag+'.txt')).exists():
        prompt = f"""Independently critique all three proposals, including your partner's. Commission: {(folder/'brief.txt').read_text()}
Score each from 0 to 10 on each criterion in order {list(CRITERIA)}. Weights {list(CRITERIA.values())}. Reward beauty, distinct rooms and convincing construction. Penalize blank rooms, broken access, and flaws. Be candid. Give a concrete revision to each. Return ONLY a JSON ARRAY of three objects in order with fields "scores" (7 numbers), "strength" (one sentence), "change" (one sentence)."""
        parts = [dict(type='text',text=prompt)]
        for i in range(3):
            d=folder/str(i)
            meta=json.loads((d/'draft.plot.json').read_text())['meta']
            report=json.loads((d/'draft.report.json').read_text())
            parts.append(dict(type='text',text=f"Proposal {i+1}. {meta}. Walk model {report.get('walk')}. Issues {report['issues'][:8]}. Items {report['items']}. Front, rear, ground, upper and cellar."))
            for shot in ['front','back','floor','upper','cellar']:
                image=(d/f'view-{shot}.png').read_bytes()
                parts.append(dict(type='image',source=dict(type='base64',media_type='image/png',data=base64.b64encode(image).decode())))
        invoke(name,folder,tag,prompt,parts)
    votes=json.loads(ask(folder,name,tag,''))
    if len(votes)!=3:
        raise ValueError('Expected three proposals')
    for vote in votes:
        vote['total']=score(vote)
    return votes


def decide(folder):
    with ThreadPoolExecutor(2) as pool:
        ballots=dict(zip(NAMES,pool.map(lambda name:critique(folder,name),NAMES)))
    totals=[sum(b[i]['total'] for b in ballots.values())/len(NAMES) for i in range(3)]
    winner=max(range(3),key=lambda i:(totals[i],sum(b[i]['scores'][1] for b in ballots.values())))
    result=dict(authors=AUTHORS,criteria=CRITERIA,ballots=ballots,totals=totals,winner=winner)
    (folder/'jury.json').write_text(json.dumps(result,indent=2))
    print(totals,winner,flush=True)
    return result


def refine(folder, jury):
    i=jury['winner']
    d=folder/'joint'
    d.mkdir(exist_ok=True)
    author=AUTHORS[i]
    other=next(n for n in NAMES if n!=author)
    source=(folder/str(i)/'draft.txt').read_text()
    context=(folder/'brief.txt').read_text()+'\n'+(folder/'lessons.txt').read_text()+'\n'+(HERE/'brief.txt').read_text().split('A grassy woodland plot')[1]
    context+='\nJoint critique: '+str([b[i]['change'] for b in jury['ballots'].values()])
    source,report=render(d,'draft',author,source)
    for index,designer in enumerate([other,author]):
        stage='partner' if index==0 else 'author'
        prompt=context+f"""
You are {designer}. Your shared finalist needs a detailed architectural edit. {'Add your own distinctive design contribution. Borrow one useful idea from another proposal: '+str([b['strength'] for b in jury['ballots'][designer]]) if index==0 else 'Review the partner changes and complete your own finishing pass. Check access to cellar, bedrooms, kitchen and balcony. Fix issues.'}
Preserve the concept, improve real geometry. Keep room circulation open. Correct validation warnings and use actual vanilla blocks. Return ONLY JSON fields revision (short explanation), append (JavaScript string to run after existing code with the same API, new function scope, no fences). Use clear to remove. Under 1200 tokens.
{source}
{json.dumps(report)}"""
        change=json.loads(ask(d,designer,stage,prompt,'view' if index==0 else 'final'))
        source,report=render(d,'intermediate' if index==0 else 'review',designer,combine(source,change))
        print(stage, report['count'],report['issues'][:6],flush=True)
    for n in range(2):
        blocked=[a for a in report['walk']['access'] if not a['reachable']]
        if not blocked and not report['issues']:
            break
        hints=subprocess.check_output(['node',HERE/'inspect.js',d/'review.plot.json'],text=True)
        task=context+f'''
Review your final proposal again. Actual route simulation failed for {blocked}. Engineering warnings: {report['issues']}.
A counterfactual headroom check tried removing individual ceiling blocks and recorded how many fixtures became reachable: {hints}. These are alternatives. Choose the smallest set of safe openings. Remove any unsupported furniture directly above an opening, keep the doorway and headroom clear, retain the stairs, and check the cellar, both bedrooms, workshop and balcony. Do not remove any target fixture. Keep unrelated decoration untouched.
Return ONLY JSON fields revision and append (short JavaScript string, executed after existing generator in its own function).
{source}'''
        change=json.loads(ask(d,author,'clearance-'+str(n),task,'final'))
        (d/f'before-clearance-{n}.txt').write_text(source)
        source,report=render(d,'review',author,combine(source,change))
    print('Review', report['walk']['levels'],report['issues'],flush=True)


if __name__=='__main__':
    folder=Path(sys.argv[1]).resolve()
    refine(folder,decide(folder))
