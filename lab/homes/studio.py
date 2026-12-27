"""Import one reviewed team model into a fresh, isolated workshop lab."""
import json
from pathlib import Path
import re
import sys


def plans(source):
    competition = re.search(r'const \{designs,jury\}=(.*)\n', source)
    if competition:
        models = json.loads(competition[1])['designs']
        final = models[3]
        if len(models)!=4 or final['issues'] or any(not a['reachable'] for a in final['walk']['access']):
            raise ValueError('Expected a reviewed, accessible finalist')
        artists = [dict(name='Alder', review=final, team=dict(room=None))]
    else:
        artists = json.loads(re.search(r'const artists=(.*)\n', source)[1])
    if len(artists)!=1 or (not competition and not artists[0]['team']['decision']['approve']):
        raise ValueError('Expected one approved joint design')
    artist = artists[0]
    artist['name'] = 'Alder'  # First lab plot, worked by both players.
    blocks = []
    for name,state,natural,coords in artist['review']['rows']:
        if natural:
            continue
        for i in range(0,len(coords),3):
            x,y,z = coords[i:i+3]
            # Minecraft 26 renamed the studio registry's chain.
            blocks.append(dict(x=x,y=y,z=z,id='iron_chain' if name=='chain' else name,state=state))
    if not 0<len(blocks)<=5200 or len({(b['x'],b['y'],b['z']) for b in blocks})!=len(blocks):
        raise ValueError('Invalid studio model')
    return artists,blocks


def excavation(model):
    # The studio stores remaining terrain too. Only missing original ground
    # cells are voids. Do not count digging as extra blueprint placements.
    occupied=set()
    for _,_,_,coords in model['rows']:
        occupied.update(zip(coords[::3],coords[1::3],coords[2::3]))
    return [[x,y,z] for y in (0,-1,-2) for z in range(-14,15) for x in range(-14,15)
            if (y<0 or z<=-12) and (x,y,z) not in occupied]


if __name__=='__main__':
    lab, gallery, *options = sys.argv[1:]
    assert re.fullmatch('homes-[a-zA-Z0-9]{6}',lab)
    base=Path(__file__).resolve().parents[2]/'runtime'/lab
    d=base/'plugins/Workshop'
    assert (base/'workshop.lab').exists() and not base.is_symlink()
    assert not (d/'trial.log').exists() and not list(d.glob('*.ledger')) and not (d/'drill.enabled').exists()
    source = Path(gallery).read_text()
    artists,blocks = plans(source)
    if options:
        biome, = options
        assert biome in ('desert','taiga','cherry_grove')
        assert not (base/'world').exists()
        (base/'target.json').open('x').write(json.dumps(dict(biome=biome,plan=blocks,changes=[])))
        (d/'biome.txt').write_text(biome)
    roof=[b for b in blocks if b['y']>=4 and b['id'].endswith(('_stairs','_slab'))]
    if not roof:
        raise ValueError('Expected a pitched roof')
    holes = excavation(artists[0]['review'])
    (d/'excavate.json').write_text(json.dumps(holes))
    print(len(holes),'terrain cells to leave clear')
    (d/'studio.html').write_text(source)
    (d/'Alder.json').write_text(json.dumps(blocks))
    (d/'Alder.roof').write_text(json.dumps(roof))
    print(artists[0]['review']['meta']['name'],len(blocks),'positions,',len(roof),'upper stairs and slabs')
