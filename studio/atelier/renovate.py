"""Bring an approved shared design back to both authors for a renovation."""
import argparse
import json
import tempfile
from pathlib import Path
from team import HERE, ROOT, ask, combine, finish, render


def renovate(folder, rounds):
    brief = (folder/'request.txt').read_text()
    source = (folder/'base.txt').read_text()
    meta, body = source.split('\n', 1)
    meta = json.loads(meta)
    # Keep the geometry. Old handoff instructions refer to an unfinished draft.
    for key in ('revision', 'handoff'):
        meta.pop(key, None)
    source = json.dumps(meta) + '\n' + body
    source, report = render(folder, 'draft', 'Willow', source)
    context = f"""You are renovating your team's approved model. Owner feedback: {brief}
The existing source is authoritative. Preserve the recognizable house and garden. Improve architectural quality, not block count. Maintain both beds, usable storage, all workstations and routes, plot margin and hydration. Avoid fires or commands. Materials may include other wood variants, colored carpets, beds, flower pots and stone variants.
{(HERE/'brief.txt').read_text().split('A grassy woodland plot')[1]}
"""
    plan = json.loads(ask(folder, 'Willow', 'renovation', context + f"""
Inspect the existing views and critique the interior like a Minecraft interior designer. Then redesign the furnishings and interior architecture. Give Alder a complementary design job with precise coordinates for a second pass. You can remove and replace old blocks with clear and put. Return ONLY a JSON object with string fields concept (short), revision, partnerTask, acceptance, append (JavaScript body executed after the existing code inside a fresh function, no markdown). Aim for 1800 tokens.
{source}
{json.dumps(report)}""", 'view'))
    updated, report = render(folder, 'intermediate', 'Willow', combine(source, plan))
    second = json.loads(ask(folder, 'Alder', 'partner', context + f"""
Willow requests this pass: {plan['partnerTask']}
Inspect her work in the renders and source. Contribute your own refinements. Fix problems while protecting her design. Return ONLY JSON with string fields revision and append (JavaScript body executed after the existing code in a new function, no markdown). Aim for 1200 tokens.
{updated}
{json.dumps(report)}""", 'final'))
    direction = {key:plan[key] for key in ('concept','partnerTask','acceptance')}
    direction.update(lead='Willow', draftTask=plan['revision'], renovation=True)
    finish(folder, context + '\nDesign criteria: ' + plan['acceptance'], 'Willow', 'Alder',
           direction, combine(updated, second), rounds)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--room', type=int, nargs=5, metavar=('X1','Z1','X2','Z2','FLOOR'),
                        help='Inclusive hall bounds and floor block height for the cutaway')
    parser.add_argument('--resume', type=Path)
    parser.add_argument('--rounds', type=int, default=3, choices=range(7))
    parser.add_argument('original', type=Path, nargs='?')
    parser.add_argument('brief', nargs='?')
    args = parser.parse_args()
    if args.resume:
        folder = args.resume.resolve()
    else:
        if not args.original or not args.brief:
            parser.error('Provide the original team session directory and feedback')
        source = (args.original/'review.txt').read_text()
        (ROOT/'runtime').mkdir(exist_ok=True)
        folder = Path(tempfile.mkdtemp(dir=ROOT/'runtime', prefix='renovate-'))
        (folder/'request.txt').write_text(args.brief)
        (folder/'base.txt').write_text(source)
    if args.room:
        x,z,X,Z,y = args.room
        if not (-14 <= x < X <= 14 and -14 <= z < Z <= 14 and -2 <= y <= 15):
            parser.error('Room must be within the plot')
        (folder/'room.json').write_text(json.dumps(args.room))
    print(folder, flush=True)
    renovate(folder, args.rounds)
