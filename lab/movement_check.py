"""Survival movement regression tests. gear_check rejects non-lab servers."""
from gear_check import cmd
import json,time,sys
from pathlib import Path
queue=Path(__file__).resolve().parents[1]/'runtime/hill/plugins/Mineions/queue'

def surface():
    before=set(queue.glob('*.ask'))
    cmd('mineions willow Reach daylight')
    path,=set(queue.glob('*.ask'))-before
    path.unlink()
    tmp=path.with_suffix('.tmp')
    tmp.write_text(json.dumps(dict(action='plan',goal='Reach daylight',steps=[dict(action='surface')],mode='replace',say='')))
    tmp.replace(path.with_suffix('.reply'))

def wait(predicate,seconds=22):
    until=time.monotonic()+seconds
    while time.monotonic()<until:
        if predicate():return
        time.sleep(.25)
    raise AssertionError(cmd('mineions status')+' '+cmd('mineions plan'))

def at(box):
    return 'passed' in cmd('execute if entity @a[name=NPC_Willow,'+box+']')

def init():
    for c in ['mineions stop','mineions quiet','time set day','difficulty peaceful','tick rate 60',
              'forceload add -16 -16 96 16','clear NPC_Willow','give NPC_Willow bread 4']:
        cmd(c)
    time.sleep(.4)

def climb(build):
    init()
    cmd('tp NPC_Alder 4.5 276 0.5')
    cmd('fill -4 269 -4 6 275 4 stone')
    cmd('fill -4 276 -4 6 288 4 air')
    cmd('fill 0 270 0 0 271 0 air')
    cmd('fill 1 270 0 1 275 0 air')
    if build:cmd('give NPC_Willow ladder 6')
    else:cmd('fill 1 270 0 1 275 0 ladder[facing=west]')
    cmd('tp NPC_Willow 0.5 270 0.5')
    time.sleep(.5)
    surface()
    wait(lambda:'Willow world ' in cmd('mineions status') and 'Reached surface' in cmd('mineions plan'))
    assert at('x=-3,y=276,z=-3,dx=8,dy=2,dz=6')
    cmd('mineions stop')
    for y in range(270,276):
        facing='south' if build else 'west'
        assert 'passed' in cmd(f'execute if block 1 {y} 0 ladder[facing={facing}]')
    assert 'No items' in cmd('clear NPC_Willow ladder 0')
    print('Climbed six rungs, built from inventory' if build else 'Climbed existing ladder',flush=True)
    cmd('tp NPC_Alder 0.5 270 0.5')
    cmd('tp NPC_Willow 2.5 276 0.5')
    time.sleep(.5)
    cmd('mineions task Willow meet')
    wait(lambda:at('x=0,y=270,z=0,dx=1,dy=1,dz=0'))
    print('Descended to teammate',flush=True)

def long_walk():
    init()
    cmd('fill -4 289 -3 82 295 3 stone')
    cmd('fill 0 290 0 71 291 0 air')
    for x in range(71,77):
        y=290+x-71
        cmd(f'fill {x} {y} 0 {x} {y+2} 0 air')
    cmd('fill 72 296 -2 82 315 2 air')
    cmd('tp NPC_Willow 0.5 290 0.5')
    time.sleep(.5)
    surface()
    wait(lambda:'Reached surface' in cmd('mineions plan'),40)
    print('Found daylight beyond 70 blocks',flush=True)

def wooden():
    init()
    cmd('fill -10 239 -10 10 245 10 stone')
    cmd('fill -10 246 -10 10 316 10 air')
    cmd('fill 0 240 0 0 241 0 air')
    cmd('tp NPC_Willow 0.5 240 0.5')
    time.sleep(.5)
    surface()
    wait(lambda:'no pickaxe' in cmd('mineions plan'))
    cmd('give NPC_Willow wooden_pickaxe')
    wait(lambda:'Reached surface' in cmd('mineions plan'),40)
    print('Reported missing pick then cut stone stairs with wooden pick',flush=True)

try:
    for test in sys.argv[1:] or ['existing','build','long','wood']:
        if test=='long':long_walk()
        elif test=='wood':wooden()
        else:climb(test=='build')
finally:
    cmd('mineions stop')
