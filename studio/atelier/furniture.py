"""Sync the design reference into both tool-free profiles and a portable catalogue."""
from pathlib import Path
import json
from html import escape

HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[1]
START='<!-- studio-furniture:start -->'
END='<!-- studio-furniture:end -->'


def catalogue():
    rows=json.loads((HERE/'furniture.json').read_text())
    assert len({r[1] for r in rows})==len(rows)
    for room,name,space,tip,kind,author,url in rows:
        assert all((room,name,space,tip,kind,author)) and url.startswith('https://')
    return rows


def profile(rows):
    lines=['For architecture and interior design only. Choose details for how a room is used. Protect walking routes, light and access to storage. These community-inspired adaptations are ideas, not verified build recipes. Never claim a decorative device works. Entities, block interactions and wiring require separate Survival checks. Footprints are starting estimates.']
    lines.extend(f'- {room} / {name} ({space}). {tip} [{kind}]' for room,name,space,tip,kind,_,_ in rows)
    return START+'\n'+'\n'.join(lines)+'\n'+END


def sync():
    rows=catalogue()
    for name in ('alder','willow'):
        path=ROOT/'.claude/agents'/f'{name}.md'
        text=path.read_text()
        if START in text:
            before,tail=text.split(START)
            _,after=tail.split(END)
            text=before+profile(rows)+after
        else:
            text=text.rstrip()+'\n\n'+profile(rows)+'\n'
        path.write_text(text)
    cards=[]
    for row in rows:
        room,name,space,tip,kind,author,url=map(escape,row)
        cards.append(f'<article><small>{room}　 /　 {space}</small><h2>{name}</h2><p>{tip}</p><strong>{kind}</strong><a target="_blank" rel="noopener noreferrer" href="{url}">{author} ↗</a></article>')
    html=(HERE/'furniture.html').read_text().replace('<!-- cards -->','\n'.join(cards))
    scripts = [HERE.parent/'render.js',HERE/'model-fit.js',HERE/'furniture-views.js']
    code = '\n'.join(p.read_text().replace('export function ', 'function ') for p in scripts)
    (ROOT/'examples/interior-library.html').write_text(html.replace('/* views */',code))


if __name__=='__main__':
    sync()
