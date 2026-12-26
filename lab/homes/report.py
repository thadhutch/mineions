"""Render the blocks in two saved server scans alongside the source designs."""
from collections import Counter, defaultdict
from pathlib import Path
import json, re, sys

repo = Path(__file__).resolve().parents[2]
folder = repo / 'runtime' / sys.argv[1] / 'plugins/Workshop'
automatic = (folder / 'trial.log').exists()
source = (repo / 'examples/companion-homes.html').read_text()
artists = json.loads(re.search(r'const artists=(.*)\n', source)[1])
for a in artists:
    name = a['name']
    def read(ext):
        return json.loads((folder / (name+'.'+ext)).read_text())

    plan = read('json')
    sites = {(c['x'], c['y'], c['z']): c for c in plan}
    ledger = read('ledger')
    groups, counts = defaultdict(list), Counter()
    matched = 0
    for x,y,z,data in read('scan'):
        bid, _, props = data.removeprefix('minecraft:').partition('[')
        state = dict(re.findall(r'(\w+)=([\w-]+)', props))
        c = sites.get((x,y,z))
        if c and bid == c['id'] and all(k == 'lit' or state.get(k) == str(v).lower()
                                      for k,v in c['state'].items()):
            matched += 1
        natural = not c and (y < 0 or bid == 'grass_block')
        if not natural:
            counts[bid] += 1
        groups[bid,props,natural].extend([x,y,z])
    assert matched == len(plan)-len(read('missing')), 'Rescan the paused project'
    rows = []
    for (bid,props,natural),coords in groups.items():
        state = {k: {'true': True, 'false': False}.get(v,v)
                 for k,v in re.findall(r'(\w+)=([\w-]+)', props)}
        rows.append([bid,state,natural,coords])
    a['draft'] = a['review']
    score = f'{matched:,} / {len(plan):,} matched'
    if automatic:
        score += f' · {100*matched/len(plan):.1f}%'
    assert len(sites) == len(plan)
    print(name, score, ledger['placed'], len(ledger['temporary']))
    meta = dict(a['draft']['meta'], score=score,
        idea=f"{len(plan)-matched} planned positions still need work. The crew left {len(ledger['temporary'])} temporary dirt blocks on site.",
        revision="Reconstructed from a 35 × 35 server scan. Matches include specified orientation and ignore furnace lighting. Successful placement actions include repairs. " +
                 ' · '.join(f'{p} {n:,}' for p,n in sorted(ledger['placed'].items())))
    if automatic:
        missing = Counter(row[3].replace('_',' ') for row in read('missing'))
        meta['revision'] += '. Remaining work includes ' + ', '.join(
            f'{count} × {block}' for block,count in missing.most_common()) + '.' if missing else ''
        meta['idea'] = (f"{len(plan)-matched} unmatched positions · {len(ledger['temporary'])} temporary dirt blocks left. "
                        "Open trial details for the missing materials.")
    a['review'] = dict(rows=rows, items=counts, meta=meta)

page = (repo/'studio/atelier/gallery.html').read_text()
renderer = (repo/'studio/render.js').read_text().replace('export function renderer','function renderer')
for old,new in [('Design lab','Autonomous Survival trial' if automatic else 'Survival trial'),('First draft','Blueprint'),('Revised','Hands-off run' if automatic else 'Survival'),
                ("'DRAFT':'REVISED'", "'BLUEPRINT':'WORLD SCAN'"),
                ('Designer’s review and block counts','Trial details and block counts'),
                ('el(\'count\').textContent=m.cells', "el('count').textContent=m.meta.score||m.cells"),
                ('min="-1"', 'min="-3"'),('/* RENDERER */',renderer),
                ('/* DATA */',json.dumps(artists,separators=(',',':')).replace('<',r'\u003c'))]:
    assert old in page, old
    page = page.replace(old,new)
filename = 'autonomous-trial.html' if automatic else 'survival-trial.html'
(repo/'examples'/filename).write_text(page)
