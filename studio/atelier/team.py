"""One shared plot, with the designers directing the handoffs."""
import argparse
import base64
import json
from pathlib import Path
import subprocess
import tempfile

from agents import HERE, ROOT, NAMES, invoke


def ask(folder, name, stage, prompt, views=None):
    parts = None
    if views:
        parts = [dict(type='text', text=prompt)]
        shots = ['front', 'back', 'floor']
        if (folder/f'{views}-street.png').exists():
            shots.append('street')
        if (folder/f'{views}-upper.png').exists():
            shots += ['upper','cellar']
        for shot in shots:
            image = (folder/f'{views}-{shot}.png').read_bytes()
            parts.append(dict(type='image', source=dict(
                type='base64', media_type='image/png', data=base64.b64encode(image).decode())))
    reference = folder/'reference.png'
    if reference.exists():
        if parts is None:
            parts = [dict(type='text', text=prompt)]
        parts.extend([dict(type='text', text='Style reference only. The preceding views, if present, are the actual design.'),
                      dict(type='image', source=dict(type='base64', media_type='image/png',
                           data=base64.b64encode(reference.read_bytes()).decode()))])
    if not (folder/f'{stage}.txt').exists():
        invoke(name, folder, stage, prompt, parts)
    text = (folder/f'{stage}.txt').read_text().strip()
    if text.startswith('```json\n') and text.endswith('```'):
        return text[7:-3].strip()
    return text


def evaluate(folder, stage):
    report = folder/f'{stage}.report.json'
    report.unlink(missing_ok=True)
    proc = subprocess.run(['node', HERE/'evaluate.js', folder, stage], capture_output=True, text=True)
    if proc.returncode:
        if report.exists():
            return None, report.read_text()
        if any(marker in proc.stderr for marker in ('Invalid block ', 'Invalid cell ', 'Invalid design size', '<anonymous_script>', 'SyntaxError:', 'ReferenceError:')):
            return None, proc.stderr[:1000]
        raise RuntimeError(proc.stderr[:1000])
    return json.loads(report.read_text()), None


def render(folder, stage, owner, source):
    # An invalid generator never reaches an append-only correction. Repair it first.
    for attempt in range(3):
        (folder/f'{stage}.txt').write_text(source)
        report, error = evaluate(folder, stage)
        if not error:
            return source, report
        if attempt == 2:
            raise ValueError(error)
        patch = json.loads(ask(folder, owner, f'{stage}-repair-{attempt}', f"""
Your studio generator failed. Fix the error using a minimal edit. Reply with only a JSON object with string fields find and replace. Use an exact unique substring. The plot bounds are x,z -14..14 and y -2..19.
{error}
{source}"""))
        if not patch['find'] or source.count(patch['find']) != 1:
            raise ValueError('Expected a unique source fragment')
        source = source.replace(patch['find'], patch['replace'])


def combine(draft, changes):
    meta, body = draft.strip().split('\n', 1)
    meta = json.loads(meta)
    meta['revision'] = (meta.get('revision', '') + ' ' + changes['revision']).strip()
    for field in ('idea','handoff','name'):
        if field in changes:
            if not isinstance(changes[field], str) or not changes[field].strip():
                raise ValueError('Expected nonempty metadata text')
            meta[field] = changes[field]
    if not changes['append'].strip() and any(field in changes for field in ('idea','handoff','name')):
        return json.dumps(meta) + '\n' + body
    prefix, fence, _ = body.rpartition('```')
    if not fence or prefix.count('```') != 1 or '```' in changes['append'] or not changes['append'].strip():
        raise ValueError('Expected a fenced draft and a nonempty source addition')
    return json.dumps(meta) + '\n' + prefix + '\n;(function(){\n' + changes['append'] + '\n})();\n```'


def finish(folder, context, lead, partner, plan, review, rounds):
    worker = partner
    for attempt in range(rounds + 1):
        review, report = render(folder, f'round-{attempt}', worker, review)
        decision = json.loads(ask(folder, lead, f'check-{attempt}', context + f"""
You are the lead reviewing your joint design. Check the owner's needs and acceptance test against the actual generator, views and validation. Decide to approve or assign a specific correction to yourself or your partner. Do not approve if there are engineering warnings or missing features. Ignore prior format instructions. Reply ONLY with JSON fields "approve" (boolean), "reason" (specific evidence or repair instructions), "assignee" ("Alder" or "Willow").
{review}
{json.dumps(report)}""", 'final'))
        if decision['approve'] is True and report and not report['issues']:
            break
        if attempt == rounds or decision['assignee'] not in NAMES:
            raise RuntimeError('Design needs further review: ' + decision['reason'])
        worker = decision['assignee']
        fix = json.loads(ask(folder, worker, f'fix-{attempt}', context + f"""
{lead} requested this correction: {decision['reason']}
Return ONLY JSON with string fields revision (what changed) and append (JavaScript body to run after existing code, in a new function scope using the toolkit). To correct metadata include the corrected string fields idea, handoff or name at the top level. For a metadata-only fix set append to an empty string. Address all warnings. Use clear to remove existing blocks when necessary. No markdown.
{review}
{json.dumps(report)}""", 'final'))
        review = combine(review, fix)
    for extension in ('txt', 'plot.json', 'report.json'):
        (folder/f'review.{extension}').write_bytes((folder/f'round-{attempt}.{extension}').read_bytes())
    summary = dict(lead=lead, partner=partner, plan=plan, decision=decision,
                   brief=(folder/'request.txt').read_text(), corrections=attempt)
    (folder/'team.json').write_text(json.dumps(summary, indent=2))
    subprocess.run(['node', HERE/'publish.js', folder, folder/'gallery.html', '--team'], check=True)


def collaborate(folder, context, lead, partner, draft, plan, rounds):
    draft, report = render(folder, 'draft', lead, draft)
    prompt = context + f"""
You are {partner}. Inspect {lead}'s draft, views (front, back, floor) and report. Complete partnerTask and fix problems. Preserve the lead's work. Instead of the generator format above, return ONLY JSON with fields "revision" (your design explanation) and "append" (JavaScript source STRING to run after the draft in its own function scope with the same toolkit). You may overwrite cells. Stay in bounds and support decorations. Use at most {3500 if (folder/'reference.png').exists() else 1800} tokens.
{draft}
{json.dumps(report)}"""
    changes = json.loads(ask(folder, partner, 'partner', prompt, 'view'))
    review = combine(draft, changes)
    finish(folder, context, lead, partner, plan, review, rounds)


def surveyed_brief(brief, survey):
    if not survey:
        return brief
    materials = subprocess.run(['node', HERE/'materials.js', survey, '--brief'],
                               text=True, capture_output=True, check=True).stdout.strip()
    return brief + '\nUse the following survey for material choices. Adapt the house to available resources.\n' + materials


def session(folder, brief, rounds=2):
    director = 'Willow'
    plan = json.loads(ask(folder, director, 'plan', f"""You and Alder share ONE empty studio plot, x,z -14..14, ground y=-1, front toward +Z, level except raised rear rows z<=-12.
Owner request: {brief}
Set the creative direction. Choose either Alder or Willow to draft the primary building. The other designer will see it and edit the same plot. Divide meaningful design work between you. Choose a signature feature and a concrete acceptance test. Keep it buildable with Survival blocks. Reply only with a JSON object with these string fields: concept, lead (Alder or Willow), draftTask, partnerTask, acceptance."""))
    lead = plan['lead']
    if lead not in NAMES:
        raise ValueError('Unknown lead')
    partner = next(n for n in NAMES if n != lead)
    toolkit = (HERE/'brief.txt').read_text().split('\n\n', 1)[1]
    context = f"Joint studio project. Owner: {brief}\nWillow's direction: {json.dumps(plan)}\n{toolkit}"
    if (folder/'reference.png').exists():
        context += '\nUse up to 5500 tokens for the lead generator. The partner may use up to 3500 tokens. Regional direction overrides generic pitch, palette and roof suggestions.'
    draft = ask(folder, lead, 'original', context + f"""
You are the lead. Complete the draftTask, leaving room for {partner} to add their contribution in a second pass. Add a handoff string to the metadata giving exact coordinates and constraints. Keep every block inside the plot.""")
    collaborate(folder, context, lead, partner, draft, plan, rounds)


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('brief', nargs='?')
    source = cli.add_mutually_exclusive_group()
    source.add_argument('--resume', type=Path)
    source.add_argument('--survey', type=Path, help='Biome, nearby resources and inventory JSON')
    studies = json.loads((HERE/'design-studies.json').read_text())
    source.add_argument('--study', choices=studies, help='Design with a biome survey and visual reference')
    cli.add_argument('--rounds', type=int, default=2, choices=range(7), help='Maximum total correction rounds')
    args = cli.parse_args()
    if args.resume:
        folder = args.resume.resolve()
        brief = (folder/'request.txt').read_text()
    else:
        if not args.brief and not args.study:
            cli.error('Supply a design request')
        (ROOT/'runtime').mkdir(exist_ok=True)
        folder = Path(tempfile.mkdtemp(dir=ROOT/'runtime', prefix='team-'))
        if args.study:
            biome = args.study
            (folder/'reference.png').write_bytes((ROOT/'examples/biome-views'/f'{biome}.png').read_bytes())
            (folder/'biome.txt').write_text(biome)
            args.brief = (HERE/'design-study.txt').read_text() + studies[biome] + '\n' + (args.brief or '')
            args.survey = ROOT/'examples/palettes'/f'{biome}.json'
        brief = surveyed_brief(args.brief, args.survey)
        (folder/'request.txt').write_text(brief)
    print(folder, flush=True)
    session(folder, brief, args.rounds)
