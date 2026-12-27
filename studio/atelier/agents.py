"""Offline design turns using the same named Claude profiles as bridge/brain.py."""
import argparse
import base64
from concurrent.futures import ThreadPoolExecutor
import json
import os
from pathlib import Path
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
NAMES = ('Alder','Willow')

def invoke(name, out, label, payload, parts=None):
    if any(os.getenv(k) for k in ('ANTHROPIC_API_KEY','ANTHROPIC_BASE_URL','ANTHROPIC_AUTH_TOKEN')):
        raise RuntimeError('Use the signed-in Claude subscription')
    profile = name.lower()
    args = ['claude','-p','--agent',profile,'--model','opus','--tools','','--strict-mcp-config',
            '--setting-sources','project','--no-session-persistence','--output-format','json',
            '--append-system-prompt','You are '+name+' in the offline Mineions design studio. Use the supplied design brief. The first-night exercise and live JSON instructions do not apply here.']
    if parts:
        args[args.index('--output-format')+1]='stream-json'
        args+=['--input-format','stream-json','--verbose']
        payload=json.dumps(dict(type='user',message=dict(role='user',content=parts)))+'\n'
    with tempfile.TemporaryDirectory(prefix='mineions-'+profile+'-') as cwd:
        agent=Path(cwd)/'.claude/agents'/f'{profile}.md'
        agent.parent.mkdir(parents=True)
        agent.write_bytes((ROOT/'.claude/agents'/agent.name).read_bytes())
        p=subprocess.run(args,input=payload,text=True,capture_output=True,cwd=cwd,timeout=480)
    if not p.stdout: raise RuntimeError(p.stderr[:400])
    if parts:
        events=(json.loads(line) for line in p.stdout.splitlines() if line.strip())
        result=next((e for e in events if e.get('type')=='result'),None)
        if result is None: raise RuntimeError('No result from review')
    else:
        result=json.loads(p.stdout)
    models=list(result.get('modelUsage',{}))
    if p.returncode or result.get('is_error') or not any('opus' in m for m in models):
        raise RuntimeError('No confirmed Opus response: '+str(result.get('result',''))[:300])
    text=result['result']
    (out/(label+'.txt')).write_text(text)
    (out/(label+'.json')).write_text(json.dumps(dict(agent=profile,models=models,usage=result.get('usage',{})),indent=2))
    print(name,label,models,len(text),text[:240],flush=True)
    return text


def turn(name, folder, review=False, repair=None):
    profile = name.lower()
    out = folder/profile
    out.mkdir(parents=True,exist_ok=True)
    label = 'repair' if repair else 'review' if review else 'draft'
    if repair:
        count=1
        while (out/(label+'.txt')).exists():
            count+=1
            label='repair-'+str(count)
    prompt = (HERE/'brief.txt').read_text()
    parts = [dict(type='text',text=prompt)]
    if review:
        parts.append(dict(type='text',text='Here is your original design. Inspect the supplied renders and engineering report. Critique it honestly, fix issues you find and refine your own design. Return the complete revised generator with the same format. Add a "revision" string in the metadata explaining your changes.\n'+(out/'draft.txt').read_text()+'\n'+(out/'report.json').read_text()))
        for shot in ['back','floor','front']:
            path=out/f'view-{shot}.png'
            parts.append(dict(type='text',text=path.stem))
            parts.append(dict(type='image',source=dict(type='base64',media_type='image/png',data=base64.b64encode(path.read_bytes()).decode())))
    payload=prompt
    if repair:
        payload+='\nYou already made the design below. The lab reports '+repair+'\nChoose the smallest correction to your own design. Keep all cells in range. For this repair turn override the previous response format. Reply with ONLY a JSON array of one or more edits [{"find":"an exact unique substring of your original code", "replace":"your corrected substring"}].\n'+(out/'review.txt').read_text()

    text = invoke(name, out, label, payload, parts if review else None)
    if repair:
        patch=json.loads(text)
        original=(out/'review.txt').read_text()
        amended=original
        for edit in (patch if isinstance(patch,list) else [patch]):
            if not edit['find'] or amended.count(edit['find'])!=1:
                raise ValueError('Expected one matching fragment')
            amended=amended.replace(edit['find'],edit['replace'])
        (out/('before-'+label+'.txt')).write_text(original)
        (out/'review.txt').write_text(amended)


if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('folder',type=Path)
    mode=parser.add_mutually_exclusive_group()
    mode.add_argument('--review',action='store_true')
    mode.add_argument('--repair')
    parser.add_argument('--name',choices=NAMES)
    a=parser.parse_args()
    with ThreadPoolExecutor(2) as pool:
        turns=[pool.submit(turn,n,a.folder,a.review,a.repair) for n in ([a.name] if a.name else NAMES)]
        for job in turns:job.result()
