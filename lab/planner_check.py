"""Exercise replanning against the isolated Paper queue and real item costs."""
from gear_check import cmd
import json
from pathlib import Path
import time

queue=Path(__file__).resolve().parents[1]/'runtime/hill/plugins/Mineions/queue'


def wait_for(check):
    for _ in range(80):
        value=check()
        if value:
            return value
        time.sleep(.15)
    raise AssertionError(cmd('mineions plan')+' '+cmd('mineions status'))


def send(path, steps, mode='replace'):
    path.unlink()
    tmp=path.with_suffix('.tmp')
    tmp.write_text(json.dumps(dict(action='plan',goal='Make light',say='',mode=mode,steps=steps)))
    tmp.replace(path.with_suffix('.reply'))


def request():
    before=set(queue.glob('*.ask'))
    cmd('mineions alder Make torches')
    return wait_for(lambda: next(iter(set(queue.glob('*.ask'))-before),None))


def count(item,n):
    value=cmd(f'clear NPC_Alder {item} 0')
    assert f'Found {n} matching' in value,value


cmd('mineions stop')
cmd('time set day')
cmd('difficulty peaceful')
cmd('fill -5 150 -5 5 156 5 stone')
cmd('fill 0 151 0 0 152 0 air')
cmd('tp NPC_Alder 0.5 151 0.5')
cmd('clear NPC_Alder')
for item in ['spruce_planks 4','coal 3','wooden_pickaxe','crafting_table']:
    cmd('give NPC_Alder '+item)
time.sleep(.5)
torch=dict(action='craft',recipe='torch')
before=set(queue.glob('*.ask'))
path=request()
before.add(path)
send(path,[torch,dict(action='bench'),dict(action='mine')])
pending=wait_for(lambda: next(iter(set(queue.glob('*.ask'))-before),None))
obs=json.loads(pending.read_text())
assert obs['autonomous'] and 'STICK' in obs['planner']['blocked'],obs['planner']
# Include the interrupted task again, as observed with an actual Opus answer.
send(pending,[dict(action='craft',recipe='stick'),torch],'insert')
wait_for(lambda:'Reached bench' in cmd('mineions plan'))
cmd('mineions stop')
count('torch',4)
count('coal',2)
count('stick',3)
assert 'Make light' not in cmd('mineions plan')
print('Missing ingredient, inserted prerequisite, single craft, wall recess and cancel OK')
