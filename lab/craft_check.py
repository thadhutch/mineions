"""Exercise the real queue and inventory on gear_check's isolated lab only."""
from gear_check import cmd
import json
from pathlib import Path
import time
import sys

queue=Path(__file__).resolve().parents[1]/'runtime/hill/plugins/Mineions/queue'

def ask(answer):
    before=set(queue.glob('*.ask'))
    text=cmd('mineions alder Craft a stone sword now from your supplies using the craft action.')
    new=set(queue.glob('*.ask'))-before
    assert len(new)==1,text
    path=new.pop()
    obs=json.loads(path.read_text())
    if answer is None:
        sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
        from bridge import brain
        answer=brain.decide(obs,False)
        print(answer)
        assert answer.get('recipe')=='stone_sword',answer
    path.unlink()
    tmp=path.with_suffix('.tmp')
    tmp.write_text(json.dumps(dict(say='',action='craft')|answer))
    tmp.replace(path.with_suffix('.reply'))
    time.sleep(.55)
    return obs

def count(item,n):
    result=cmd(f'clear NPC_Alder {item} 0')
    assert (f'Found {n} matching' in result if n else 'No items' in result),result

def reset(items):
    cmd('clear NPC_Alder')
    for item in items:cmd('give NPC_Alder '+item)
    time.sleep(.2)

cmd('mineions stop')
cmd('time set day')
cmd('fill -6 139 -6 6 146 6 air')
cmd('fill -6 138 -6 6 138 6 stone')
cmd('tp NPC_Alder 0.5 139 0.5')
time.sleep(.5)
reset(['cobblestone 2','stick'])
ask({'recipe':'stone_sword'})
count('stone_sword',0)
count('cobblestone',2)
cmd('setblock 1 139 0 crafting_table')
obs=ask(None if '--opus' in sys.argv else {'recipe':'stone_sword'})
assert 'stone_sword' in obs['tableRecipes'],obs
sword=obs['recipeBook']['stone_sword']
assert sword['grid']=='A..A..B..' and 'COBBLESTONE' in sword['key']['A'],sword
assert 'SPRUCE_PLANKS' in obs['recipeBook']['shield']['key']['A']
assert obs['recipeBook']['torch']['makes']=='4 torch'
ask({'action':'recipe','recipe':'cake'})
assert ask({'action':'recipe','recipe':'cake'})['recipeBook']['cake']['grid']=='AAABCBDDD'
count('stone_sword',1)
count('stick',0)
count('cobblestone',0)
print('Table and sword OK')
reset(['oak_planks 2','birch_planks 2'])
ask({'recipe':'crafting_table'})
count('crafting_table',1)
reset(['red_dye','yellow_dye'])
ask({'recipe':'orange_dye'})
count('orange_dye',2)
print('Alternate materials and shapeless OK')
reset(['milk_bucket 3','sugar 2','egg','wheat 3'])
ask({'recipe':'cake'})
count('bucket',3)
count('cake',1)
print('Cake remainders OK')
reset(['coal','stick'])
ask({'grid':[0,0,-1,1,-1,-1,-1,-1,-1]})
count('coal',1)
ask({'grid':[0,-1,-1,1,-1,-1,-1,-1,-1]})
count('torch',4)
print('Grid validation OK')
