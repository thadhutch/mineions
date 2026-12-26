"""Exercise movement and item interactions in a disposable offline Paper copy."""
import json
from pathlib import Path
import subprocess
import time


server='mineions-motionlab'
def docker(*args):
    return subprocess.check_output(['docker',*args],text=True).strip()

info=json.loads(docker('inspect',server))[0]
world=Path(__file__).resolve().parents[1]/'runtime/motion-check/runtime/hill'
if info['HostConfig']['NetworkMode']!='none' or not any(
        m['Destination']=='/data' and Path(m['Source']).resolve()==world for m in info['Mounts']):
    raise RuntimeError('Expected the isolated motion lab')
queue=world/'plugins/Mineions/queue'


def cmd(command):
    return docker('exec',server,'rcon-cli','--password','lab-only',command)


def run(steps, expected):
    cmd('mineions stop')
    before=set(queue.glob('*.ask'))
    msg=cmd('mineions alder Exercise local movement')
    for _ in range(40):
        path=next((p for p in set(queue.glob('*.ask'))-before if json.loads(p.read_text()).get('message')=='Exercise local movement'),None)
        if path:break
        time.sleep(.1)
    else:raise AssertionError(msg)
    path.unlink()
    tmp=path.with_suffix('.tmp')
    tmp.write_text(json.dumps(dict(action='plan',goal='Motion test',mode='replace',steps=steps,say='')))
    tmp.replace(path.with_suffix('.reply'))
    for _ in range(60):
        status=cmd('mineions plan').splitlines()[0]
        if expected in status:
            print(status,flush=True)
            cmd('mineions stop')
            return
        if 'blocked:' in status:raise AssertionError(status)
        time.sleep(.25)
    raise AssertionError(status)


cmd('mineions stop')
cmd('difficulty peaceful')
cmd('time set day')
cmd('fill -5 240 -5 12 241 5 stone')
cmd('fill -5 242 -5 12 250 5 air')
cmd('tp NPC_Alder 0.5 242 0.5')
cmd('clear NPC_Alder')
cmd('setblock 9 242 0 stone')
time.sleep(.6)
run([dict(action='sneak',enabled=True),dict(action='sneak',enabled=False),
     dict(action='look_at',position=[9,242,0]),dict(action='jump'),
     dict(action='walk_to',position=[3,242,0]),dict(action='approach_block',position=[9,242,0])],
    'In reach of')
cmd('tp NPC_Alder 0.5 242 0.5')
cmd('setblock 2 242 0 oak_fence_gate[facing=west]')
run([dict(action='interact',position=[2,242,0])],'Opened passage')
assert 'passed' in cmd('execute if block 2 242 0 oak_fence_gate[open=true]').lower()
cmd('setblock 2 242 0 air')
cmd('setblock 1 241 0 air')
cmd('give NPC_Alder water_bucket')
run([dict(action='use_item',item='WATER_BUCKET',position=[1,241,0])],'Placed contained water')
assert 'passed' in cmd('execute if block 1 241 0 water').lower()
assert 'Found 1' in cmd('clear NPC_Alder bucket 0')
run([dict(action='use_item',item='BUCKET',position=[1,241,0])],'Collected water source')
assert 'passed' in cmd('execute if block 1 241 0 air').lower()
assert 'Found 1' in cmd('clear NPC_Alder water_bucket 0')
cmd('setblock 1 241 0 stone')
run([dict(action='use_item',item='WATER_BUCKET',position=[2,242,0])],'Need a stone or dirt basin')
assert 'Found 1' in cmd('clear NPC_Alder water_bucket 0')
cmd('setblock 2 241 0 farmland[moisture=7]')
cmd('setblock 2 242 0 wheat[age=0]')
cmd('give NPC_Alder bone_meal 2')
run([dict(action='use_item',item='BONE_MEAL',position=[2,242,0])],'Applied bone meal')
assert 'Found 1' in cmd('clear NPC_Alder bone_meal 0')
assert 'passed' in cmd('execute unless block 2 242 0 wheat[age=0]').lower()
run([dict(action='attack',entity='00000000-0000-0000-0000-000000000001')],'Need a visible non-creeper')
cmd('fill 1 242 0 1 247 0 stone')
cmd('fill 0 242 0 0 247 0 ladder[facing=west]')
cmd('tp NPC_Alder 0.5 242 0.5')
run([dict(action='climb',vertical='up',height=2)],'Reached rung 244')
run([dict(action='climb',vertical='down',height=2)],'Reached rung 242')
print('Motion checks passed')
