"""Run after crew_check on an isolated hill lab. Uses two or three live CLI calls."""
from crew_check import cmd,queue,root
import json,time,sys
sys.path.insert(0,str(root))
from bridge import brain

def answer(path,reply):
    path.unlink()
    tmp=path.with_suffix('.tmp')
    tmp.write_text(json.dumps(reply))
    tmp.replace(path.with_suffix('.reply'))

cmd('mineions stop')
cmd('mineions quiet')
for n in ('Alder','Willow'):
    before=set(queue.glob('*.ask'))
    cmd('mineions '+n+' guard this spot')
    path,=set(queue.glob('*.ask'))-before
    answer(path,{'action':'guard','say':''})
    time.sleep(.6)
seen=set(queue.glob('*.ask'))
cmd('mineions chat')
deadline=time.time()+45
lines=[]
while time.time()<deadline and len(lines)<2:
    for path in set(queue.glob('*.ask'))-seen:
        seen.add(path)
        q=json.loads(path.read_text())
        if not q.get('social'):continue
        if lines:
            assert lines[-1][0]!=q['name'] and lines[-1][1] in q.get('replyTo',''),q.get('replyTo')
        reply=brain.decide(q,False)
        print(q['name'],reply,flush=True)
        answer(path,reply)
        if reply['say']:lines.append((q['name'],reply['say']))
    time.sleep(.3)
time.sleep(.5)
cmd('mineions quiet')
assert len(lines)==2,lines
