"""Scripted planner replies for a disposable, network-isolated Paper world."""
from gear_check import cmd
from pathlib import Path
import json
import time

queue=Path(__file__).resolve().parents[1]/'runtime/hill/plugins/Mineions/queue'

def ask():
    before=set(queue.glob('*.ask'))
    msg=cmd('mineions alder Check remembered bench')
    for _ in range(30):
        for path in set(queue.glob('*.ask'))-before:
            obs=json.loads(path.read_text())
            if obs['name']=='Alder' and not obs.get('autonomous'):
                return path,obs
        time.sleep(.1)
    raise AssertionError(msg)

def visit(path,site):
    path.unlink()
    tmp=path.with_suffix('.tmp')
    tmp.write_text(json.dumps(dict(action='plan',goal='Find workbench',say='',mode='replace',
                                   steps=[dict(action='visit',site=site)])))
    tmp.replace(path.with_suffix('.reply'))

def wait_for(text):
    for _ in range(38):
        plan=cmd('mineions plan')
        if text in plan:return
        time.sleep(.35)
    raise AssertionError(plan)

cmd('mineions stop')
cmd('time set day')
cmd('difficulty peaceful')
cmd('fill -4 220 -4 14 220 4 stone')
cmd('fill -4 221 -4 14 226 4 air')
cmd('setblock -2 221 0 crafting_table')
cmd('tp NPC_Alder 0.5 221 0.5')
time.sleep(2)
cmd('tp NPC_Alder 10.5 221 0.5')
time.sleep(.6)
path,obs=ask()
bench=next(s for s in obs['landmarks'] if s['kind']=='bench' and s['y']==221)
visit(path,bench['id'])
wait_for('Reached bench at')
cmd('mineions stop')
cmd('tp NPC_Alder 10.5 221 0.5')
cmd('setblock -2 221 0 air')
path,obs=ask()
assert obs['planner']['outcomes'][-1]['success']
visit(path,bench['id'])
wait_for('Cannot confirm bench')
path,obs=ask()
event=obs['planner']['outcomes'][-1]
assert event['step']==dict(action='visit',site=bench['id']) and not event['success'],event
assert not obs['planner']['steps']
assert not any(s.get('id')==bench['id'] for s in obs['landmarks'])
cmd('mineions stop')
print('Passed walking to a sighting, stale bench rejection, detour removal and outcome attribution')
