"""Exercise physical plans via the offline lab queue only. Changes lab terrain and inventory."""
from gear_check import cmd
from pathlib import Path
import json
import sys
import time

queue=Path(__file__).resolve().parents[1]/'runtime/hill/plugins/Mineions/queue'

def ask():
    before=set(queue.glob('*.ask'))
    msg=cmd('mineions alder Check work')
    for _ in range(25):
        for path in set(queue.glob('*.ask'))-before:
            obs=json.loads(path.read_text())
            if obs['name']=='Alder' and not obs.get('autonomous'):
                return path,obs
        time.sleep(.1)
    raise AssertionError(msg)

def run(steps,expected='Finished steps',timeout=26):
    path,obs=ask()
    path.unlink()
    tmp=path.with_suffix('.tmp')
    tmp.write_text(json.dumps(dict(action='plan',mode='replace',goal='Physical test',steps=steps,say='')))
    tmp.replace(path.with_suffix('.reply'))
    start=time.time()
    while time.time()-start<timeout:
        time.sleep(.28)
        status=cmd('mineions plan').splitlines()[0]
        if expected in status:
            print(status,flush=True)
            return
        if 'blocked:' in status or 'Finished steps' in status:break
    raise AssertionError(status)

def prep(x):
    cmd('mineions stop')
    cmd('time set day')
    cmd('difficulty peaceful')
    cmd(f'forceload add {x-4} -4 {x+6} 4')
    cmd(f'fill {x-4} 240 -4 {x+6} 240 4 stone')
    cmd(f'fill {x-4} 241 -4 {x+6} 248 4 air')
    cmd(f'tp NPC_Alder {x+.5} 241 0.5')
    cmd('clear NPC_Alder')
    for item in ['stone_pickaxe','dirt 24','torch 3']:
        cmd('give NPC_Alder '+item)
    time.sleep(.6)

def step(a,**kw):return dict(action=a,**kw)

def check(block,x,y,z):
    value=cmd(f'execute if block {x} {y} {z} {block}')
    assert 'passed' in value.lower(),(x,y,z,block,value)

def test(case,x):
    prep(x)
    pos=[x+2,241,0]
    if case=='mine':
        cmd(f'setblock {x+2} 241 0 stone')
        run([step('inspect_block',position=pos),step('mine_block',position=pos),
             step('place_block',material='DIRT',position=pos),step('place_torch',position=[x+1,241,1]),
             step('inspect_inventory')])
        check('dirt',*pos)
        check('torch',x+1,241,1)
        path,obs=ask()
        assert 'STONE' in str(obs['inspections']) and obs['inventory']['DIRT']==23 and obs['inventory']['TORCH']==2,obs.get('inspections')
    if case=='bridge':
        cmd(f'fill {x+1} 240 0 {x+2} 240 0 air')
        run([step('bridge_to',position=[x+3,241,0]),step('inspect_inventory')])
        for i in [1,2]:check('dirt',x+i,240,0)
    if case=='scaffold':
        run([step('scaffold_up',height=2),step('inspect_inventory')])
        for i in [241,242]:check('dirt',x,i,0)
    if case=='shelter':
        run([step('emergency_shelter'),step('inspect_inventory')])
        for dx,dz in [(1,0),(-1,0),(0,1),(0,-1)]:
            for y in [241,242]:check('dirt',x+dx,y,dz)
        check('dirt',x,243,0)
    if case=='den':
        cmd(f'fill {x+1} 241 -1 {x+2} 243 1 stone')
        run([step('emergency_shelter'),step('inspect_inventory')])
        check('dirt',x,241,0)
        check('dirt',x,242,0)
        cmd('mineions stop')
        run([step('mine_block',position=[x,242,0]),step('mine_block',position=[x,241,0]),step('inspect_inventory')])
        check('air',x,241,0)
        check('air',x,242,0)
    if case=='tunnel':
        cmd(f'fill {x+1} 241 -1 {x+4} 244 1 stone')
        run([step('dig_tunnel',length=2,direction='east'),step('inspect_inventory')])
        for i in [1,2]:
            for y in [241,242]:check('air',x+i,y,0)
    if case=='stairs':
        cmd(f'fill {x+1} 241 -1 {x+4} 245 1 stone')
        run([step('dig_staircase',length=2,direction='east',vertical='up'),step('inspect_inventory')])
        for i in [1,2]:check('air',x+i,241+i,0)
    if case=='safety':
        cmd(f'setblock {x+2} 241 0 chest')
        run([step('mine_block',position=pos),step('place_block',position=[x+1,241,1],material='DIRT')],'blocked:')
        check('chest',*pos)
        check('air',x+1,241,1)
        cmd('mineions stop')
        run([step('withdraw',position=pos,item='DIRT',count=2)],'blocked:')
    if case=='seal':
        run([step('seal_entrance',position=pos),step('inspect_inventory')])
        check('dirt',*pos)
        check('dirt',x+2,242,0)
    if case=='down':
        cmd(f'fill {x+1} 238 -1 {x+4} 240 1 stone')
        run([step('dig_staircase',length=2,direction='east',vertical='down'),step('inspect_inventory')])
        for i in [1,2]:check('air',x+i,241-i,0)
    if case=='entities':
        cmd(f'summon cow {x+2}.5 241 0.5 {{NoAI:1b,Tags:["lab_cow"]}}')
        try:
            run([step('find_entities',type='COW')])
            path,obs=ask()
            assert 'COW' in str(obs['inspections'])
        finally:cmd('kill @e[tag=lab_cow]')
    if case=='scan':
        cmd(f'setblock {x+2} 242 0 gold_ore')
        cmd(f'setblock {x+3} 242 0 diamond_ore')
        run([step('scan_area',radius=5),step('inspect_direction',direction='east'),
             step('find_blocks',material='DIAMOND_ORE')])
        path,obs=ask()
        assert 'GOLD_ORE' in str(obs['inspections']) and 'DIAMOND_ORE' not in str(obs['inspections']),obs['inspections']
    if case=='walk':
        run([step('inspect_route',position=pos),step('walk_to',position=pos),
             step('equip',item='DIRT'),step('inspect_inventory')])
        path,obs=ask()
        assert obs['position']==f'world {x+2} 241 0' and 'held=DIRT' in str(obs['inspections']),obs['inspections']

if __name__=='__main__':
    cases=sys.argv[1:] or ['mine','bridge','scaffold','shelter','tunnel','stairs','safety','scan','walk','den','seal','down','entities']
    errors=[]
    for i,case in enumerate(cases):
        try:test(case,i*12)
        except Exception as e:
            print(case,repr(e),flush=True)
            errors.append(case)
        finally:
            cmd('mineions stop')
            cmd(f'forceload remove {i*12-4} -4 {i*12+6} 4')
    assert not errors,errors
