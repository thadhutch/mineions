"""Survival regression scenarios on the isolated hill server. Requires a fresh lab config."""
from gear_check import cmd
from pathlib import Path
import json
import time

queue = Path(__file__).resolve().parents[1]/'runtime/hill/plugins/Mineions/queue'

def plan(steps):
    before = set(queue.glob('*.ask'))
    cmd('mineions willow Test mine recovery')
    path, = set(queue.glob('*.ask')) - before
    path.unlink()
    tmp = path.with_suffix('.tmp')
    tmp.write_text(json.dumps(dict(action='plan', goal='Test mining', mode='replace', steps=steps, say='')))
    tmp.replace(path.with_suffix('.reply'))

def wait_for(check, seconds=45):
    deadline = time.monotonic()+seconds
    while time.monotonic()<deadline:
        if check():
            return
        time.sleep(.3)
    raise AssertionError(cmd('mineions status')+' '+cmd('mineions plan'))

def setup(y):
    cmd('mineions stop')
    cmd('time set day')
    cmd('difficulty peaceful')
    cmd('tick rate 65')
    cmd('forceload add -16 -16 16 16')
    cmd(f'fill -9 {y-2} -9 9 {y+5} 9 calcite')
    cmd(f'fill 0 {y} 0 0 {y+1} 0 air')
    cmd(f'tp NPC_Willow 0.5 {y} 0.5')
    cmd('clear NPC_Willow')
    cmd('give NPC_Willow stone_pickaxe')
    cmd('give NPC_Willow bread 3')
    time.sleep(.5)

def supplies():
    setup(300)
    cmd('fill -9 300 -9 9 310 9 air')
    for item in ['oak_log 6','coal 5','cobblestone 8']:
        cmd('give NPC_Willow '+item)
    plan([dict(action='iron',count=4)])
    wait_for(lambda:'Found 2 matching' in cmd('clear NPC_Willow stone_pickaxe 0'))
    assert 'Found 16 matching' in cmd('clear NPC_Willow torch 0')
    assert 'Found' in cmd('clear NPC_Willow oak_planks 0')
    print('Crafted spare pick and 16 torches before descending',flush=True)

try:
    setup(260)
    cmd('fill -9 266 -9 9 319 9 air')
    cmd('setblock 0 261 1 crafting_table')
    plan([dict(action='surface')])
    wait_for(lambda:'passed' in cmd('execute if entity @a[name=NPC_Willow,x=-10,y=266,z=-10,dx=20,dy=5,dz=20]'))
    assert 'passed' in cmd('execute if block 0 261 1 crafting_table')
    print('Climbed out of sealed calcite and preserved unowned bench',flush=True)
    setup(280)
    cmd('setblock 1 281 0 air')
    cmd('give NPC_Willow crafting_table')
    plan([dict(action='bench'),dict(action='surface')])
    wait_for(lambda:'passed' in cmd('execute if block 1 281 0 crafting_table'))
    wait_for(lambda:'Found 1 matching' in cmd('clear NPC_Willow crafting_table 0'))
    print('Reclaimed own table as a survival drop',flush=True)
    setup(16)
    cmd('fill -1 16 0 -1 17 0 packed_ice')
    cmd('fill -3 16 0 -2 17 0 iron_ore')
    cmd('give NPC_Willow torch 16')
    plan([dict(action='iron',count=4)])
    wait_for(lambda:'Found 4 matching' in cmd('clear NPC_Willow raw_iron 0'))
    print('Dug through packed ice and collected all four iron drops',flush=True)
    supplies()
finally:
    cmd('mineions stop')
    # Remove the high fixtures so they cannot shade the older trail lab.
    cmd('fill -9 258 -9 9 305 9 air')
