"""Render the blocks in two saved server scans alongside the source designs."""
from collections import Counter, defaultdict
from pathlib import Path
import json, re, sys

repo = Path(__file__).resolve().parents[2]
folder = repo / 'runtime' / sys.argv[1] / 'plugins/Workshop'
drill = sys.argv[2] if len(sys.argv)>2 else None
automatic = (folder / 'trial.log').exists()
integrated = automatic and not drill and ' SHELL jobs=' in (folder/'trial.log').read_text()
source = (repo / 'examples/companion-homes.html').read_text()
artists = json.loads(re.search(r'const artists=(.*)\n', source)[1])
single = (folder/'studio.html').exists()
if single:
    from studio import plans
    artists, _ = plans((folder/'studio.html').read_text())
for a in artists:
    name = a['name']
    if drill:
        from roof_check import check
        tag = name + '-' + drill
        passed = check(tag)
    def read(ext):
        prefix = tag if drill and ext in {'missing','scan','ledger'} else name
        return json.loads((folder / (prefix+'.'+ext)).read_text())

    plan = read('roof' if drill else 'json')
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
        if not natural and (not drill or c):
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
    if integrated:
        targets = {(b['x'],b['y'],b['z']) for b in read('roof')}
        missing_sites = {tuple(row[:3]) for row in read('missing')}
        meta['idea'] = (f"Roof {len(targets-missing_sites)} / {len(targets)} · "
                        f"{len(missing_sites)} mismatches overall · {len(ledger['temporary'])} temporary dirt blocks left.")
    if drill:
        meta['idea'] = ("Clean pass" if passed else "Incomplete") + " · " + ' · '.join(
            f'{p} {n} placements' for p,n in sorted(ledger['placed'].items())) + ". Scored on the roof only. The crew started with a prebuilt frame."
        meta['score'] = f'{matched} / {len(plan)} roof blocks'
        a['draft']['rows'] = [row for row in rows if row[2]]
        for c in plan:
            a['draft']['rows'].append([c['id'],c['state'],False,[c['x'],c['y'],c['z']]])
        a['draft']['items'] = Counter(c['id'] for c in plan)
        a['draft']['meta'] = dict(meta,idea='Roof targets in isolation, including ridge blocks, trim and tower finials.',score=f'{len(plan)} planned')
    if single:
        a['room'] = a.pop('team').get('room')
        a['name'] = 'Alder & Willow'
        a['draft']['meta'] = dict(a['draft']['meta'],idea='Approved studio blueprint',score=f'{len(plan):,} planned')
        meta['idea'] = meta['idea'].replace('Roof ', 'Upper stairs and slabs ')
        if a['room']:
            x,z,X,Z,y = a['room']
            room = {pt for pt in sites if x<pt[0]<X and z<pt[2]<Z and y<=pt[1]<=y+4}
            meta['idea'] = f"Interior {len(room-missing_sites)} / {len(room)} · " + meta['idea']
        meta['revision'] += ' Room totals include the floor and four layers above it, excluding perimeter walls. The upper stair and slab count includes the entrance arch.'
        for row in rows:
            if row[0]=='iron_chain':
                row[0]='chain'
    a['review'] = dict(rows=rows, items=counts, meta=meta)

page = (repo/'studio/atelier/gallery.html').read_text()
renderer = (repo/'studio/render.js').read_text().replace('export function renderer','function renderer')
if integrated:
    # Saved copper may have changed oxidation since placement.
    renderer = renderer.replace('const colors={', 'const colors={cut_copper:0xc47754,exposed_cut_copper:0xa47b62,weathered_cut_copper:0x6a9980,')
for old,new in [('Design lab','Autonomous Survival trial' if automatic else 'Survival trial'),('First draft','Blueprint'),('Revised','Hands-off run' if automatic else 'Survival'),
                ("'DRAFT':'REVISED'", "'BLUEPRINT':'WORLD SCAN'"),
                ('Designer’s review and block counts','Trial details and block counts'),
                ('el(\'count\').textContent=m.cells', "el('count').textContent=m.meta.score||m.cells"),
                ('min="-1"', 'min="-3"'),('/* RENDERER */',renderer),
                ('/* DATA */',json.dumps(artists,separators=(',',':')).replace('<',r'\u003c'))]:
    assert old in page, old
    page = page.replace(old,new)
filename = 'autonomous-trial.html' if automatic else 'survival-trial.html'
if integrated:
    filename = 'full-house-trial.html'
if single:
    filename = 'studio-trial.html'
    page = page.replace('const room=artists[0].team?.room','const room=artists[0].room')
    page = page.replace('const preserve=artists[i].team&&','const preserve=room&&')
    page = page.replace('>Hands-off run<','>Survival build<')
if drill:
    filename = 'roof-trial.html'
    page = page.replace('>Blueprint<','>Roof only<').replace('>Hands-off run<','>World scan<')
(repo/'examples'/filename).write_text(page)
