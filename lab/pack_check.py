"""Inventory regression cases. Use a fresh, isolated hill lab with no Opus worker."""
from gear_check import cmd
from pathlib import Path
import json,time

dashboard=Path(__file__).resolve().parents[1]/'runtime/hill/plugins/Mineions/dashboard.json'

def snapshot():
    return json.loads(dashboard.read_text())['bots']['Alder']

def wait(test,limit=12):
    until=time.monotonic()+limit
    while time.monotonic()<until:
        b=snapshot()
        if test(b):return b
        time.sleep(.15)
    raise AssertionError((snapshot(),cmd('mineions status')))

def prep():
    for c in ['mineions stop','mineions quiet','difficulty peaceful','time set day',
              'forceload add -24 -24 24 24','fill -20 289 -20 20 300 20 air',
              'fill -20 289 -20 20 289 20 grass_block','tp NPC_Alder 0.5 290 0.5',
              'tp NPC_Willow 9.5 290 0.5','clear NPC_Alder','clear NPC_Willow']:
        cmd(c)
    time.sleep(.7)
    cmd("kill @e[type=item,x=-20,y=289,z=-20,dx=40,dy=12,dz=40]")
    cmd("clear NPC_Alder")

def give(item):
    cmd('give NPC_Alder '+item)

def check():
    prep()
    cmd('setblock 2 290 0 chest')
    give('cobblestone 320')
    for slot in (5,6):cmd(f'item replace entity NPC_Alder hotbar.{slot} with coal 16')
    cmd('item replace entity NPC_Alder inventory.9 with stone_sword')
    cmd('item replace entity NPC_Alder inventory.10 with stone_pickaxe')
    cmd('item replace entity NPC_Alder inventory.11 with cooked_beef 4')
    cmd('mineions mine')
    b=wait(lambda b:b['job']=='mine' and b['pack']['freeSlots']==27)
    assert b['inventory']['COAL']==32 and b['inventory']['COBBLESTONE']==320,b
    for k in ('stone_sword','stone_pickaxe','cooked_beef'):
        assert 'passed' in cmd('execute if items entity NPC_Alder hotbar.* '+k).lower(),k
    assert '[]' in cmd('data get block 2 290 0 Items')
    print('Merged two partial stacks, organized hotbar and ignored unmarked chest',flush=True)

    cmd('mineions stop')
    cmd('clear NPC_Alder')
    cmd('tp NPC_Alder 0.5 290 0.5')
    give('diamond 20')
    give('iron_ingot 10')
    give('cobblestone[custom_name="Saved"] 64')
    give('cobblestone 2112')
    wait(lambda b:b['pack']['freeSlots']==0)
    cmd('mineions mine')
    b=wait(lambda b:'dropped 256' in b['pack'].get('lastCleanup',''))
    cmd('mineions stop')
    assert b['pack']['freeSlots']>=4 and b['pack']['buildingStone']==1856,b
    assert 'Found 64' in cmd('clear NPC_Alder cobblestone[custom_name="Saved"] 0')
    for item,n in [('diamond',20),('iron_ingot',10)]:
        assert 'Found '+str(n)+' ' in cmd('clear NPC_Alder '+item+' 0')
    # Give Willow room to pick the discarded material up, then bring it to her.
    assert 'Teleported' in cmd('tp @e[type=item,tag=mineions_discard] NPC_Willow')
    cmd('mineions mine')
    time.sleep(3)
    assert snapshot()['pack']['buildingStone']==1856
    assert json.loads(dashboard.read_text())['bots']['Willow']['pack']['buildingStone']==0
    assert 'passed' in cmd('execute if entity @e[type=item,tag=mineions_discard]').lower()
    print('Freed four slots, protected valuables and named blocks, no pickup loop',flush=True)
    cmd('kill @e[type=item,tag=mineions_discard]')
    prep()
    give('cobblestone 44')
    cmd('mineions task Alder build')
    wait(lambda b:b['job']=='stay' and b['inventory'].get('COBBLESTONE')==6,65)
    # The shelter's interior is protected. Stand outside its entrance.
    cmd('tp NPC_Alder 0.5 290 5.5')
    give('chest')
    wait(lambda b:b['inventory'].get('CHEST')==1)
    cmd('mineions task Alder store')
    wait(lambda b:b['job']=='stay' and 'CHEST' not in b['inventory'],35)
    cmd('clear NPC_Alder')
    give('cobblestone 320')
    cmd('mineions mine')
    b=wait(lambda b:b['pack'].get('lastCleanup')=='Stored 192, dropped 0 surplus blocks')
    assert b['pack']['buildingStone']==128,b
    for slot in range(3):
        assert 'passed' in cmd(f'execute if items block -2 290 3 container.{slot} cobblestone').lower()
    print('Stored three surplus stacks in marked pantry, retained two stacks',flush=True)

def grid_check():
    from physical_check import ask
    cmd('mineions stop')
    cmd('clear NPC_Alder')
    cmd('item replace entity NPC_Alder hotbar.0 with oak_log')
    for stale in [True,False]:
        path,obs=ask()
        assert obs['pack']['freeSlots']==35
        if stale:cmd('item replace entity NPC_Alder hotbar.0 with spruce_log')
        path.unlink()
        tmp=path.with_suffix('.tmp')
        tmp.write_text(json.dumps(dict(action='craft',grid=[0]+[-1]*8,say='')))
        tmp.replace(path.with_suffix('.reply'))
        time.sleep(1)
        material='spruce_log' if stale else 'spruce_planks'
        expected=1 if stale else 4
        assert f'Found {expected} matching' in cmd('clear NPC_Alder '+material+' 0')
    print('Stale crafting grid rejected and fresh grid accepted',flush=True)

if __name__=='__main__':
    try:
        check()
        grid_check()
    finally:cmd('mineions stop')
