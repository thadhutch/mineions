"""Destructive fixture for a fresh, isolated hill lab with NPC_Alder and no brain."""
from gear_check import cmd  # Verifies the Docker network and /data mount.
from pathlib import Path
import json
import time

queue = Path(__file__).resolve().parents[1]/'runtime/hill/plugins/Mineions/queue'


def plan(steps, expected):
    cmd('mineions stop')
    before = set(queue.glob('*.ask'))
    cmd('mineions alder Test inventory skills')
    path, = set(queue.glob('*.ask')) - before
    path.unlink()
    tmp = path.with_suffix('.tmp')
    tmp.write_text(json.dumps(dict(action='plan', goal='Test supplies', mode='replace', say='', steps=steps)))
    tmp.replace(path.with_suffix('.reply'))
    deadline = time.monotonic()+55
    while time.monotonic() < deadline:
        state = cmd('mineions plan')
        if expected in state:
            return
        if 'blocked:' in state:
            break
        time.sleep(.35)
    raise AssertionError(state)


def count(item, n):
    result = cmd(f'clear NPC_Alder {item} 0')
    assert f'Found {n} matching' in result, result


for command in ['mineions stop', 'mineions quiet', 'difficulty peaceful', 'time set day',
                'fill -10 253 -10 10 253 10 stone', 'fill -10 254 -10 10 259 10 air',
                'tp NPC_Alder 0.5 254 0.5', 'clear NPC_Alder']:
    cmd(command)
for stack in ['stone_pickaxe', 'dirt 14', 'coal 3', 'raw_iron 2', 'beef', 'furnace 2', 'diamond 2']:
    cmd('give NPC_Alder '+stack)
time.sleep(.7)
try:
    plan([dict(action='drop_item', item='DIAMOND', count=1)], 'protected supplies')
    count('diamond', 2)
    cmd('setblock 2 254 0 chest')
    plan([dict(action='deposit', item='DIRT', count=6, position=[2, 254, 0])], 'pantry is authorized')
    count('dirt', 14)
    plan([dict(action='equip', item='STONE_PICKAXE'),
          dict(action='drop_item', item='DIRT', count=3),
          dict(action='smelt', item='RAW_IRON', count=2),
          dict(action='cook', item='BEEF', count=1),
          dict(action='inspect_inventory')], 'Finished steps for Test supplies')
    count('dirt', 11)
    count('iron_ingot', 2)
    count('cooked_beef', 1)
    count('coal', 1)
    print('Protected drop, unauthorized chest, exact quantities and vanilla furnace costs OK')
finally:
    cmd('mineions stop')
